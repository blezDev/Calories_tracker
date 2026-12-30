package com.blez.caloriestracker.feature.food.impl.label

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.domain.calc.LabelField
import com.blez.caloriestracker.core.model.FoodCategory
import com.blez.caloriestracker.core.ui.ChoiceChip
import com.blez.caloriestracker.core.ui.GbCard
import com.blez.caloriestracker.core.ui.Overline
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.core.ui.SecondaryButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun LabelScanScreen(vm: LabelScanViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    when (s.stage) {
        ScanStage.FORM -> LabelFormScreen(s, vm, onBack, onSaved)
        else -> CameraStage(s, vm, onBack)
    }
}

@Composable
private fun CameraStage(s: LabelScanState, vm: LabelScanViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::onPicked) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) CameraPreview(s.stage == ScanStage.READING, vm::onPhoto)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) { Icon(GbIcons.Close, null, tint = Color.White) }
                Text("Scan nutrition label", style = Gb.type.title, color = Color.White, modifier = Modifier.weight(1f))
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                // Frame guide for the table.
                Box(Modifier.fillMaxWidth().fillMaxSize(0.8f).border(2.dp, Gb.spec.accent.copy(alpha = 0.8f), RoundedCornerShape(16.dp)))
                if (s.stage == ScanStage.READING) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = Gb.spec.accent)
                        Text("Reading the label…", color = Color.White, style = Gb.type.bodyStrong)
                    }
                }
                if (!granted) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Camera access lets Gym Buddy read the label. The photo is read on your phone and never saved.", color = Color.White, style = Gb.type.body)
                    PrimaryButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) })
                }
            }
            Column(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).navigationBarsPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    s.error ?: "Fill the frame with the nutrition table. Flat, well lit, no glare.",
                    color = if (s.error != null) Gb.spec.warning else Color.White.copy(alpha = 0.85f), style = Gb.type.body,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton("From gallery", { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, Modifier.weight(1f))
                    SecondaryButton("Type it in", vm::manual, Modifier.weight(1f))
                }
            }
        }
    }
}

/** Preview with a shutter; a full-quality still gives OCR the sharpest text. */
@Composable
internal fun CameraPreview(busy: Boolean, onPhoto: (android.graphics.Bitmap, Int) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val view = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val ratio = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val capture = remember { ImageCapture.Builder().setResolutionSelector(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build() }
    DisposableEffect(Unit) {
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            val p = ProcessCameraProvider.awaitInstance(context)
            provider = p
            val preview = Preview.Builder().setResolutionSelector(ratio).build().also { it.surfaceProvider = view.surfaceProvider }
            p.unbindAll()
            runCatching { p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture) }
        }
        onDispose { job.cancel(); provider?.unbindAll() }
    }
    Box(Modifier.fillMaxSize()) {
        AndroidView({ view }, Modifier.fillMaxSize())
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 150.dp).navigationBarsPadding().size(76.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = if (busy) 0.3f else 0.9f)).border(4.dp, Gb.spec.accent, CircleShape)
                .clickable(enabled = !busy, role = Role.Button) {
                    capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
                        override fun onCaptureSuccess(image: ImageProxy) {
                            val bmp = image.toBitmap(); val rot = image.imageInfo.rotationDegrees
                            image.close(); onPhoto(bmp, rot)
                        }
                        override fun onError(exception: ImageCaptureException) = Unit
                    })
                }
                .semantics { contentDescription = "Take photo" },
        )
    }
}

@Composable
private fun LabelFormScreen(s: LabelScanState, vm: LabelScanViewModel, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val f = s.form
    val unit = if (f.liquid) "ml" else "g"
    Column(Modifier.fillMaxSize().background(Gb.spec.background).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Back, null, tint = Gb.spec.text) }
            Text("Check the label", style = Gb.type.title, color = Gb.spec.text, modifier = Modifier.weight(1f))
            Text("Retake", style = Gb.type.bodyStrong, color = Gb.spec.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = vm::retake).padding(12.dp))
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.found > 0) {
                Text(
                    "Read ${s.found} of 4 main values. " + (if (f.unsure.isNotEmpty()) "Fields outlined in orange may be wrong." else "Double-check against the pack.") +
                        if (f.fromServing) " Only per-serving values were printed; scaled to 100 $unit." else "",
                    style = Gb.type.label, color = Gb.spec.textMuted,
                )
            }
            GbCard {
                Field("Name", f.name, keyboard = KeyboardType.Text, unsure = f.name.isBlank()) { v -> vm.edit { it.copy(name = v.take(60)) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Veg", style = Gb.type.body, color = Gb.spec.text, modifier = Modifier.weight(1f))
                    Switch(f.veg, { v -> vm.edit { it.copy(veg = v) } })
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(FoodCategory.SNACK, FoodCategory.DRINK, FoodCategory.SWEET, FoodCategory.PROTEIN, FoodCategory.BREAD, FoodCategory.OTHER).forEach { c ->
                        ChoiceChip(c.name.lowercase().replaceFirstChar { it.uppercase() }, f.category == c, { vm.edit { it.copy(category = c, liquid = c == FoodCategory.DRINK) } })
                    }
                }
            }
            GbCard {
                Overline("Per 100 $unit")
                Field("Energy (kcal)", f.kcal, unsure = LabelField.KCAL in f.unsure) { v -> vm.edit { it.copy(kcal = v) } }
                Field("Protein (g)", f.protein, unsure = LabelField.PROTEIN in f.unsure) { v -> vm.edit { it.copy(protein = v) } }
                Field("Carbohydrate (g)", f.carbs, unsure = LabelField.CARBS in f.unsure) { v -> vm.edit { it.copy(carbs = v) } }
                Field("Total fat (g)", f.fat, unsure = LabelField.FAT in f.unsure) { v -> vm.edit { it.copy(fat = v) } }
                val p = f.num(f.protein); val c = f.num(f.carbs); val fa = f.num(f.fat); val k = f.num(f.kcal)
                if (p != null && c != null && fa != null && k != null) {
                    val est = (p * 4 + c * 4 + fa * 9).roundToInt()
                    if (est > 20 && kotlin.math.abs(k - est) / est > 0.2) {
                        Text("Macros add up to about $est kcal, which doesn't match $k kcal. One of the numbers may be misread.", style = Gb.type.label, color = Gb.spec.warning)
                    }
                }
            }
            GbCard {
                Overline("Your portion")
                Field("Serving size ($unit)", f.servingG, unsure = LabelField.SERVING in f.unsure) { v ->
                    vm.edit { it.copy(servingG = v, servingLabel = it.num(v)?.let { g -> "1 serving (${fmt(g)} $unit)" } ?: it.servingLabel) }
                }
                Field("Portion name", f.servingLabel, keyboard = KeyboardType.Text) { v -> vm.edit { it.copy(servingLabel = v.take(40)) } }
                val g = f.num(f.servingG); val k = f.num(f.kcal)
                if (g != null && k != null) Text("One portion = ${(k * g / 100).roundToInt()} kcal · ${fmt((f.num(f.protein) ?: 0.0) * g / 100)} g protein", style = Gb.type.bodyStrong, color = Gb.spec.accent)
            }
        }
        PrimaryButton(
            "Save & add to plate", { vm.save(onSaved) },
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), enabled = f.valid,
        )
    }
}

@Composable
private fun Field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Decimal, unsure: Boolean = false, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().let { if (unsure) it.border(2.dp, Gb.spec.warning, RoundedCornerShape(6.dp)) else it },
    )
}
