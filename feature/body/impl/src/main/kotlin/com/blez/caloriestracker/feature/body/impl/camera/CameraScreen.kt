package com.blez.caloriestracker.feature.body.impl.camera

import android.Manifest
import android.content.pm.PackageManager
import android.view.KeyEvent as AndroidKeyEvent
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blez.caloriestracker.core.designsystem.Gb
import com.blez.caloriestracker.core.designsystem.GbIcons
import com.blez.caloriestracker.core.ui.PrimaryButton
import com.blez.caloriestracker.feature.body.impl.AlignedPhoto
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

@Composable
internal fun CameraScreen(vm: CameraViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
    LaunchedEffect(Unit) { vm.saved.collect { onDone() } }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (granted) {
            CameraContent(vm, onDone)
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    "Gym Buddy needs the camera for progress photos. They stay on this phone, in the app's private storage.",
                    style = Gb.type.body, color = Color.White, textAlign = TextAlign.Center,
                )
                PrimaryButton("Allow camera", { ask.launch(Manifest.permission.CAMERA) })
                Text("Not now", style = Gb.type.bodyStrong, color = Color.White, modifier = Modifier.clickable(onClick = onDone).padding(12.dp))
            }
        }
    }
}

@Composable
private fun CameraContent(vm: CameraViewModel, onClose: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val previewView = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE // drawn in the view tree, so overlays sit on top
    } }
    val ratio = remember { ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build() }
    val capture = remember(s.frontLens) {
        ImageCapture.Builder().setResolutionSelector(ratio).setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val flash = remember { Animatable(0f) }
    var shutterJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(s.frontLens) {
        val analyzer = FrameAnalyzer(s.series.isFace, vm::setHint)
        var provider: ProcessCameraProvider? = null
        val job = scope.launch {
            val p = ProcessCameraProvider.awaitInstance(context)
            provider = p
            val preview = Preview.Builder().setResolutionSelector(ratio).build().also { it.surfaceProvider = previewView.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setResolutionSelector(ratio)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                .also { it.setAnalyzer(analysisExecutor, analyzer) }
            val selector = if (s.frontLens) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            p.unbindAll()
            runCatching { p.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis) }
                .onFailure { vm.setHint(FrameHint("This camera isn't available")) }
        }
        onDispose {
            job.cancel()
            provider?.unbindAll()
            analyzer.close()
        }
    }
    DisposableEffect(Unit) { onDispose { analysisExecutor.shutdown() } }

    fun takePicture() {
        vm.captureStarted()
        scope.launch { flash.snapTo(0.8f); flash.animateTo(0f, tween(350)) }
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val bmp = image.toBitmap()
                val rotation = image.imageInfo.rotationDegrees
                image.close()
                vm.process(bmp, rotation, mirror = s.frontLens)
            }
            override fun onError(exception: ImageCaptureException) {
                vm.captureFailed()
                vm.setHint(FrameHint("Couldn't take the photo · try again"))
            }
        })
    }

    /** Shutter, volume keys and earphone button all land here; a second press cancels a countdown. */
    fun shutter() {
        if (s.saving) return
        if (shutterJob?.isActive == true) { shutterJob?.cancel(); vm.setCountdown(null); return }
        shutterJob = scope.launch {
            for (n in s.timerSeconds downTo 1) { vm.setCountdown(n); delay(1000) }
            takePicture()
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier.fillMaxSize().focusRequester(focus).focusable()
            .onPreviewKeyEvent { e ->
                val code = e.key.nativeKeyCode
                val isShutterKey = code in setOf(
                    AndroidKeyEvent.KEYCODE_VOLUME_UP, AndroidKeyEvent.KEYCODE_VOLUME_DOWN, AndroidKeyEvent.KEYCODE_HEADSETHOOK,
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, AndroidKeyEvent.KEYCODE_MEDIA_PLAY, AndroidKeyEvent.KEYCODE_CAMERA,
                )
                if (isShutterKey && e.type == KeyEventType.KeyUp) shutter()
                isShutterKey
            },
    ) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RoundIcon("Close", onClose) { Icon(GbIcons.Close, null, tint = Color.White) }
            Text(s.series.label, style = Gb.type.title, color = Color.White, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Pill(if (s.timerSeconds == 0) "Timer off" else "${s.timerSeconds} s", vm::cycleTimer)
            if (s.ghost != null) Pill(if (s.showGhost) "Ghost on" else "Ghost off", vm::toggleGhost)
            Pill("Flip", vm::flip)
        }

        Box(Modifier.fillMaxWidth().aspectRatio(3f / 4f).clip(RoundedCornerShape(20.dp))) {
            AndroidView({ previewView }, Modifier.fillMaxSize())
            val ghost = s.ghost
            if (ghost != null && s.showGhost) AlignedPhoto(ghost, Modifier.fillMaxSize().alpha(0.32f), align = false)
            Guides(s.series.isFace)
            s.countdown?.let {
                Text("$it", fontSize = 120.sp, color = Color.White, modifier = Modifier.align(Alignment.Center))
            }
            Box(Modifier.fillMaxSize().alpha(flash.value).background(Color.White))
        }

        Box(Modifier.fillMaxWidth().weight(1f).navigationBarsPadding(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val hint = s.hint
                Text(
                    when {
                        s.saving -> "Saving…"
                        hint != null -> hint.text
                        else -> s.series.hint
                    },
                    style = Gb.type.bodyStrong,
                    color = when { s.saving -> Color.White; hint?.ok == true -> Gb.spec.accent; hint != null -> Color(0xFFFFB74D); else -> Color.White },
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Box(
                    Modifier.size(76.dp).clip(CircleShape).border(4.dp, Color.White, CircleShape).padding(8.dp).clip(CircleShape)
                        .background(if (s.countdown != null) Gb.spec.accent else Color.White)
                        .clickable(role = Role.Button, enabled = !s.saving) { shutter() }
                        .semantics { contentDescription = if (s.countdown != null) "Cancel timer" else "Take photo" },
                )
                Text("Volume keys or earphone button work too", style = Gb.type.label, color = Color.White.copy(alpha = 0.6f))
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun Guides(face: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))
        val c = Color.White.copy(alpha = 0.55f)
        val stroke = 2.dp.toPx()
        if (face) {
            // Eye line and eye marks match the auto-align target, so photos need little correction.
            val y = size.height * 0.40f
            drawLine(c, Offset(0f, y), Offset(size.width, y), stroke, pathEffect = dash)
            listOf(0.36f, 0.64f).forEach { drawCircle(c, 6.dp.toPx(), Offset(size.width * it, y)) }
            val ovalW = size.width * 0.52f
            val ovalH = size.height * 0.50f
            drawOval(c, Offset((size.width - ovalW) / 2, size.height * 0.16f), Size(ovalW, ovalH), style = Stroke(stroke, pathEffect = dash))
            val sy = size.height * 0.82f
            drawLine(c, Offset(size.width * 0.08f, sy), Offset(size.width * 0.92f, sy), stroke, pathEffect = dash)
        } else {
            drawLine(c, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke, pathEffect = dash)
            listOf(0.08f, 0.94f).forEach { f ->
                drawLine(c, Offset(0f, size.height * f), Offset(size.width, size.height * f), stroke, pathEffect = dash)
            }
        }
    }
}

@Composable
private fun RoundIcon(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Text(
        text, style = Gb.type.label, color = Color.White,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.15f))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
