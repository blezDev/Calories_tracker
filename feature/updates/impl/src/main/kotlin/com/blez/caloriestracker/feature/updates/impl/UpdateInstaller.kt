package com.blez.caloriestracker.feature.updates.impl

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.blez.caloriestracker.core.common.Dispatcher
import com.blez.caloriestracker.core.common.GbDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Downloads a release APK, checks its SHA-256 against the release's .sha256 file, then opens the system installer. */
@Singleton
internal class UpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    private val client: OkHttpClient,
    @Dispatcher(GbDispatcher.IO) private val io: CoroutineDispatcher,
) {
    suspend fun download(apkUrl: String, shaUrl: String?, onProgress: (Float) -> Unit): File = withContext(io) {
        require(apkUrl.startsWith("https://")) { "Updates must come over HTTPS" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "gym-buddy-update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        client.newCall(Request.Builder().url(apkUrl).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("Download failed: HTTP ${resp.code}")
            val body = resp.body
            val total = body.contentLength().takeIf { it > 0 }
            body.byteStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        read += n
                        total?.let { onProgress(read / it.toFloat()) }
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (shaUrl != null) {
            val expected = client.newCall(Request.Builder().url(shaUrl).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("Checksum download failed: HTTP ${r.code}")
                r.body.string().trim().split(Regex("\\s+")).first().lowercase()
            }
            if (expected != actual) {
                file.delete()
                throw SecurityException("Checksum mismatch — the download was corrupted or tampered with.")
            }
        }
        file
    }

    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission() {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
