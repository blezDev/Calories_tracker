package com.blez.caloriestracker.core.llm

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.blez.caloriestracker.core.domain.calc.DishParser
import com.blez.caloriestracker.core.domain.repository.MealVision
import com.blez.caloriestracker.core.domain.repository.SeenDish
import com.google.android.gms.tasks.Task
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Gemini Nano (multimodal, on-device via AICore) names the dishes and portions when the phone supports it.
 * Otherwise ML Kit's bundled image labeller gives generic food words to search with.
 */
@Singleton
internal class MealVisionImpl @Inject constructor() : MealVision {
    private val nano by lazy { Generation.getClient() }
    private val labeler by lazy { ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.55f).build()) }

    private suspend fun nanoReady() = runCatching { nano.checkStatus() == FeatureStatus.AVAILABLE }.getOrDefault(false)

    override suspend fun mode(): String = if (nanoReady()) "nano" else "labels"

    override suspend fun dishes(jpeg: ByteArray): List<SeenDish> = withContext(Dispatchers.Default) {
        val bmp = decode(jpeg) ?: return@withContext emptyList()
        if (nanoReady()) {
            val text = withTimeoutOrNull(25_000) {
                runCatching { nano.generateContent(generateContentRequest(ImagePart(bmp), TextPart(PROMPT)) {}).candidates.firstOrNull()?.text }.getOrNull()
            }
            val parsed = text?.let(DishParser::parse).orEmpty()
            if (parsed.isNotEmpty()) return@withContext parsed
        }
        val labels = runCatching { labeler.process(InputImage.fromBitmap(bmp, 0)).await() }.getOrNull().orEmpty()
        labels.map { it.text.lowercase() }.filter { it in FOOD_WORDS }.map { SeenDish(FOOD_WORDS.getValue(it)) }.distinctBy { it.name }
    }

    private fun decode(jpeg: ByteArray): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / sample > 1024) sample *= 2
        return BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    private companion object {
        const val PROMPT = "You are a nutrition assistant for Indian home food. List every distinct food or drink in this photo, " +
            "one per line, as: dish name | count | unit. Use common Indian names (roti, dal tadka, jeera rice, paneer butter masala, " +
            "aloo gobi, curd, salad, chaas). Count rotis/pieces; use katori or bowl for curries and dal, plate for rice. " +
            "Use the plate or katori size to judge portions. No other text. If there is no food, reply: none"
        /** Generic labeller words → the closest search term in our food list. */
        val FOOD_WORDS = mapOf(
            "bread" to "roti", "flatbread" to "roti", "rice" to "rice", "curry" to "curry", "soup" to "dal", "salad" to "salad",
            "egg" to "egg", "fruit" to "fruit", "banana" to "banana", "apple" to "apple", "milk" to "milk", "tea" to "chai",
            "coffee" to "coffee", "chicken" to "chicken", "fish" to "fish", "meat" to "chicken", "vegetable" to "sabzi",
            "cake" to "cake", "cookie" to "biscuit", "juice" to "juice", "yogurt" to "curd", "noodle" to "noodles",
            "pizza" to "pizza", "sandwich" to "sandwich", "pasta" to "pasta", "potato" to "aloo", "cheese" to "paneer",
        )
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}
