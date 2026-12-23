package com.moustafazaalouk.idreader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.GregorianCalendar

/**
 * Every number here is synthetic: built from the public format rules, not copied
 * from anyone's card.
 */
class IdNumberTest {

    private val today = GregorianCalendar(2026, 11, 23, 12, 0, 0)

    @Test
    fun parsesASyntheticNumberCompletely() {
        val r = IdNumber.parse("29503082904221", today)
        assertTrue(r.ok)
        assertEquals("1995-03-08", r.birthDate)
        assertEquals(31, r.age)
        assertEquals("female", r.gender)
        assertEquals("29", r.governorate?.code)
        assertEquals("الأقصر", r.governorate?.nameAr)
        assertEquals("0422", r.serial)
        assertEquals(1, r.checkDigit)
        assertTrue(r.checksumMatches)
    }

    @Test
    fun acceptsArabicIndicDigitsAndSeparators() {
        assertEquals("1995-03-08", IdNumber.parse("٢٩٥٠٣٠٨٢٩٠٤٢٢١", today).birthDate)
        assertEquals("1995-03-08", IdNumber.parse("2950 3082-9042 21", today).birthDate)
    }

    @Test
    fun centuryThreeMeans2000sAndOddSerialMeansMale() {
        val r = IdNumber.parse("30101010123458", today)
        assertTrue(r.ok)
        assertEquals("2001-01-01", r.birthDate)
        assertEquals("male", r.gender)
    }

    @Test
    fun rejectsWrongLength() {
        val r = IdNumber.parse("123", today)
        assertFalse(r.ok)
        assertEquals(IdNumber.ErrorCode.LENGTH, r.errors.first().code)
        assertNull(r.birthDate)
    }

    @Test
    fun rejectsUnassignedCentury() {
        assertFalse(IdNumber.parse("49503082904221", today).ok)
    }

    @Test
    fun rejectsThirtiethFebruary() {
        assertFalse(IdNumber.parse("29502302904221", today).ok)
    }

    @Test
    fun rejectsUnknownGovernorate() {
        val r = IdNumber.parse("29503089904221", today)
        assertFalse(r.ok)
        assertEquals(IdNumber.ErrorCode.GOVERNORATE, r.errors.first().code)
    }

    @Test
    fun rejectsFutureBirthDate() {
        assertFalse(IdNumber.parse("39912312904221", today).ok)
    }

    @Test
    fun checksumMismatchIsAWarningNotAnError() {
        val r = IdNumber.parse("29503082904222", today)
        assertTrue(r.ok)
        assertTrue(r.errors.isEmpty())
        assertEquals(1, r.warnings.size)
        assertEquals(1, r.expectedCheckDigit)
    }

    @Test
    fun communitySchemeMatchesItsOwnExample() {
        assertEquals(1, IdNumber.computeCheckDigit("2950308290422"))
        // Documented counter-example from another project's README: the scheme
        // computes 9 for these first 13 digits, the number ends in 8.
        assertEquals(9, IdNumber.computeCheckDigit("3010101012345"))
    }

    @Test
    fun governorateTableHasTwentyEightAssignedCodes() {
        assertEquals(28, IdNumber.GOVERNORATES.size)
        assertNotNull(IdNumber.GOVERNORATES["88"])
        assertNull(IdNumber.GOVERNORATES["20"])
    }

    @Test
    fun findsOnlyStructurallyValidCandidates() {
        val found = IdNumber.findCandidates("جمهورية مصر العربية ٢٩٥٠٣٠٨٢٩٠٤٢٢١ بطاقة")
        assertTrue(found.contains("29503082904221"))
        assertTrue(IdNumber.findCandidates("١٢٣٤٥٦٧٨٩٠١٢٣٤").isEmpty())
    }
}
