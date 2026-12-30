package com.blez.caloriestracker.feature.food.impl.snap

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.FoodSearch
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.domain.repository.MealVision
import com.blez.caloriestracker.core.domain.repository.SeenDish
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.core.ui.Stepper
import com.blez.caloriestracker.feature.food.impl.label.CameraPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.math.roundToInt

internal data class SnapItem(val seen: SeenDish, val food: Food?, val options: List<Food>, val portions: Double, val include: Boolean = food != null)

internal enum class SnapStage { CAMERA, READING, RESULTS }

internal data class SnapState(
    val stage: SnapStage = SnapStage.CAMERA,
    val items: List<SnapItem> = emptyList(),
    val mode: String = "",
    val error: String? = null,
) {
    val kcal: Int get() = items.filter { it.include && it.food != null }.sumOf { it.food!!.kcal * it.portions }.roundToInt()
}

@HiltViewModel
internal class SnapMealViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vision: MealVision,
    private val foods: FoodRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val _state = MutableStateFlow(SnapState())
    val state: StateFlow<SnapState> = _state

    init { viewModelScope.launch { _state.update { it.copy(mode = vision.mode()) } } }

    fun onPhoto(bitmap: Bitmap, rotation: Int) = analyse { jpeg(rotate(bitmap, rotation)) }

    fun onPicked(uri: Uri) = analyse { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("no image") }

    private fun analyse(bytes: suspend () -> ByteArray) {
        _state.update { it.copy(stage = SnapStage.READING, error = null) }
        viewModelScope.launch {
            val seen = runCatching { vision.dishes(withContext(Dispatchers.IO) { bytes() }) }.getOrDefault(emptyList())
            if (seen.isEmpty()) {
                haptics.play(HapticEvent.WARNING)
                _state.update { it.copy(stage = SnapStage.CAMERA, error = "Couldn't spot any food. Shoot from above with the whole plate in frame, in good light.") }
                return@launch
            }
            val all = foods.foods.first(); val usage = foods.usage.first()
            val items = seen.map { d ->
                val options = FoodSearch.search(all, d.name, usage, limit = 4)
                SnapItem(d, options.firstOrNull(), options, d.count)
            }
            haptics.play(HapticEvent.SUCCESS)
            _state.update { it.copy(stage = SnapStage.RESULTS, items = items) }
        }
    }

    fun toggle(i: Int) = edit(i) { it.copy(include = !it.include && it.food != null) }
    fun portions(i: Int, delta: Double) = edit(i) { it.copy(portions = (it.portions + delta).coerceIn(0.5, 10.0)) }

    /** Picking a different match teaches search: the seen name becomes an alias of the chosen food. */
    fun choose(i: Int, food: Food) {
        val seen = _state.value.items.getOrNull(i)?.seen ?: return
        edit(i) { it.copy(food = food, include = true) }
        viewModelScope.launch { runCatching { foods.addAlias(food.id, seen.name) } }
    }

    fun retake() = _state.update { SnapState(mode = it.mode) }

    /** "id:portions,…" for the thali builder to add. */
    fun encoded(): String = _state.value.items.filter { it.include && it.food != null }.joinToString(",") { "${it.food!!.id}:${it.portions}" }

    private fun edit(i: Int, f: (SnapItem) -> SnapItem) = _state.update { s -> s.copy(items = s.items.mapIndexed { j, it -> if (j == i) f(it) else it }) }

    private fun rotate(b: Bitmap, deg: Int): Bitmap = if (deg == 0) b else Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
    private fun jpeg(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
}

@Composable
internal fun SnapMealScreen(vm: SnapMealViewModel, onBack: () -> Unit, onAdd: (String) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    if (s.stage == SnapStage.RESULTS) Results(s, vm, onBack, onAdd) else Camera(s, vm, onBack)
}

@Composable
private fun Camera(s: SnapState, vm: SnapMealViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::onPicked) }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) CameraPreview(s.stage == SnapStage.READING, vm::onPhoto)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Close" }, contentAlignment = Alignment.Center) {
                    Icon(GbIcons.Close, null, tint = Color.White)
                }
                Text("Snap your meal", style = Gb.type.title, color = Color.White, modifier = Modifier.weight(1f))
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (s.stage == SnapStage.READING) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = Gb.spec.accent)
                    Text("Looking at your plate…", color = Color.White, style = Gb.type.bodyStrong)
                }
            }
            Column(Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    s.error ?: if (s.mode == "nano") "Shoot from above with the whole plate in frame. Read on your phone by Gemini Nano; nothing is uploaded."
                    else "Basic mode: this phone has no on-device Gemini Nano, so Buddy suggests food types to pick from.",
                    color = if (s.error != null) Gb.spec.warning else Color.White.copy(alpha = 0.85f), style = Gb.type.body,
                )
                SecondaryButton("From gallery", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun Results(s: SnapState, vm: SnapMealViewModel, onBack: () -> Unit, onAdd: (String) -> Unit) {
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                Icon(GbIcons.Back, null, tint = Gb.spec.text)
            }
            Text("What's on your plate", style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Text("Retake", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = vm::retake).padding(12.dp))
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Check each match and portion. Pick a different match if it's wrong: Buddy remembers for next time.", style = Gb.type.label, color = Gb.spec.textMuted) }
            itemsIndexed(s.items) { i, it -> ItemCard(it, { vm.toggle(i) }, { d -> vm.portions(i, d) }, { f -> vm.choose(i, f) }) }
        }
        PrimaryButton(
            if (s.items.any { it.include }) "Add to plate · ${s.kcal} kcal" else "Nothing selected",
            { onAdd(vm.encoded()) }, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), enabled = s.items.any { it.include },
        )
    }
}

@Composable
private fun ItemCard(item: SnapItem, onToggle: () -> Unit, onPortion: (Double) -> Unit, onChoose: (Food) -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Gb.spec.cornerRadius)).background(Gb.spec.surface)
            .border(1.dp, if (item.include) Gb.spec.accent.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(Gb.spec.cornerRadius)).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(item.include, { onToggle() }, enabled = item.food != null)
            Column(Modifier.weight(1f)) {
                Text(item.food?.name ?: "No match for \"${item.seen.name}\"", style = Gb.type.bodyStrong, color = Gb.spec.text)
                Text(
                    "Seen: ${item.seen.name}" + (item.food?.let { " · ${it.portionLabel} = ${it.kcal.roundToInt()} kcal" } ?: ""),
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
        }
        if (item.food != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Portions", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Stepper("%.1f".format(item.portions).removeSuffix(".0"), { onPortion(-0.5) }, { onPortion(0.5) })
        }
        if (item.options.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item.options.forEach { f -> ChoiceChip(f.name, f.id == item.food?.id, { onChoose(f) }) }
        }
    }
}
