package com.moustafazaalouk.idreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldExtractorTest {

    @Test
    fun readsValuesPrintedBeforeTheLabel() {
        val lines = listOf(
            "فاطمة أحمد علي الاسم:",
            "١٢ شارع النموذج، الأقصر العنوان:",
            "الأقصر محل الميلاد:",
            "طالبة المهنة:",
            "عزباء الحالة الاجتماعية:",
            "مسلمة الديانة:"
        )
        val fields = FieldExtractor.extract(lines, FieldExtractor.FRONT_KEYS)
        assertEquals("فاطمة أحمد علي", fields["name"]?.value)
        assertEquals("الأقصر", fields["birthPlace"]?.value)
        assertEquals("طالبة", fields["job"]?.value)
        assertEquals("عزباء", fields["marital"]?.value)
        assertTrue(fields["address"]?.value?.contains("شارع النموذج") == true)
    }

    @Test
    fun readsValuesPrintedAfterTheLabel() {
        val fields = FieldExtractor.extract(
            listOf("الاسم : فاطمة أحمد علي", "المهنة: طالبة"),
            FieldExtractor.FRONT_KEYS
        )
        assertEquals("فاطمة أحمد علي", fields["name"]?.value)
        assertEquals("طالبة", fields["job"]?.value)
    }

    @Test
    fun takesTheValueFromTheNextLineWhenTheLabelStandsAlone() {
        val fields = FieldExtractor.extract(
            listOf("العنوان:", "١٢ شارع النموذج، الأقصر"),
            FieldExtractor.FRONT_KEYS
        )
        assertEquals("١٢ شارع النموذج، الأقصر", fields["address"]?.value)
    }

    @Test
    fun doesNotInventAFieldFromASimilarLookingLine() {
        val fields = FieldExtractor.extract(listOf("طة طالبة"), FieldExtractor.FRONT_KEYS)
        assertTrue(fields.isEmpty())
    }

    @Test
    fun backSideFieldsAreSeparate() {
        val fields = FieldExtractor.extract(
            listOf("موظفة جهة العمل:", "متزوجة الحالة الاجتماعية:", "أحمد محمد اسم الزوج:"),
            FieldExtractor.BACK_KEYS
        )
        assertEquals("موظفة", fields["employer"]?.value)
        assertEquals("متزوجة", fields["marital"]?.value)
        assertEquals("أحمد محمد", fields["spouse"]?.value)
        assertFalse(fields.containsKey("address"))
    }

    @Test
    fun latinTextInsideAnArabicNameIsFlaggedForReview() {
        val fields = FieldExtractor.extract(
            listOf("Fatma Ahmed الاسم:"),
            FieldExtractor.FRONT_KEYS
        )
        assertEquals(FieldExtractor.Status.CHECK, fields["name"]?.status)
    }

    @Test
    fun cleanArabicValueIsMarkedRead() {
        val fields = FieldExtractor.extract(listOf("فاطمة أحمد علي الاسم:"), FieldExtractor.FRONT_KEYS)
        assertEquals(FieldExtractor.Status.READ, fields["name"]?.status)
    }

    @Test
    fun shortValueIsNotAccepted() {
        val fields = FieldExtractor.extract(listOf("الاسم:"), FieldExtractor.FRONT_KEYS)
        assertTrue(fields.isEmpty())
    }
}
