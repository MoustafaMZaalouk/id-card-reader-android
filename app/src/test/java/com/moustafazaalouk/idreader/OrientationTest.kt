package com.moustafazaalouk.idreader

import org.junit.Assert.assertEquals
import org.junit.Test

/** Synthetic cards only: flat cream with blocks painted where an upright card prints them. */
class OrientationTest {

    private val size = 200

    private fun card(features: List<Triple<DoubleArray, String, Int>>): IntArray {
        val px = IntArray(size * size) { 0xFFEEE9D8.toInt() }
        for ((rect, kind, colour) in features) {
            for (y in (rect[1] * size).toInt() until (rect[3] * size).toInt()) {
                for (x in (rect[0] * size).toInt() until (rect[2] * size).toInt()) {
                    px[y * size + x] = if (kind == "stripes") {
                        if (x % 2 == 0) 0xFF141414.toInt() else 0xFFF0F0F0.toInt()
                    } else {
                        colour
                    }
                }
            }
        }
        return px
    }

    private fun rotate90(px: IntArray): IntArray {
        val out = IntArray(px.size)
        for (y in 0 until size) for (x in 0 until size) {
            out[x * size + (size - 1 - y)] = px[y * size + x]
        }
        return out
    }

    private fun rotate180(px: IntArray): IntArray {
        val out = IntArray(px.size)
        for (i in px.indices) out[px.size - 1 - i] = px[i]
        return out
    }

    private val front = listOf(
        Triple(doubleArrayOf(0.02, 0.02, 0.34, 0.42), "green", 0xFF186E3E.toInt()),
        Triple(doubleArrayOf(0.03, 0.50, 0.42, 0.98), "dark", 0xFF464646.toInt()),
        Triple(doubleArrayOf(0.72, 0.02, 0.99, 0.40), "dark", 0xFF464646.toInt())
    )

    private val back = listOf(
        Triple(doubleArrayOf(0.05, 0.78, 0.95, 0.99), "stripes", 0xFF141414.toInt()),
        Triple(doubleArrayOf(0.01, 0.05, 0.30, 0.60), "dark", 0xFF464646.toInt())
    )

    @Test
    fun uprightFrontScoresAsUpright() {
        val r = Orientation.score(card(front), size, size, "front")
        assertEquals(0, r.rotation)
    }

    @Test
    fun frontTurned90IsDetected() {
        val r = Orientation.score(rotate90(card(front)), size, size, "front")
        assertEquals(270, r.rotation)
    }

    @Test
    fun frontTurned180IsDetected() {
        val r = Orientation.score(rotate180(card(front)), size, size, "front")
        assertEquals(180, r.rotation)
    }

    @Test
    fun backTurned90IsDetectedFromTheBarcodeBand() {
        val r = Orientation.score(rotate90(card(back)), size, size, "back")
        assertEquals(270, r.rotation)
    }

    @Test
    fun rotateRectMovesTopLeftToTopRightAtNinety() {
        val r = Orientation.rotateRect(doubleArrayOf(0.0, 0.0, 0.2, 0.2), 90)
        assertEquals(0.8, r[0], 1e-9)
        assertEquals(0.0, r[1], 1e-9)
    }
}
