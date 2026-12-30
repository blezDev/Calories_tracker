package com.blez.caloriestracker.feature.body.impl

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import com.blez.caloriestracker.core.model.BodyPhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max

/** Where the eyes land in every aligned face frame (fractions of the frame). */
private const val EYE_Y = 0.40f
private const val EYE_LEFT_X = 0.36f
private const val EYE_RIGHT_X = 0.64f

/**
 * Matrix that draws [photo] into a w×h frame. Faces with known eyes are scaled, rotated and moved so
 * the eyes sit on the same spot every time; anything else is centre-cropped to fill.
 */
fun alignMatrix(photo: BodyPhoto, bmpW: Int, bmpH: Int, w: Float, h: Float): Matrix {
    // Eye coordinates were recorded on the full-size saved image; the bitmap may be downsampled.
    val s = bmpW.toFloat() / photo.width
    val eyes = photo.eyes
    val m = Matrix()
    if (eyes != null) {
        // Image-left eye and image-right eye, whichever the detector called "left".
        val (ax, ay, bx, by) = if (eyes.leftX <= eyes.rightX) listOf(eyes.leftX, eyes.leftY, eyes.rightX, eyes.rightY)
        else listOf(eyes.rightX, eyes.rightY, eyes.leftX, eyes.leftY)
        val srcAx = ax * s; val srcAy = ay * s; val srcBx = bx * s; val srcBy = by * s
        val dstAx = EYE_LEFT_X * w; val dstBx = EYE_RIGHT_X * w; val dstY = EYE_Y * h
        val scale = (dstBx - dstAx) / hypot(srcBx - srcAx, srcBy - srcAy).coerceAtLeast(1f)
        val angle = -Math.toDegrees(atan2((srcBy - srcAy).toDouble(), (srcBx - srcAx).toDouble())).toFloat()
        m.postTranslate(-srcAx, -srcAy)
        m.postRotate(angle)
        m.postScale(scale, scale)
        m.postTranslate(dstAx, dstY)
    } else {
        val scale = max(w / bmpW, h / bmpH)
        m.postScale(scale, scale)
        m.postTranslate((w - bmpW * scale) / 2f, (h - bmpH * scale) / 2f)
    }
    return m
}

/** Decodes a private photo no bigger than needed for [maxSide]. */
fun loadPhotoBitmap(path: String, maxSide: Int = 1600): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return null
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
}

private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

fun DrawScope.drawAligned(photo: BodyPhoto, bmp: Bitmap, align: Boolean = true) {
    val p = if (align) photo else photo.copy(eyes = null)
    drawContext.canvas.nativeCanvas.drawBitmap(bmp, alignMatrix(p, bmp.width, bmp.height, size.width, size.height), paint)
}

/** A photo drawn aligned (faces) or centre-cropped (bodies). */
@Composable
fun AlignedPhoto(photo: BodyPhoto, modifier: Modifier = Modifier, align: Boolean = true) {
    val bmp by produceState<Bitmap?>(null, photo.path) { value = withContext(Dispatchers.IO) { loadPhotoBitmap(photo.path, 1400) } }
    Box(modifier) {
        bmp?.let { b -> Canvas(Modifier.matchParentSize()) { drawAligned(photo, b, align) } }
    }
}
