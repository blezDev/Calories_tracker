package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.ApiKeys
import com.blez.caloriestracker.core.network.images.PixabayApi
import com.blez.caloriestracker.core.network.images.UnsplashApi
import com.blez.caloriestracker.core.database.dao.ApiCacheDao
import com.blez.caloriestracker.core.database.entity.ImageLookupEntity
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.model.ImageHit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Finds a photo for something without media: Unsplash first, then Pixabay (if a key exists).
 * Hits are kept forever; misses are retried after 7 days (plan §8b).
 */
@Singleton
class ImageLookup @Inject constructor(
    private val unsplash: UnsplashApi,
    private val pixabay: PixabayApi,
    private val keys: ApiKeys,
    private val dao: ApiCacheDao,
    private val time: TimeProvider,
) {
    /** Only what's already cached; never touches the network. */
    suspend fun cached(query: String): ImageHit? = dao.image(query.lowercase())?.toHit()

    suspend fun find(query: String): ImageHit? {
        val key = query.lowercase()
        dao.image(key)?.let { e ->
            if (e.url != null) return e.toHit()
            // Only real "no results" answers are remembered (source = NONE); errors are retried next time.
            if (e.source == NONE && time.nowMs() - e.fetchedAtMs < ApiCache.FAILED_LOOKUP_TTL_MS) return null
        }
        var answered = false
        var hit: ImageHit? = null
        for (provider in listOf(::fromUnsplash, ::fromPixabay)) {
            val result = runCatching { provider(query) }
            if (result.isFailure) continue // bad key, offline, rate limited
            if (result.getOrNull() != Unanswered) answered = true
            hit = result.getOrNull()?.takeIf { it != Unanswered }
            if (hit != null) break
        }
        if (hit != null || answered) {
            dao.putImage(ImageLookupEntity(key, hit?.url, hit?.source ?: NONE, hit?.credit?.let { c -> "$c|${hit.creditUrl.orEmpty()}" }, time.nowMs()))
        }
        return hit
    }

    private suspend fun fromUnsplash(q: String): ImageHit? {
        if (keys.unsplash.isBlank()) return Unanswered
        val p = unsplash.search(q, "Client-ID ${keys.unsplash}").results.firstOrNull() ?: return null
        // Unsplash guidelines: hotlink their URL and credit the photographer with links back (utm tags required).
        val utm = "?utm_source=gym_buddy&utm_medium=referral"
        return ImageHit(p.urls.regular, "Unsplash", "${p.user.name} on Unsplash", p.user.links.html + utm)
    }

    private suspend fun fromPixabay(q: String): ImageHit? {
        if (keys.pixabay.isBlank()) return Unanswered
        val h = pixabay.search(keys.pixabay, q).hits.firstOrNull() ?: return null
        return ImageHit(h.webformatUrl, "Pixabay", "${h.user} on Pixabay", h.pageURL)
    }

    private companion object {
        const val NONE = "none"
        /** Marker: this provider has no key, so it neither found nor ruled anything out. */
        val Unanswered = ImageHit("", "", null, null)
    }

    private fun ImageLookupEntity.toHit(): ImageHit? {
        val u = url ?: return null
        val (c, link) = (credit ?: "").split("|", limit = 2).let { it[0].ifBlank { null } to it.getOrNull(1)?.ifBlank { null } }
        return ImageHit(u, source ?: "", c, link)
    }
}
