package com.moustafazaalouk.idreader

/**
 * Which way up is the card?
 *
 * Not by OCR: Arabic read upside down still produces Arabic characters, so a
 * text-based guess is a coin flip. This matches the card's printed layout
 * instead. Each side has corner features in fixed places on an upright card:
 *
 *   front: top-left the green security emblem, bottom-left the portrait
 *   back:  bottom the PDF417 barcode band, left the pharaoh mask
 *
 * Every candidate rotation is scored on how well those land where they belong,
 * and the winner is the rotation that makes the card upright. The margin is
 * returned too, so a weak answer can be treated as "ask the user".
 *
 * Pure pixel maths on an ARGB array, so it is unit-testable off-device.
 */
object Orientation {

    data class Result(val rotation: Int, val margin: Double, val scores: Map<Int, Double>)

    private data class Feature(val rect: DoubleArray, val kind: String, val weight: Double)

    private val FRONT = listOf(
        Feature(doubleArrayOf(0.02, 0.02, 0.34, 0.42), "green", 2.0),
        Feature(doubleArrayOf(0.03, 0.50, 0.42, 0.98), "dark", 1.2),
        Feature(doubleArrayOf(0.72, 0.02, 0.99, 0.40), "dark", 0.6)
    )

    private val BACK = listOf(
        Feature(doubleArrayOf(0.05, 0.78, 0.95, 0.99), "stripes", 2.4),
        Feature(doubleArrayOf(0.01, 0.05, 0.30, 0.60), "dark", 0.8),
        Feature(doubleArrayOf(0.25, 0.02, 0.95, 0.22), "dark", 0.5)
    )

    /** Rotate a fractional rectangle clockwise by a multiple of 90 degrees. */
    fun rotateRect(rect: DoubleArray, rot: Int): DoubleArray {
        val (x0, y0, x1, y1) = rect.toList()
        return when (rot) {
            90 -> doubleArrayOf(1 - y1, x0, 1 - y0, x1)
            180 -> doubleArrayOf(1 - x1, 1 - y1, 1 - x0, 1 - y0)
            270 -> doubleArrayOf(y0, 1 - x1, y1, 1 - x0)
            else -> rect.copyOf()
        }
    }

    private fun measure(pixels: IntArray, width: Int, height: Int, rect: DoubleArray, kind: String): Double {
        val ax = (rect[0] * width).toInt().coerceIn(0, width - 1)
        val bx = (rect[2] * width).toInt().coerceIn(0, width)
        val ay = (rect[1] * height).toInt().coerceIn(0, height - 1)
        val by = (rect[3] * height).toInt().coerceIn(0, height)
        if (bx <= ax || by <= ay) return 0.0

        var hit = 0
        var total = 0
        var grad = 0.0
        var gradN = 0
        for (y in ay until by) {
            var prev = 0.0
            for (x in ax until bx) {
                val p = pixels[y * width + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                val lum = 0.299 * r + 0.587 * g + 0.114 * b
                val ok = when (kind) {
                    "green" -> g > r * 1.06 && g > b * 1.10 && g > 40
                    else -> lum < 110
                }
                if (ok) hit++
                total++
                if (x > ax) {
                    grad += kotlin.math.abs(lum - prev)
                    gradN++
                }
                prev = lum
            }
        }
        val dark = if (total > 0) hit.toDouble() / total else 0.0
        if (kind == "stripes") {
            val g = if (gradN > 0) grad / gradN else 0.0
            return dark * g / 100.0
        }
        return dark
    }

    fun score(pixels: IntArray, width: Int, height: Int, side: String): Result {
        val template = if (side == "back") BACK else FRONT
        val scores = LinkedHashMap<Int, Double>()
        for (rot in intArrayOf(0, 90, 180, 270)) {
            var total = 0.0
            for (f in template) {
                total += f.weight * measure(pixels, width, height, rotateRect(f.rect, rot), f.kind)
            }
            scores[rot] = total
        }
        val order = scores.entries.sortedByDescending { it.value }
        // A match at r means the card is already turned r clockwise, so the
        // rotation that makes it upright is the other way round.
        return Result(
            rotation = (360 - order[0].key) % 360,
            margin = order[0].value - order[1].value,
            scores = scores
        )
    }
}
