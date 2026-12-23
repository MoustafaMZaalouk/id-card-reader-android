package com.moustafazaalouk.idreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Synthetic geometry and made-up text only. No real card data here. */
class SlotExtractorTest {

    private val w = 1000
    private val h = 632

    private fun word(text: String, x: Int, y: Int, ww: Int = 80, hh: Int = 30) =
        OcrEngine.Word(text, x, y, ww, hh, 80)

    @Test
    fun nameComesFromTheNameBandNotALabel() {
        val words = listOf(word("محمد", 700, 170, 90, 34), word("سالم", 600, 172), word("شارع", 700, 300, 70))
        val hits = SlotExtractor.extract(words, "front", w, h)
        assertTrue(hits["name"]!!.value.contains("سالم"))
        assertTrue(!hits["name"]!!.value.contains("شارع"))
    }

    @Test
    fun addressJoinsTheLinesBelowTheName() {
        val words = listOf(word("شارع", 720, 300, 70), word("النيل", 620, 302, 70))
        val hits = SlotExtractor.extract(words, "front", w, h)
        assertTrue(hits["address"]!!.value.contains("شارع"))
        assertTrue(hits["address"]!!.value.contains("النيل"))
    }

    @Test
    fun arabicIndicDigitsBecomeTheNumber() {
        val hits = SlotExtractor.extract(listOf(word("٢٩٩٠٢١٤٠١٠٠١١٥", 600, 60, 340, 40)), "front", w, h)
        assertEquals("29902140100115", hits["number"]!!.value)
        assertEquals("pattern", hits["number"]!!.source)
    }

    @Test
    fun fixedVocabularyFieldsReadByTheWord() {
        val words = listOf(word("مسلم", 800, 400, 70), word("أعزب", 600, 402, 70), word("ذكر", 860, 300, 60))
        val hits = SlotExtractor.extract(words, "back", w, h)
        assertEquals("مسلم", hits["religion"]!!.value)
        assertEquals("أعزب", hits["marital"]!!.value)
        assertEquals("ذكر", hits["gender"]!!.value)
    }

    @Test
    fun validityDateIsFoundInTheExpiryBand() {
        val hits = SlotExtractor.extract(listOf(word("٢٠٣٢/١١/٠٣", 700, 440, 200, 34)), "back", w, h)
        assertEquals("2032/11/03", hits["expiry"]!!.value)
    }

    @Test
    fun barcodeBandIsIgnored() {
        val hits = SlotExtractor.extract(listOf(word("K00547019", 900, 590, 120)), "back", w, h)
        assertNull(hits["number"])
    }
}
