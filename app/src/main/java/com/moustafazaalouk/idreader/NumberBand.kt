package com.moustafazaalouk.idreader

import android.graphics.Bitmap
import android.graphics.Matrix

/**
 * The dedicated 14-digit number pass.
 *
 * The number is printed small, with microdots between the digits, and on this
 * card generation it can run along a short edge. A general OCR pass therefore
 * loses it. This crops the bands that can carry it - top strip, and both short
 * edges rotated to horizontal - and reads each one digits-only at full
 * rectification resolution.
 *
 * A candidate is only returned when it parses as a real Egyptian number, so a
 * wrong read is dropped rather than shown.
 */
object NumberBand {

    fun scan(engine: OcrEngine, card: Bitmap): String? {
        if (card.width < 200 || card.height < 100) return null
        val w = card.width
        val h = card.height
        val crops = mutableListOf<Bitmap>()
        runCatching {
            crops += Bitmap.createBitmap(card, (w * 0.18f).toInt(), 0, w - (w * 0.18f).toInt(), (h * 0.30f).toInt())
            crops += rotate(Bitmap.createBitmap(card, (w * 0.70f).toInt(), 0, w - (w * 0.70f).toInt(), h), -90f)
            crops += rotate(Bitmap.createBitmap(card, 0, 0, (w * 0.30f).toInt(), h), 90f)
        }
        for (crop in crops) {
            val text = runCatching { engine.recognizeDigits(crop) }.getOrDefault("")
            for (candidate in IdNumber.findCandidates(text)) {
                if (IdNumber.parse(candidate).ok) return candidate
            }
        }
        return null
    }

    private fun rotate(src: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
    }
}
