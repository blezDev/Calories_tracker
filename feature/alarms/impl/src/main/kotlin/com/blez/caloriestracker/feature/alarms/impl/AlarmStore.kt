package com.blez.caloriestracker.feature.alarms.impl

import android.content.Context
import com.blez.caloriestracker.core.common.ApplicationScope
import com.blez.caloriestracker.core.model.AlarmData
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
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

/** Alarms, sleep log and gym bag in one private JSON file. */
@Singleton
class AlarmStore @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
) {
    private val file = File(context.filesDir, "alarms.json")
    private val json = Json { ignoreUnknownKeys = true }
    private val lock = Mutex()
    private val _data = MutableStateFlow(AlarmData())
    val data: StateFlow<AlarmData> = _data.asStateFlow()
    private val loaded = CompletableDeferred<Unit>()

    init {
        scope.launch(Dispatchers.IO) {
            runCatching { if (file.exists()) _data.value = json.decodeFromString(AlarmData.serializer(), file.readText()) }
            loaded.complete(Unit)
        }
    }

    suspend fun current(): AlarmData { loaded.await(); return _data.value }

    suspend fun update(transform: (AlarmData) -> AlarmData): AlarmData {
        loaded.await()
        return lock.withLock {
            val next = transform(_data.value)
            _data.value = next
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, "alarms.json.tmp")
                tmp.writeText(json.encodeToString(AlarmData.serializer(), next))
                tmp.renameTo(file)
            }
            next
        }
    }
}
