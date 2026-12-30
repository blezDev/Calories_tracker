package com.blez.caloriestracker.feature.food.impl.label

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.domain.calc.LabelField
import com.blez.caloriestracker.core.domain.calc.LabelReading
import com.blez.caloriestracker.core.domain.calc.NutritionLabelParser
import com.blez.caloriestracker.core.domain.calc.OcrLine
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.FoodCategory
import com.blez.caloriestracker.core.model.PlateSlot
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The confirm form: everything editable as text; values are per 100 g/ml. */
internal data class LabelForm(
    val name: String = "",
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val servingG: String = "",
    val servingLabel: String = "1 serving",
    val liquid: Boolean = false,
    val veg: Boolean = true,
    val category: FoodCategory = FoodCategory.SNACK,
    val unsure: Set<LabelField> = emptySet(),
    val fromServing: Boolean = false,
) {
    fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
    val valid: Boolean get() = name.isNotBlank() && num(kcal) != null && (num(servingG) ?: 0.0) > 0
}

internal enum class ScanStage { CAMERA, READING, FORM }

internal data class LabelScanState(
    val stage: ScanStage = ScanStage.CAMERA,
    val form: LabelForm = LabelForm(),
    val found: Int = 0,
    val error: String? = null,
)

@HiltViewModel
internal class LabelScanViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val foods: FoodRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val _state = MutableStateFlow(LabelScanState())
    val state: StateFlow<LabelScanState> = _state
    private val latin = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagari = TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    fun onPhoto(bitmap: Bitmap, rotation: Int) = read(InputImage.fromBitmap(bitmap, rotation))

    fun onPicked(uri: Uri) = runCatching { read(InputImage.fromFilePath(context, uri)) }
        .onFailure { _state.update { s -> s.copy(error = "Couldn't open that photo") } }

    private fun read(image: InputImage) {
        _state.update { it.copy(stage = ScanStage.READING, error = null) }
        viewModelScope.launch {
            val reading = runCatching {
                // English first; Hindi labels (Devanagari) only when English found too little.
                val a = NutritionLabelParser.parse(latin.process(image).await().lines())
                if (a.found >= 3) a
                else {
                    val b = runCatching { NutritionLabelParser.parse(devanagari.process(image).await().lines()) }.getOrNull()
                    if (b != null && b.found > a.found) b else a
                }
            }.getOrNull()
            if (reading == null || reading.found == 0) {
                haptics.play(HapticEvent.WARNING)
                _state.update {
                    it.copy(stage = ScanStage.CAMERA, error = "Couldn't find a nutrition table. Fill the frame with the table, hold steady, and avoid glare.")
                }
                return@launch
            }
            haptics.play(HapticEvent.SUCCESS)
            // Packaged foods show a green/brown dot; default to veg and let the user flip it.
            val veg = true
            _state.update { it.copy(stage = ScanStage.FORM, form = reading.toForm(veg), found = reading.found) }
        }
    }

    /** Skip the camera and type the table in. */
    fun manual() = _state.update { it.copy(stage = ScanStage.FORM, form = LabelForm(servingG = "100", servingLabel = "100 g")) }
    fun retake() = _state.update { it.copy(stage = ScanStage.CAMERA, error = null) }
    fun edit(transform: (LabelForm) -> LabelForm) = _state.update { it.copy(form = transform(it.form)) }

    /** Saves a custom food whose portion is the serving; returns its id. */
    fun save(done: (Long) -> Unit) = viewModelScope.launch {
        val f = _state.value.form
        if (!f.valid) return@launch
        val g = f.num(f.servingG)!!
        val k = g / 100.0
        val id = foods.addCustomFood(
            Food(
                id = 0, name = f.name.trim(), aliases = emptyList(),
                portionLabel = f.servingLabel.ifBlank { "${fmt(g)} ${if (f.liquid) "ml" else "g"}" }, portionGrams = g,
                kcal = (f.num(f.kcal) ?: 0.0) * k, proteinG = (f.num(f.protein) ?: 0.0) * k,
                carbsG = (f.num(f.carbs) ?: 0.0) * k, fatG = (f.num(f.fat) ?: 0.0) * k,
                category = f.category, plateSlot = if (f.liquid) PlateSlot.KATORI else PlateSlot.SIDE, isVeg = f.veg, isCustom = true,
            ),
        )
        haptics.play(HapticEvent.SUCCESS)
        done(id)
    }

    override fun onCleared() { latin.close(); devanagari.close() }

    private fun LabelReading.toForm(veg: Boolean): LabelForm {
        val serving = servingG
        return LabelForm(
            name = nameGuess.orEmpty(),
            kcal = kcal?.let(::fmt).orEmpty(), protein = proteinG?.let(::fmt).orEmpty(),
            carbs = carbsG?.let(::fmt).orEmpty(), fat = fatG?.let(::fmt).orEmpty(),
            servingG = fmt(serving ?: 100.0),
            servingLabel = serving?.let { "1 serving (${fmt(it)} ${if (liquid) "ml" else "g"})" } ?: "100 ${if (liquid) "ml" else "g"}",
            liquid = liquid, veg = veg, category = if (liquid) FoodCategory.DRINK else FoodCategory.SNACK,
            unsure = unsure + (if (serving == null) setOf(LabelField.SERVING) else emptySet()),
            fromServing = fromServing,
        )
    }
}

internal fun fmt(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else "%.1f".format(v)

private fun Text.lines(): List<OcrLine> = textBlocks.flatMap { b -> b.lines }.mapNotNull { l ->
    val r = l.boundingBox ?: return@mapNotNull null
    OcrLine(l.text, r.left, r.top, r.right, r.bottom)
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}
