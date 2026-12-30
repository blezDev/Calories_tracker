package com.blez.caloriestracker.core.model

/** One page of "Discover more" results. [error] is a short user-facing reason when nothing came back. */
data class DiscoverPage(
    val recipes: List<Recipe>,
    val page: Int,
    val hasMore: Boolean,
    val callsLeft: Int,
    val error: String? = null,
    val fromCache: Boolean = false,
)
