package com.blez.caloriestracker.core.llm

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.blez.caloriestracker.core.model.LlmCatalog
import com.blez.caloriestracker.core.model.LlmModelSpec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Model files in filesDir/models, plus the model list (bundled, refreshed weekly from the GitHub repo). */
@Singleton
class ModelStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val http: OkHttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true }
    val dir: File get() = File(context.filesDir, "models").apply { mkdirs() }
    private val cachedCatalog get() = File(dir, "catalog.json")

    private val _installed = MutableStateFlow(scan())
    val installed: StateFlow<Set<String>> = _installed.asStateFlow()
    fun rescan() { _installed.value = scan() }

    fun fileFor(id: String): File = if (id.startsWith(IMPORT)) File(dir, id.removePrefix(IMPORT)) else File(dir, "$id.litertlm")
    fun partFor(id: String): File = File(dir, "$id.part")

    private fun scan(): Set<String> = dir.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".litertlm") }.map { f ->
        val base = f.name.removeSuffix(".litertlm")
        if (f.name.startsWith("imported_")) IMPORT + f.name else base
    }.toSet()

    private var memo: LlmCatalog? = null

    suspend fun catalog(): LlmCatalog = memo ?: withContext(Dispatchers.IO) {
        val bundled = context.assets.open("models.json").bufferedReader().use { json.decodeFromString<LlmCatalog>(it.readText()) }
        val local = runCatching { json.decodeFromString<LlmCatalog>(cachedCatalog.readText()) }.getOrNull()
        val stale = !cachedCatalog.exists() || System.currentTimeMillis() - cachedCatalog.lastModified() > 7 * 24 * 3_600_000L
        val fresh = if (stale) runCatching {
            http.newCall(Request.Builder().url(CATALOG_URL).build()).execute().use { r ->
                if (!r.isSuccessful) null else r.body.string().also { text ->
                    json.decodeFromString<LlmCatalog>(text) // validate before keeping it
                    cachedCatalog.writeText(text)
                }
            }?.let { json.decodeFromString<LlmCatalog>(it) }
        }.getOrNull() else null
        listOfNotNull(fresh, local, bundled).maxBy { it.version }
    }.also { memo = it }

    fun spec(c: LlmCatalog, id: String): LlmModelSpec? = c.models.firstOrNull { it.id == id }

    fun delete(id: String) { fileFor(id).delete(); partFor(id).delete(); rescan() }

    /** Copies a picked .litertlm into app storage. Returns its id. */
    suspend fun import(uri: String): String? = withContext(Dispatchers.IO) {
        val u = Uri.parse(uri)
        val name = context.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "model.litertlm"
        if (!name.endsWith(".litertlm", ignoreCase = true)) return@withContext null
        val safe = "imported_" + name.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, safe)
        runCatching {
            context.contentResolver.openInputStream(u)!!.use { input -> target.outputStream().use { input.copyTo(it, 1 shl 20) } }
        }.onFailure { target.delete(); return@withContext null }
        rescan()
        IMPORT + safe
    }

    companion object {
        const val IMPORT = "import:"
        const val CATALOG_URL = "https://raw.githubusercontent.com/blezDev/Calories_tracker/master/models.json"
    }
}
