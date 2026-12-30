package com.blez.caloriestracker.feature.grooming.impl.scan

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.ui.PrimaryButton
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private val Amber = Color(0xFFFFB74D)

@Composable
internal fun ScanScreen(vm: ScanViewModel, onClose: () -> Unit, onSaved: (needQuiz: Boolean) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(Unit) { vm.result.collect { r -> if (r is ScanResult.Saved) onSaved(r.needQuiz) } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) ScanContent(vm, onClose)
        else Column(
            Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "The face scan uses the camera. Photos stay in the app's private storage and are never uploaded.",
                style = Gb.type.body, color = Color.White, textAlign = TextAlign.Center,
            )
            PrimaryButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) })
            Text("Not now", style = Gb.type.bodyStrong, color = Color.White, modifier = Modifier.clickable(onClick = onClose).padding(12.dp))
        }
    }
}

@Composable
private fun ScanContent(vm: ScanViewModel, onClose: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val ratio = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val capture = remember(s.frontLens) {
        ImageCapture.Builder().setResolutionSelector(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val flash = remember { Animatable(0f) }

    DisposableEffect(s.frontLens) {
        val analyzer = FaceFrameAnalyzer(vm::onFrame)
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            val p = ProcessCameraProvider.awaitInstance(context)
            provider = p
            val preview = Preview.Builder().setResolutionSelector(ratio).build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setResolutionSelector(ratio)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                .also { it.setAnalyzer(executor, analyzer) }
            val selector = if (s.frontLens) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            p.unbindAll()
            runCatching { p.bindToLifecycle(owner, selector, preview, capture, analysis) }
        }
        onDispose { job.cancel(); provider?.unbindAll(); analyzer.close() }
    }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }

    fun takePicture() {
        if (s.busy) return
        vm.captureStarted()
        scope.launch { flash.snapTo(0.8f); flash.animateTo(0f, tween(350)) }
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = image.toBitmap()
                val rot = image.imageInfo.rotationDegrees
                image.close()
                vm.onPhoto(bmp, rot, mirror = s.frontLens)
            }
            override fun onError(exception: ImageCaptureException) = vm.captureFailed()
        })
    }
    LaunchedEffect(capture) { vm.shoot.collect { takePicture() } }

    val maskColor by animateColorAsState(
        when (s.fit) { Fit.NONE -> Color.White; Fit.ADJUST -> Amber; Fit.OK -> Gb.spec.accent }, label = "mask",
    )

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose).semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) { Icon(GbIcons.Close, null, tint = Color.White) }
            Text(s.step.title, style = Gb.type.title, color = Color.White, modifier = Modifier.weight(1f).padding(start = 4.dp))
            Pill(if (s.voiceGuide) "Voice on" else "Voice off", vm::toggleVoice)
            Pill(if (s.frontLens) "Rear camera" else "Front camera", vm::flip)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScanStep.entries.forEach { st ->
                val c = when { st in s.done -> Gb.spec.accent; st == s.step -> Color.White; else -> Color.White.copy(alpha = 0.25f) }
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c))
            }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp))) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            Mask(s.step, maskColor, s.hold)
            Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
        }
        Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (s.busy) "Checking the photo…" else s.hint,
                    style = Gb.type.bodyStrong, textAlign = TextAlign.Center,
                    color = when { s.busy -> Color.White; s.fit == Fit.OK -> Gb.spec.accent; s.fit == Fit.ADJUST -> Amber; else -> Color.White },
                    modifier = Modifier.padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                )
                Box(
                    Modifier.size(72.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                        .background(Color.White).clickable(role = Role.Button, enabled = !s.busy) { takePicture() }
                        .semantics { contentDescription = "Take photo" },
                )
                Text("It takes the photo by itself when you're lined up", style = Gb.type.label, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

/** Head outline, jaw, ear markers, eye and centre lines; the arc fills while you hold still. */
@Composable
private fun Mask(step: ScanStep, color: Color, hold: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width; val h = size.height
        val stroke = 3.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
        val cx = w / 2
        val top = h * 0.17f; val bottom = h * 0.74f
        val half = w * 0.26f
        val head = Path().apply {
            moveTo(cx, top)
            cubicTo(cx + half * 1.05f, top, cx + half * 1.08f, h * 0.36f, cx + half, h * 0.50f)
            cubicTo(cx + half * 0.9f, h * 0.64f, cx + half * 0.45f, bottom, cx, bottom)
            cubicTo(cx - half * 0.45f, bottom, cx - half * 0.9f, h * 0.64f, cx - half, h * 0.50f)
            cubicTo(cx - half * 1.08f, h * 0.36f, cx - half * 1.05f, top, cx, top)
        }
        drawPath(head, color, style = Stroke(stroke))
        val eyeY = h * 0.42f
        if (step == ScanStep.FRONT) {
            drawLine(color.copy(alpha = 0.7f), Offset(cx - half * 0.8f, eyeY), Offset(cx + half * 0.8f, eyeY), stroke * 0.6f, pathEffect = dash)
            drawLine(color.copy(alpha = 0.5f), Offset(cx, top + 20f), Offset(cx, bottom - 20f), stroke * 0.6f, pathEffect = dash)
            listOf(-1f, 1f).forEach { side ->
                drawLine(color, Offset(cx + side * (half + 10.dp.toPx()), eyeY), Offset(cx + side * (half + 10.dp.toPx()), eyeY + h * 0.07f), stroke, cap = StrokeCap.Round)
            }
        } else {
            drawLine(color.copy(alpha = 0.7f), Offset(cx - half * 0.8f, eyeY), Offset(cx + half * 0.8f, eyeY), stroke * 0.6f, pathEffect = dash)
            // Turn arrows on both sides: either direction works for the first profile.
            listOf(-1f, 1f).forEach { side ->
                val x = cx + side * (half + 26.dp.toPx())
                drawLine(color, Offset(x - side * 10.dp.toPx(), h * 0.47f), Offset(x + side * 6.dp.toPx(), h * 0.50f), stroke, cap = StrokeCap.Round)
                drawLine(color, Offset(x - side * 10.dp.toPx(), h * 0.53f), Offset(x + side * 6.dp.toPx(), h * 0.50f), stroke, cap = StrokeCap.Round)
            }
        }
        if (hold > 0f) {
            val r = 30.dp.toPx()
            drawArc(color, -90f, 360f * hold, false, Offset(cx - r, h * 0.86f - r), Size(r * 2, r * 2), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Text(
        text, style = Gb.type.label, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.15f))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}
