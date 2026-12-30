package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.ApiCacheDao
import com.blez.caloriestracker.core.database.entity.ApiCacheEntity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Local API cache (plan §8b). Responses are stored as JSON in Room:
 * details forever (`ttlMs = null`), searches with a TTL. Identical requests in flight share one network call.
 */
@Singleton
class ApiCache @Inject constructor(
    private val dao: ApiCacheDao,
    private val json: Json,
    private val time: TimeProvider,
) {
    private val lock = Mutex()
    private val inFlight = HashMap<String, CompletableDeferred<String?>>()

    suspend fun <T> get(key: String, serializer: KSerializer<T>): T? {
        val e = dao.get(key) ?: return null
        if (e.expiresAtMs != null && e.expiresAtMs!! < time.nowMs()) return null
        return runCatching { json.decodeFromString(serializer, e.json) }.getOrNull()
    }

    suspend fun <T> put(key: String, value: T, serializer: KSerializer<T>, ttlMs: Long?) {
        val now = time.nowMs()
        dao.put(ApiCacheEntity(key, json.encodeToString(serializer, value), now, ttlMs?.let { now + it }))
    }

    /** Cached value, or [fetch] it once even if several callers ask at the same time. Failures aren't cached. */
    suspend fun <T> getOrFetch(key: String, serializer: KSerializer<T>, ttlMs: Long?, fetch: suspend () -> T?): T? {
        get(key, serializer)?.let { return it }
        var owner = false
        val waiter = lock.withLock {
            inFlight[key] ?: CompletableDeferred<String?>().also { inFlight[key] = it; owner = true }
        }
        if (!owner) return waiter.await()?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
        return try {
            val value = fetch()
            if (value != null) put(key, value, serializer, ttlMs)
            waiter.complete(value?.let { json.encodeToString(serializer, it) })
            value
        } catch (t: Throwable) {
            waiter.complete(null)
            throw t
        } finally {
            lock.withLock { inFlight.remove(key) }
        }
    }

    companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val SEARCH_TTL_MS = 30 * DAY_MS
        const val FAILED_LOOKUP_TTL_MS = 7 * DAY_MS
    }
}
