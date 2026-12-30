package com.blez.caloriestracker.core.llm

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.model.LlmModelSpec
import com.blez.caloriestracker.core.model.ModelDownload
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads a model to filesDir/models: resumes with HTTP Range, checks free space (size × 1.2) and
 * Wi-Fi first, verifies SHA-256 before the file is used. Runs under [ModelDownloadService].
 */
@Singleton
class ModelDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    http: OkHttpClient,
    private val store: ModelStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val client = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()
    private val _state = MutableStateFlow<Map<String, ModelDownload>>(emptyMap())
    val state: StateFlow<Map<String, ModelDownload>> = _state.asStateFlow()
    private val jobs = mutableMapOf<String, Job>()

    val active: Boolean get() = jobs.values.any { it.isActive }

    fun start(spec: LlmModelSpec, wifiOnly: Boolean, onFinished: () -> Unit) {
        if (jobs[spec.id]?.isActive == true) return
        jobs[spec.id] = scope.launch(Dispatchers.IO) {
            val result = runCatching { run(spec, wifiOnly) }
            _state.update { m ->
                result.fold(
                    onSuccess = { m - spec.id },
                    onFailure = { e -> m + (spec.id to ModelDownload.Failed(e.message ?: "Download failed")) },
                )
            }
            store.rescan()
            onFinished()
        }
    }

    fun cancel(id: String) {
        jobs.remove(id)?.cancel()
        _state.update { it - id }
    }

    private fun run(spec: LlmModelSpec, wifiOnly: Boolean) {
        if (wifiOnly && metered()) error("Waiting for Wi-Fi. Turn off \"Wi-Fi only\" to use mobile data.")
        val part = store.partFor(spec.id)
        val have = if (part.exists()) part.length() else 0L
        val free = store.dir.usableSpace
        if (free < (spec.sizeBytes - have) * 1.2) error("Not enough space: needs ${spec.sizeBytes * 12 / 10 / 1_000_000} MB free")
        val req = Request.Builder().url(spec.url).header("User-Agent", "GymBuddy-Android").apply {
            if (have > 0) header("Range", "bytes=$have-")
        }.build()
        client.newCall(req).execute().use { res ->
            if (res.code == 416) return@use // already complete
            if (!res.isSuccessful) error("Server said ${res.code}")
            val resumed = res.code == 206
            RandomAccessFile(part, "rw").use { out ->
                if (resumed) out.seek(have) else out.setLength(0)
                var done = if (resumed) have else 0L
                val buf = ByteArray(1 shl 16)
                res.body.byteStream().use { input ->
                    var lastEmit = 0L
                    while (true) {
                        if (!scope.isActive || jobs[spec.id]?.isActive == false) error("Cancelled")
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (done - lastEmit > 2_000_000) {
                            lastEmit = done
                            _state.update { it + (spec.id to ModelDownload.Running(done, spec.sizeBytes)) }
                        }
                    }
                }
            }
        }
        _state.update { it + (spec.id to ModelDownload.Verifying) }
        if (part.length() != spec.sizeBytes) error("Incomplete download (${part.length()} of ${spec.sizeBytes} bytes). Tap Download to resume.")
        if (spec.sha256.isNotBlank() && sha256(part) != spec.sha256.lowercase()) {
            part.delete()
            error("File check failed (SHA-256). Please download again.")
        }
        val target = store.fileFor(spec.id)
        target.delete()
        if (!part.renameTo(target)) error("Couldn't save the model")
    }

    private fun metered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(1 shl 20); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
