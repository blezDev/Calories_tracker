package com.blez.caloriestracker.core.data.repository

import android.content.Context
import com.blez.caloriestracker.core.database.GymBuddyDatabase
import com.blez.caloriestracker.core.domain.repository.BackupRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.inject.Inject

/**
 * Zip layout: manifest.json, db/<database files>, files/<filesDir minus models/caches>.
 * Restore unpacks into filesDir/restore_staging; on the next process start [applyStaged] swaps it in
 * before Room or DataStore open anything, so nothing is replaced while in use.
 */
internal class BackupRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: GymBuddyDatabase,
) : BackupRepository {

    override suspend fun export(out: OutputStream): Long = withContext(Dispatchers.IO) {
        // Fold the write-ahead log into the main file so one file holds everything.
        runCatching { db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() } }
        val counter = CountingStream(out)
        ZipOutputStream(counter).use { z ->
            val manifest = JSONObject()
                .put("format", FORMAT).put("dbVersion", db.openHelper.readableDatabase.version)
                .put("createdAt", System.currentTimeMillis()).put("app", context.packageName)
            z.putNextEntry(ZipEntry("manifest.json")); z.write(manifest.toString(2).toByteArray()); z.closeEntry()
            val dbFile = context.getDatabasePath(DB_NAME)
            listOf(dbFile, File(dbFile.path + "-wal")).filter { it.exists() }.forEach { f -> z.add("db/${f.name}", f) }
            val files = context.filesDir
            files.walkTopDown().filter { it.isFile && !excluded(it.relativeTo(files).invariantSeparatorsPath) }.forEach { f ->
                z.add("files/" + f.relativeTo(files).invariantSeparatorsPath, f)
            }
        }
        counter.count
    }

    override suspend fun import(input: InputStream): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val staging = File(context.filesDir, STAGING).apply { deleteRecursively(); mkdirs() }
            var manifest: JSONObject? = null
            var total = 0L
            ZipInputStream(input.buffered()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val name = e.name
                    // Zip-slip guard: every entry must stay inside the staging folder.
                    val target = File(staging, name).canonicalFile
                    require(target.path.startsWith(staging.canonicalPath + File.separator)) { "Unsafe path in backup" }
                    if (!e.isDirectory) {
                        if (name == "manifest.json") manifest = JSONObject(z.readBytes().decodeToString())
                        else {
                            require(name.startsWith("db/") || name.startsWith("files/")) { "Unexpected file in backup" }
                            target.parentFile?.mkdirs()
                            target.outputStream().use { o -> total += z.copyTo(o) }
                            require(total < MAX_BYTES) { "Backup is too large" }
                        }
                    }
                    e = z.nextEntry
                }
            }
            val m = manifest ?: error("Not a Gym Buddy backup (no manifest)")
            require(m.optInt("format") == FORMAT) { "This backup is from a different Gym Buddy version" }
            val current = db.openHelper.readableDatabase.version
            require(m.optInt("dbVersion") == current) { "Backup database v${m.optInt("dbVersion")} doesn't match this app (v$current). Update both to the same version." }
            require(File(staging, "db/$DB_NAME").exists()) { "Backup has no database" }
            File(staging, READY).writeText("ok")
            java.text.DateFormat.getDateTimeInstance().format(java.util.Date(m.optLong("createdAt")))
        }.onFailure { File(context.filesDir, STAGING).deleteRecursively() }
    }

    private fun excluded(rel: String) = EXCLUDE.any { rel == it || rel.startsWith("$it/") }

    private fun ZipOutputStream.add(name: String, f: File) {
        putNextEntry(ZipEntry(name)); f.inputStream().use { it.copyTo(this) }; closeEntry()
    }

    private class CountingStream(private val out: OutputStream) : OutputStream() {
        var count = 0L
        override fun write(b: Int) { out.write(b); count++ }
        override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
        override fun flush() = out.flush()
        override fun close() = out.close()
    }

    companion object {
        private const val FORMAT = 1
        private const val DB_NAME = "gym-buddy.db"
        private const val STAGING = "restore_staging"
        private const val READY = ".ready"
        private const val MAX_BYTES = 2L * 1024 * 1024 * 1024
        /** AI models are huge and re-downloadable; staging/backups would nest. */
        private val EXCLUDE = listOf("models", STAGING, "share")
    }
}

/** Public hook for the Application: finishes a staged restore before anything opens the data. */
object BackupStaging {
    private const val DB_NAME = "gym-buddy.db"
    private const val STAGING = "restore_staging"
    private const val READY = ".ready"
    private val EXCLUDE = listOf("models", STAGING, "share")

    /**
     * Call first thing in Application.onCreate: swaps a staged restore in before anything opens the
     * database or DataStore. Returns true if a restore was applied.
     */
    fun applyStaged(context: Context): Boolean {
        val staging = File(context.filesDir, STAGING)
        if (!File(staging, READY).exists()) { if (staging.exists()) staging.deleteRecursively(); return false }
        return runCatching {
            val dbFile = context.getDatabasePath(DB_NAME)
            listOf("", "-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
            dbFile.parentFile?.mkdirs()
            File(staging, "db").listFiles()?.forEach { it.copyTo(File(dbFile.parentFile, it.name), overwrite = true) }
            // Replace app files except models (kept) and the staging folder itself.
            context.filesDir.listFiles()?.filter { it.name !in EXCLUDE }?.forEach { it.deleteRecursively() }
            File(staging, "files").takeIf { it.exists() }?.copyRecursively(context.filesDir, overwrite = true)
            true
        }.getOrDefault(false).also { staging.deleteRecursively() }
    }
}
