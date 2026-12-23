package com.moustafazaalouk.idreader

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect

/**
 * Light preparation before OCR: fit to a sane width, drop colour, stretch contrast.
 * Deliberately gentle - Tesseract does its own binarisation, and over-processing a
 * laminated card (glare, embossing) makes it worse, not better.
 */
object Preprocess {

    private const val TARGET_WIDTH = 3200

    fun forOcr(source: Bitmap): Bitmap {
        val scale = if (source.width > TARGET_WIDTH) TARGET_WIDTH.toFloat() / source.width else 1f
        val width = (source.width * scale).toInt().coerceAtLeast(1)
        val height = (source.height * scale).toInt().coerceAtLeast(1)

        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        // Luminance, then contrast around mid-grey.
        val contrast = 1.35f
        val translate = 128f * (1f - contrast)
        val matrix = ColorMatrix(
            floatArrayOf(
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0.299f, 0.587f, 0.114f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, translate,
                0f, contrast, 0f, 0f, translate,
                0f, 0f, contrast, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(contrastMatrix)
        paint.colorFilter = ColorMatrixColorFilter(matrix)

        canvas.drawBitmap(source, Rect(0, 0, source.width, source.height), Rect(0, 0, width, height), paint)
        return out
    }

    /** Downscale an imported photo so a 12 MP capture does not exhaust memory. */
    fun loadScaled(bitmap: Bitmap, maxWidth: Int = 2200): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val scale = maxWidth.toFloat() / bitmap.width
        return Bitmap.createScaledBitmap(bitmap, maxWidth, (bitmap.height * scale).toInt(), true)
    }

    /**
     * Rotate the card upright using its printed layout (see [Orientation]).
     * A low-confidence answer leaves the image untouched rather than guessing.
     */
    fun upright(source: Bitmap, side: String): Bitmap {
        val w = 200
        val h = (source.height.toFloat() * w / source.width).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val pixels = IntArray(w * h)
        small.getPixels(pixels, 0, w, 0, 0, w, h)
        val result = Orientation.score(pixels, w, h, side)
        if (result.rotation == 0 || result.margin < 0.02) return source
        val matrix = Matrix()
        matrix.postRotate(result.rotation.toFloat())
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }
}
