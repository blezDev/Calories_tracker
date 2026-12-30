package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.ApiCacheDao
import com.blez.caloriestracker.core.database.entity.ApiCacheEntity
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps ExerciseDB inside the free plan: counts calls per calendar month and stops at [SOFT_LIMIT]
 * (the plan allows 2,000). Also trusts the server's remaining count and backs off for a day after a 429.
 * The counter lives in api_cache under a "meta:" key so it survives restarts without another store.
 */
@Singleton
class QuotaGuard @Inject constructor(private val dao: ApiCacheDao, private val time: TimeProvider) {

    private fun monthKey() = "meta:quota:exercisedb:" + time.today().toString().take(7)

    suspend fun canCall(): Boolean {
        val pause = dao.get(PAUSE_KEY)?.json?.toLongOrNull() ?: 0
        if (pause > time.nowMs()) return false
        return used() < SOFT_LIMIT
    }

    suspend fun used(): Int = dao.get(monthKey())?.json?.toIntOrNull() ?: 0

    /** Records one call and reads the rate-limit headers. Returns the body when the call succeeded. */
    suspend fun <T> record(response: Response<T>): T? {
        val now = time.nowMs()
        val remaining = response.headers()["X-RateLimit-Requests-Remaining"]?.toIntOrNull()
        val limit = response.headers()["X-RateLimit-Requests-Limit"]?.toIntOrNull()
        val counted = used() + 1
        // If the server says fewer remain than we think, believe the server.
        val serverUsed = if (remaining != null && limit != null) limit - remaining else 0
        dao.put(ApiCacheEntity(monthKey(), maxOf(counted, serverUsed).toString(), now, null))
        if (response.code() == 429) dao.put(ApiCacheEntity(PAUSE_KEY, (now + ApiCache.DAY_MS).toString(), now, null))
        return if (response.isSuccessful) response.body() else null
    }

    companion object {
        const val SOFT_LIMIT = 1_500
        private const val PAUSE_KEY = "meta:quota:exercisedb:pausedUntil"
    }
}
