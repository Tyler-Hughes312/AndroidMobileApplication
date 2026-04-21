package com.yourapp.profile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.max

fun calculateAvatarBaseScale(
    sourceWidth: Int,
    sourceHeight: Int,
    viewportSize: Float
): Float {
    if (sourceWidth <= 0 || sourceHeight <= 0 || viewportSize <= 0f) return 1f
    return max(viewportSize / sourceWidth.toFloat(), viewportSize / sourceHeight.toFloat())
}

fun clampAvatarOffset(
    rawOffsetX: Float,
    rawOffsetY: Float,
    sourceWidth: Int,
    sourceHeight: Int,
    viewportSize: Float,
    zoom: Float
): Pair<Float, Float> {
    val baseScale = calculateAvatarBaseScale(sourceWidth, sourceHeight, viewportSize)
    val scaledWidth = sourceWidth * baseScale * zoom
    val scaledHeight = sourceHeight * baseScale * zoom
    val maxX = max(0f, (scaledWidth - viewportSize) / 2f)
    val maxY = max(0f, (scaledHeight - viewportSize) / 2f)
    return Pair(rawOffsetX.coerceIn(-maxX, maxX), rawOffsetY.coerceIn(-maxY, maxY))
}

fun renderAvatarCropBitmap(
    source: Bitmap,
    viewportSizePx: Float,
    offsetX: Float,
    offsetY: Float,
    zoom: Float,
    outputSizePx: Int = 512
): Bitmap {
    val output = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val clipPath = Path().apply {
        addCircle(
            outputSizePx / 2f,
            outputSizePx / 2f,
            outputSizePx / 2f,
            Path.Direction.CW
        )
    }
    canvas.clipPath(clipPath)

    val baseScale = calculateAvatarBaseScale(source.width, source.height, viewportSizePx)
    val outputScale = baseScale * zoom * (outputSizePx / viewportSizePx)
    val offsetScale = outputSizePx / viewportSizePx
    val drawX = outputSizePx / 2f - (source.width * outputScale / 2f) + (offsetX * offsetScale)
    val drawY = outputSizePx / 2f - (source.height * outputScale / 2f) + (offsetY * offsetScale)
    val matrix = Matrix().apply {
        postScale(outputScale, outputScale)
        postTranslate(drawX, drawY)
    }
    canvas.drawBitmap(source, matrix, paint)
    return output
}
