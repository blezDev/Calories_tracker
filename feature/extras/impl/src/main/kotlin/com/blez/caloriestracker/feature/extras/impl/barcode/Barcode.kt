package com.blez.caloriestracker.feature.extras.impl.barcode

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.domain.repository.BarcodeLookup
import com.blez.caloriestracker.core.domain.repository.FoodRepository
import com.blez.caloriestracker.core.haptics.HapticEngine
import com.blez.caloriestracker.core.haptics.HapticEvent
import com.blez.caloriestracker.core.model.BarcodeProduct
import com.blez.caloriestracker.core.model.Food
import com.blez.caloriestracker.core.model.FoodCategory
import com.blez.caloriestracker.core.model.PlateSlot
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import com.blez.caloriestracker.feature.extras.impl.ExtrasScreen
import com.blez.caloriestracker.feature.extras.impl.ExtrasTopBar
import com.blez.caloriestracker.feature.extras.impl.GbField
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import javax.inject.Inject
import kotlin.math.roundToInt

sealed interface BarcodeStage {
    data object Scanning : BarcodeStage
    data class Looking(val code: String) : BarcodeStage
    data class Found(val product: BarcodeProduct) : BarcodeStage
    data class NotFound(val code: String) : BarcodeStage
    data class Failed(val code: String, val message: String) : BarcodeStage
}

data class BarcodeUi(
    val stage: BarcodeStage = BarcodeStage.Scanning,
    val name: String = "",
    /** Portion in g/ml for the saved food. */
    val portion: String = "",
    val veg: Boolean = true,
)

@HiltViewModel
class BarcodeViewModel @Inject constructor(
    private val lookup: BarcodeLookup,
    private val foods: FoodRepository,
    private val haptics: HapticEngine,
) : ViewModel() {
    private val _ui = MutableStateFlow(BarcodeUi())
    val ui: StateFlow<BarcodeUi> = _ui
    private val _saved = Channel<Long>(Channel.BUFFERED)
    val saved = _saved.receiveAsFlow()

    fun onCode(code: String) {
        if (_ui.value.stage !is BarcodeStage.Scanning) return
        haptics.play(HapticEvent.SUCCESS)
        _ui.update { it.copy(stage = BarcodeStage.Looking(code)) }
        viewModelScope.launch {
            lookup.find(code).fold(
                onSuccess = { p ->
                    _ui.update {
                        if (p == null) it.copy(stage = BarcodeStage.NotFound(code))
                        else it.copy(
                            stage = BarcodeStage.Found(p),
                            name = listOfNotNull(p.brand?.takeIf { b -> !p.name.contains(b, true) }, p.name).joinToString(" "),
                            portion = fmt(p.servingG ?: 100.0),
                        )
                    }
                },
                onFailure = { e -> _ui.update { it.copy(stage = BarcodeStage.Failed(code, e.message ?: "No connection")) } },
            )
        }
    }

    fun retry() = (_ui.value.stage as? BarcodeStage.Failed)?.let { f -> _ui.update { it.copy(stage = BarcodeStage.Scanning) }; onCode(f.code) }
    fun rescan() = _ui.update { BarcodeUi() }
    fun onName(n: String) = _ui.update { it.copy(name = n) }
    fun onPortion(p: String) = _ui.update { it.copy(portion = p.filter { c -> c.isDigit() || c == '.' }.take(6)) }
    fun onVeg(v: Boolean) = _ui.update { it.copy(veg = v) }

    fun save() = viewModelScope.launch {
        val u = _ui.value
        val p = (u.stage as? BarcodeStage.Found)?.product ?: return@launch
        val g = u.portion.toDoubleOrNull()?.takeIf { it > 0 } ?: return@launch
        val k = g / 100.0
        val unit = if (p.liquid) "ml" else "g"
        val label = if (p.servingG != null && kotlin.math.abs(g - p.servingG!!) < 0.5 && p.servingLabel != null) p.servingLabel!! else "${fmt(g)} $unit"
        // Scanned before with the same portion: reuse that food instead of saving a duplicate.
        val existing = foods.foods.first().firstOrNull { it.isCustom && p.code in it.aliases && kotlin.math.abs(it.portionGrams - g) < 0.5 }
        val id = existing?.id ?: foods.addCustomFood(
            Food(
                id = 0, name = u.name.trim().ifBlank { p.name }, aliases = listOf(p.code),
                portionLabel = label, portionGrams = g,
                kcal = p.kcal100 * k, proteinG = p.protein100 * k, carbsG = p.carbs100 * k, fatG = p.fat100 * k,
                category = if (p.liquid) FoodCategory.DRINK else FoodCategory.SNACK,
                plateSlot = if (p.liquid) PlateSlot.KATORI else PlateSlot.SIDE, isVeg = u.veg, isCustom = true,
            ),
        )
        haptics.play(HapticEvent.SUCCESS)
        _saved.send(id)
    }
}

