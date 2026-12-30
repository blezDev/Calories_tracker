package com.blez.caloriestracker.core.common

/** Keys baked in at build time from the private secrets repo; blank when a build has none (CI, forks). */
interface ApiKeys {
    val exerciseDb: String
    val unsplash: String
    val pixabay: String
    val recipeApi: String
}
