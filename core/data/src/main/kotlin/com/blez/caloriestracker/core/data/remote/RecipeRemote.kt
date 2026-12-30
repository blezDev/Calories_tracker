package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.ApiKeys
import com.blez.caloriestracker.core.common.TimeProvider
import com.blez.caloriestracker.core.database.dao.ApiCacheDao
import com.blez.caloriestracker.core.database.entity.ApiCacheEntity
import com.blez.caloriestracker.core.domain.calc.AirFryerAdapter
import com.blez.caloriestracker.core.domain.calc.PantryVocab
import com.blez.caloriestracker.core.model.DiscoverPage
import com.blez.caloriestracker.core.model.MealType
import com.blez.caloriestracker.core.model.Recipe
import com.blez.caloriestracker.core.model.RecipeCategory
import com.blez.caloriestracker.core.model.RecipeDiet
import com.blez.caloriestracker.core.model.RecipeIngredient
import com.blez.caloriestracker.core.model.RecipeStep
import com.blez.caloriestracker.core.network.recipeapi.RecipeApi
import com.blez.caloriestracker.core.network.recipeapi.RecipeDto
import com.blez.caloriestracker.core.network.recipeapi.RecipePageDto
import kotlinx.serialization.builtins.serializer
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** Cached page, stored as "page|hasMore|id,id,..." (core:data has no serialization plugin). */
private data class CachedPage(val ids: List<String>, val page: Int, val hasMore: Boolean) {
    fun encode() = "$page|$hasMore|${ids.joinToString(",")}"
    companion object {
        fun decode(s: String): CachedPage? {
            val parts = s.split('|', limit = 3)
            if (parts.size != 3) return null
            return CachedPage(parts[2].split(',').filter { it.isNotBlank() }, parts[0].toIntOrNull() ?: return null, parts[1].toBoolean())
        }
    }
}

/**
 * RecipeAPI "Discover more". Free plan: 500 calls a month for every install sharing the key, so this
 * stops at [SOFT_LIMIT], caches every page for 30 days and every recipe forever, and backs off for a
 * day after a 429. All failures fall back to bundled recipes in the UI.
 */