private fun fmt(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.1f".format(d)

@Composable
internal fun BarcodeScreen(vm: BarcodeViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit, onScanLabel: () -> Unit) {
    val u by vm.ui.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.saved.collect(onSaved) }
    when (val s = u.stage) {
        BarcodeStage.Scanning, is BarcodeStage.Looking -> ScanStage(s is BarcodeStage.Looking, vm::onCode, onBack)
        is BarcodeStage.Found -> ExtrasScreen("Add product", onBack) {
            item {
                GbCard {
                    val p = s.product
                    Overline("Found · ${p.code}")
                    GbField(u.name, vm::onName, "Name")
                    val unit = if (p.liquid) "ml" else "g"
                    Text("Per 100 $unit: ${p.kcal100.roundToInt()} kcal · ${fmt(p.protein100)} g protein · ${fmt(p.carbs100)} g carbs · ${fmt(p.fat100)} g fat", style = Gb.type.label, color = Gb.spec.textMuted)
                    GbField(u.portion, vm::onPortion, "One portion ($unit)" + (p.servingLabel?.let { " · pack says $it" } ?: ""), number = true)
                    val g = u.portion.toDoubleOrNull() ?: 0.0
                    Text("${(p.kcal100 * g / 100).roundToInt()} kcal · ${fmt(p.protein100 * g / 100)} g protein per portion", style = Gb.type.title, color = Gb.spec.text)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Vegetarian", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                        Switch(u.veg, vm::onVeg, colors = SwitchDefaults.colors(checkedTrackColor = Gb.spec.accent, checkedThumbColor = Gb.spec.onAccent))
                    }
                    PrimaryButton("Save and add to plate", vm::save, enabled = g > 0)
                    Text("Data from Open Food Facts, a free community database. Check it against the pack.", style = Gb.type.label, color = Gb.spec.textMuted)
                }
            }
        }
        is BarcodeStage.NotFound -> ExtrasScreen("Not found", onBack) {
            item {
                GbCard {
                    Text("This product isn't in Open Food Facts yet (${s.code}).", style = Gb.type.body, color = Gb.spec.text)
                    Text("Scan its nutrition label instead and Gym Buddy will save it as your own food.", style = Gb.type.body, color = Gb.spec.textMuted)
                    PrimaryButton("Scan the label", onScanLabel)
                    SecondaryButton("Scan another barcode", vm::rescan, Modifier.fillMaxWidth())
                }
            }
        }
        is BarcodeStage.Failed -> ExtrasScreen("Couldn't look it up", onBack) {
            item {
                GbCard {
                    Text("Looking up a barcode needs the internet. Found products are saved on your phone, so this is needed only once per product.", style = Gb.type.body, color = Gb.spec.text)
                    Text(s.message, style = Gb.type.label, color = Gb.spec.textMuted)
                    PrimaryButton("Try again", { vm.retry() })
                    SecondaryButton("Scan the label instead", onScanLabel, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun ScanStage(busy: Boolean, onCode: (String) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var manual by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Gb.spec.background).imePadding()) {
        ExtrasTopBar("Scan barcode", onBack)
        Box(Modifier.fillMaxWidth().weight(1f).padding(16.dp).clip(RoundedCornerShape(24.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
            if (granted) {
                ScannerPreview(onCode)
                Box(Modifier.fillMaxWidth(0.8f).height(140.dp).border(3.dp, Gb.spec.accent, RoundedCornerShape(16.dp)))
                Text(if (busy) "Looking it up…" else "Point at the barcode", color = Color.White, style = Gb.type.bodyStrong,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(20.dp))
            } else {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Camera access lets Gym Buddy read barcodes. Frames are read on your phone and never saved.", color = Color.White, style = Gb.type.body)
                    PrimaryButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) })
                }
            }
        }
        Row(Modifier.padding(16.dp, 0.dp, 16.dp, 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GbField(manual, { manual = it.filter(Char::isDigit).take(14) }, "Or type the number", Modifier.weight(1f), number = true)
            SecondaryButton("Find", { if (manual.length >= 6) onCode(manual) })
        }
    }
}

@Composable
private fun ScannerPreview(onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val scanner: BarcodeScanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E).build(),
        )
    }
    DisposableEffect(Unit) {
        val executor = Executors.newSingleThreadExecutor()
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            val p = ProcessCameraProvider.awaitInstance(context)
            provider = p
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                scanner.process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
                    .addOnSuccessListener { codes -> codes.firstNotNullOfOrNull { it.rawValue?.takeIf { v -> v.length >= 6 } }?.let { v -> ContextCompat.getMainExecutor(context).execute { onCode(v) } } }
                    .addOnCompleteListener { proxy.close() }
            }
            p.unbindAll()
            runCatching { p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis) }
        }
        onDispose { job.cancel(); provider?.unbindAll(); scanner.close(); executor.shutdown() }
    }
    AndroidView({ view }, Modifier.fillMaxSize())
}
