package com.blez.caloriestracker.core.data.remote

import com.blez.caloriestracker.core.common.Dispatcher
import com.blez.caloriestracker.core.common.GbDispatcher
import com.blez.caloriestracker.core.domain.repository.BarcodeLookup
import com.blez.caloriestracker.core.model.BarcodeProduct
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject

/**
 * Open Food Facts (free, no key). The shared client sends a generic User-Agent with no personal details.
 * Found products are cached forever; "not found" for a week, so new products can show up later.
 */
internal class BarcodeLookupImpl @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val cache: ApiCache,
    @Dispatcher(GbDispatcher.IO) private val io: CoroutineDispatcher,
) : BarcodeLookup {
    /** Cached marker for "not in Open Food Facts". */
    private val notFound = BarcodeProduct(code = "", name = "", kcal100 = 0.0, protein100 = 0.0, carbs100 = 0.0, fat100 = 0.0)

    override suspend fun find(code: String): Result<BarcodeProduct?> = withContext(io) {
        val clean = code.filter { it.isDigit() }
        if (clean.length !in 6..14) return@withContext Result.success(null)
        val key = "off:$clean"
        cache.get(key, BarcodeProduct.serializer())?.let { return@withContext Result.success(it.takeIf { p -> p.code.isNotEmpty() }) }
        runCatching {
            val req = Request.Builder()
                .url("https://world.openfoodfacts.org/api/v2/product/$clean.json?fields=product_name,product_name_en,brands,nutriments,serving_size,serving_quantity,quantity")
                .build()
            val body = client.newCall(req).execute().use { r ->
                if (r.code == 404) null else if (!r.isSuccessful) error("HTTP ${r.code}") else r.body.string()
            }
            val product = body?.let { parse(clean, it) }
            cache.put(key, product ?: notFound, BarcodeProduct.serializer(), if (product == null) ApiCache.FAILED_LOOKUP_TTL_MS else null)
            product
        }
    }

    private fun parse(code: String, body: String): BarcodeProduct? {
        val root = json.parseToJsonElement(body).jsonObject
        if (root["status"]?.jsonPrimitive?.contentOrNull == "0") return null
        val p = root["product"] as? JsonObject ?: return null
        val n = p["nutriments"] as? JsonObject ?: return null
        fun num(k: String) = n[k]?.jsonPrimitive?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }
        val kcal = num("energy-kcal_100g") ?: num("energy_100g")?.let { it / 4.184 } ?: return null
        val name = listOf("product_name", "product_name_en").firstNotNullOfOrNull { p[it]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { s -> s.isNotEmpty() } } ?: return null
        val servingG = p["serving_quantity"]?.jsonPrimitive?.let { it.doubleOrNull ?: it.contentOrNull?.toDoubleOrNull() }?.takeIf { it in 1.0..2000.0 }
        val servingLabel = p["serving_size"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val qty = p["quantity"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
        return BarcodeProduct(
            code = code,
            name = name,
            brand = p["brands"]?.jsonPrimitive?.contentOrNull?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() },
            kcal100 = kcal,
            protein100 = num("proteins_100g") ?: 0.0,
            carbs100 = num("carbohydrates_100g") ?: 0.0,
            fat100 = num("fat_100g") ?: 0.0,
            servingG = servingG,
            servingLabel = servingLabel,
            liquid = Regex("""\d\s*(ml|l|cl)\b""").containsMatchIn(qty) || servingLabel.orEmpty().lowercase().contains("ml"),
        )
    }

}