@Singleton
class RecipeRemote @Inject constructor(
    private val api: RecipeApi,
    private val cache: ApiCache,
    private val dao: ApiCacheDao,
    private val keys: ApiKeys,
    private val time: TimeProvider,
) {
    private fun monthKey() = "meta:quota:recipeapi:" + time.today().toString().take(7)
    private suspend fun used() = dao.get(monthKey())?.json?.toIntOrNull() ?: 0
    private suspend fun paused() = (dao.get(PAUSE_KEY)?.json?.toLongOrNull() ?: 0) > time.nowMs()
    suspend fun callsLeft() = (SOFT_LIMIT - used()).coerceAtLeast(0)

    suspend fun cached(id: String): Recipe? = cache.get(recipeKey(id), Recipe.serializer())

    suspend fun search(query: String, page: Int, vegOnly: Boolean): DiscoverPage {
        val q = query.trim().lowercase()
        val key = "recipeapi:search:indian:${if (vegOnly) "veg" else "all"}:$q:$page"
        return load(key, page) {
            api.search(
                search = q.ifEmpty { null }, searchIn = if (q.isEmpty()) null else "both",
                cuisine = "indian", dietaryTag = if (vegOnly) "vegetarian" else null, page = page,
            )
        }
    }

    suspend fun byIngredients(keys: Collection<String>, vegOnly: Boolean): DiscoverPage {
        val words = keys.filter { it !in PantryVocab.staples }.map { PantryVocab.label(it).lowercase() }.sorted().take(6)
        if (words.isEmpty()) return DiscoverPage(emptyList(), 1, false, callsLeft())
        val key = "recipeapi:ingredients:${if (vegOnly) "veg" else "all"}:${words.joinToString(",")}"
        return load(key, 1) { api.search(ingredients = words.joinToString(","), dietaryTag = if (vegOnly) "vegetarian" else null) }
    }

    private suspend fun load(key: String, page: Int, call: suspend () -> Response<RecipePageDto>): DiscoverPage {
        cache.get(key, String.serializer())?.let(CachedPage::decode)?.let { c ->
            val list = c.ids.mapNotNull { cached(it) }
            if (list.size == c.ids.size) return DiscoverPage(list, c.page, c.hasMore, callsLeft(), fromCache = true)
        }
        if (keys.recipeApi.isBlank()) return DiscoverPage(emptyList(), page, false, 0, "Online recipes need the RecipeAPI key in this build.")
        if (paused() || used() >= SOFT_LIMIT) return DiscoverPage(emptyList(), page, false, 0, "Online recipe limit reached for this month. Bundled recipes still work.")
        val res = runCatching { call() }.getOrElse { return DiscoverPage(emptyList(), page, false, callsLeft(), "You're offline. Bundled recipes still work.") }
        record(res.code())
        val body = res.body()
        if (!res.isSuccessful || body == null) {
            val why = if (res.code() == 429) "Online recipe limit reached. Try again tomorrow." else "RecipeAPI didn't answer (${res.code()})."
            return DiscoverPage(emptyList(), page, false, callsLeft(), why)
        }
        val recipes = body.data.map { it.toRecipe() }
        recipes.forEach { cache.put(recipeKey(it.id), it, Recipe.serializer(), null) }
        val hasMore = (body.meta?.lastPage ?: 1) > page
        cache.put(key, CachedPage(recipes.map { it.id }, page, hasMore).encode(), String.serializer(), ApiCache.SEARCH_TTL_MS)
        return DiscoverPage(recipes, page, hasMore, callsLeft())
    }

    private suspend fun record(code: Int) {
        val now = time.nowMs()
        dao.put(ApiCacheEntity(monthKey(), (used() + 1).toString(), now, null))
        if (code == 429) dao.put(ApiCacheEntity(PAUSE_KEY, (now + ApiCache.DAY_MS).toString(), now, null))
    }

    private fun recipeKey(id: String) = "recipeapi:recipe:$id"

    private fun RecipeDto.toRecipe(): Recipe {
        val category = when (mealType) {
            "starter", "appetizer" -> RecipeCategory.STARTER
            "snack" -> RecipeCategory.SNACK
            "side_dish", "sauce" -> RecipeCategory.SIDE
            "breakfast", "brunch" -> RecipeCategory.BREAKFAST
            "dessert" -> RecipeCategory.DESSERT
            "soup" -> RecipeCategory.CURRY
            else -> RecipeCategory.MAIN
        }
        val meals = when (category) {
            RecipeCategory.BREAKFAST -> listOf(MealType.BREAKFAST)
            RecipeCategory.SNACK, RecipeCategory.STARTER, RecipeCategory.DESSERT -> listOf(MealType.SNACK)
            else -> listOf(MealType.LUNCH, MealType.DINNER)
        }
        // Unknown diet is treated as non-veg so it never shows in a veg filter by mistake.
        val diet = when {
            "vegan" in dietaryTags -> RecipeDiet.VEGAN
            "vegetarian" in dietaryTags -> RecipeDiet.VEG
            else -> RecipeDiet.NONVEG
        }
        val spec = AirFryerAdapter.spec(instructions, cookTime.coerceAtLeast(10))
        return Recipe(
            id = "api-$id",
            name = name.trim(),
            description = description,
            cuisine = cuisine?.replaceFirstChar { it.uppercase() } ?: "Indian",
            mealTypes = meals, diet = diet, category = category,
            servings = servings.coerceAtLeast(1), prepMin = prepTime, cookMin = spec.minutes,
            kcal = kcal.roundToInt(), proteinG = protein.roundToInt(), carbsG = 0, fatG = 0,
            ingredients = ingredients.map { i ->
                val qty = listOfNotNull(i.quantity?.let { q -> if (q % 1.0 == 0.0) q.toInt().toString() else q.toString() }, i.unit).joinToString(" ")
                val isOil = i.name.contains("oil", true) && !i.name.contains("spray", true)
                RecipeIngredient(
                    text = if (isOil) "1 tsp ${i.name.lowercase()} (spray)" else listOf(qty, i.name).filter { it.isNotBlank() }.joinToString(" "),
                    key = if (i.category == "spice") "spices" else PantryVocab.keyFor(i.name),
                    optional = i.optional,
                )
            },
            steps = instructions.map { RecipeStep(AirFryerAdapter.step(it, spec)) } +
                RecipeStep("Air fry at ${spec.tempC} °C" + (spec.flipAtMin?.let { ", turning at $it min" } ?: "") + ".", spec.minutes * 60),
            airFryer = spec,
            tags = dietaryTags + listOfNotNull(difficulty),
            adapted = true,
            partialMacros = true,
            source = "RecipeAPI",
        )
    }

    companion object {
        /** The free plan allows 500 a month shared by all installs; keep a margin. */
        const val SOFT_LIMIT = 400
        private const val PAUSE_KEY = "meta:quota:recipeapi:pausedUntil"
    }
}
