package com.blez.caloriestracker.core.data.repository

import com.blez.caloriestracker.core.data.remote.ImageLookup
import com.blez.caloriestracker.core.database.RecipeAssets
import com.blez.caloriestracker.core.domain.repository.RecipeRepository
import com.blez.caloriestracker.core.model.ImageHit
import com.blez.caloriestracker.core.model.Recipe
import javax.inject.Inject

class RecipeRepositoryImpl @Inject constructor(
    private val assets: RecipeAssets,
    private val images: ImageLookup,
    private val remote: com.blez.caloriestracker.core.data.remote.RecipeRemote,
) : RecipeRepository {
    override suspend fun all(): List<Recipe> = assets.load()
    override suspend fun byId(id: String): Recipe? =
        if (id.startsWith("api-")) remote.cached(id) else assets.load().firstOrNull { it.id == id }
    override suspend fun discover(query: String, page: Int, vegOnly: Boolean) = remote.search(query, page, vegOnly)
    override suspend fun discoverByIngredients(keys: Collection<String>, vegOnly: Boolean) = remote.byIngredients(keys, vegOnly)
    override suspend fun cachedPhoto(recipe: Recipe): ImageHit? = images.cached(query(recipe))
    override suspend fun photo(recipe: Recipe): ImageHit? = images.find(query(recipe))

    /** "Air-fryer paneer tikka" -> "paneer tikka indian food". */
    private fun query(r: Recipe) = r.name.lowercase().replace(Regex("\\(.*?\\)|air-fryer|lite"), "").trim() + " indian food"
}
