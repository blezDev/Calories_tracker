package com.blez.caloriestracker.feature.grooming.impl

import android.content.Context
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.model.GroomingData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Face scans, answers and routine ticks, in one JSON file plus photos, all in the app's private
 * files. Nothing here is uploaded or sent to a cloud AI.
 */
@Singleton
class GroomingStore @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val dir = File(context.filesDir, "grooming").apply { mkdirs() }
    private val file = File(dir, "grooming.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val lock = Mutex()
    private val _data = MutableStateFlow(GroomingData())
    val data: StateFlow<GroomingData> = _data.asStateFlow()
    private val loaded = kotlinx.coroutines.CompletableDeferred<Unit>()

    init {
        scope.launch(Dispatchers.IO) {
            runCatching { if (file.exists()) _data.value = json.decodeFromString(GroomingData.serializer(), file.readText()) }
            loaded.complete(Unit)
        }
    }

    suspend fun update(transform: (GroomingData) -> GroomingData) {
        loaded.await()
        lock.withLock {
            val next = transform(_data.value)
            _data.value = next
            withContext(Dispatchers.IO) {
                val tmp = File(dir, "grooming.json.tmp")
                tmp.writeText(json.encodeToString(GroomingData.serializer(), next))
                tmp.renameTo(file)
            }
        }
    }

    /** Deletes every scan photo and answer. */
    suspend fun wipe() {
        update { GroomingData() }
        withContext(Dispatchers.IO) { dir.listFiles()?.filter { it.isDirectory }?.forEach { it.deleteRecursively() } }
    }
}
