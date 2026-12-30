package com.blez.caloriestracker.core.domain.calc

import com.blez.caloriestracker.core.model.Food

/**
 * Alias-aware, typo-tolerant search ("chapathi" → Roti, "panner" → Paneer).
 * Ranking: exact name > alias exact > prefix > contains > fuzzy, then how often it was logged.
 */
object FoodSearch {
    fun search(foods: List<Food>, query: String, usage: Map<Long, Int> = emptyMap(), limit: Int = 30): List<Food> {
        val q = normalize(query)
        if (q.isEmpty()) return foods.sortedByDescending { usage[it.id] ?: 0 }.take(limit)
        return foods.mapNotNull { f ->
            val terms = listOf(f.name) + f.aliases
            val best = terms.maxOf { score(normalize(it), q) }
            if (best <= 0) null else f to best * 1000 + (usage[f.id] ?: 0)
        }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private fun score(term: String, q: String): Int {
        if (term == q) return 100
        if (term.startsWith(q)) return 80
        if (term.split(' ').any { it.startsWith(q) }) return 70
        if (term.contains(q)) return 50
        val words = term.split(' ')
        val maxDist = when { q.length <= 3 -> 0; q.length <= 6 -> 1; else -> 2 }
        if (maxDist > 0 && words.any { levenshtein(it.take(q.length + 1), q) <= maxDist || levenshtein(it, q) <= maxDist }) return 30
        return 0
    }

    fun normalize(s: String) = s.lowercase().trim().replace(Regex("[^a-z0-9 ]"), "").replace(Regex("\\s+"), " ")

    private fun levenshtein(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val tmp = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = tmp
            }
        }
        return dp[b.length]
    }
}
