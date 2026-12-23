package com.moustafazaalouk.idreader

import java.util.Calendar
import java.util.GregorianCalendar

/**
 * Parser for the 14-digit Egyptian national ID number.
 *
 * Layout: C YYMMDD GG SSSS K
 *   C      century of birth (2 = 1900-1999, 3 = 2000-2099)
 *   YYMMDD date of birth
 *   GG     governorate code
 *   SSSS   serial, the last of these four digits is odd for male, even for female
 *   K      check digit
 *
 * The check digit has no officially published algorithm. The community scheme
 * (weights 2,7,6,5,4,3,2,7,6,5,4,3,2; check = 11 - sum mod 11, 10 and 11 mapped
 * to 0) is reported as a warning only: it disagrees with numbers in circulation,
 * so it must never reject an otherwise well-formed number.
 */
object IdNumber {

    data class Governorate(val code: String, val nameAr: String, val nameEn: String)

    val GOVERNORATES: Map<String, Governorate> = mapOf(
        "01" to Governorate("01", "القاهرة", "Cairo"),
        "02" to Governorate("02", "الإسكندرية", "Alexandria"),
        "03" to Governorate("03", "بورسعيد", "Port Said"),
        "04" to Governorate("04", "السويس", "Suez"),
        "11" to Governorate("11", "دمياط", "Damietta"),
        "12" to Governorate("12", "الدقهلية", "Dakahlia"),
        "13" to Governorate("13", "الشرقية", "Sharqia"),
        "14" to Governorate("14", "القليوبية", "Qalyubia"),
        "15" to Governorate("15", "كفر الشيخ", "Kafr El Sheikh"),
        "16" to Governorate("16", "الغربية", "Gharbia"),
        "17" to Governorate("17", "المنوفية", "Monufia"),
        "18" to Governorate("18", "البحيرة", "Beheira"),
        "19" to Governorate("19", "الإسماعيلية", "Ismailia"),
        "21" to Governorate("21", "الجيزة", "Giza"),
        "22" to Governorate("22", "بني سويف", "Beni Suef"),
        "23" to Governorate("23", "الفيوم", "Faiyum"),
        "24" to Governorate("24", "المنيا", "Minya"),
        "25" to Governorate("25", "أسيوط", "Asyut"),
        "26" to Governorate("26", "سوهاج", "Sohag"),
        "27" to Governorate("27", "قنا", "Qena"),
        "28" to Governorate("28", "أسوان", "Aswan"),
        "29" to Governorate("29", "الأقصر", "Luxor"),
        "31" to Governorate("31", "البحر الأحمر", "Red Sea"),
        "32" to Governorate("32", "الوادي الجديد", "New Valley"),
        "33" to Governorate("33", "مطروح", "Matrouh"),
        "34" to Governorate("34", "شمال سيناء", "North Sinai"),
        "35" to Governorate("35", "جنوب سيناء", "South Sinai"),
        "88" to Governorate("88", "مولود بالخارج", "Born abroad")
    )

    private val WEIGHTS = intArrayOf(2, 7, 6, 5, 4, 3, 2, 7, 6, 5, 4, 3, 2)

    enum class ErrorCode { LENGTH, CENTURY, DATE, FUTURE, GOVERNORATE }

    data class Error(val code: ErrorCode, val arg: String = "")

    data class Warning(val code: String, val expected: Int, val actual: Int)

    data class Result(
        val digits: String,
        val ok: Boolean,
        val birthDate: String?,
        val age: Int?,
        val gender: String?,
        val governorate: Governorate?,
        val serial: String?,
        val checkDigit: Int?,
        val expectedCheckDigit: Int?,
        val checksumMatches: Boolean,
        val errors: List<Error>,
        val warnings: List<Warning>
    ) {
        companion object {
            fun empty() = Result(
                digits = "", ok = false, birthDate = null, age = null, gender = null,
                governorate = null, serial = null, checkDigit = null,
                expectedCheckDigit = null, checksumMatches = false,
                errors = emptyList(), warnings = emptyList()
            )
        }
    }

    private val ARABIC_INDIC = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')
    private val EASTERN_ARABIC = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

    /** Keep digits only, converting Arabic-Indic and Eastern Arabic digits to ASCII. */
    fun normalize(input: String): String {
        val out = StringBuilder()
        for (ch in input) {
            when {
                ch in '0'..'9' -> out.append(ch)
                ch in ARABIC_INDIC -> out.append(ARABIC_INDIC.indexOf(ch))
                ch in EASTERN_ARABIC -> out.append(EASTERN_ARABIC.indexOf(ch))
            }
        }
        return out.toString()
    }

    fun computeCheckDigit(first13: String): Int? {
        val d = normalize(first13)
        if (d.length != 13) return null
        var sum = 0
        for (i in 0 until 13) sum += (d[i] - '0') * WEIGHTS[i]
        var v = 11 - (sum % 11)
        if (v == 10 || v == 11) v = 0
        return v
    }

    private fun realDate(year: Int, month: Int, day: Int): Boolean {
        if (month < 1 || month > 12 || day < 1 || day > 31) return false
        return try {
            val cal = GregorianCalendar()
            cal.isLenient = false
            cal.clear()
            cal.set(year, month - 1, day, 12, 0, 0)
            cal.time
            cal.get(Calendar.DAY_OF_MONTH) == day && cal.get(Calendar.MONTH) == month - 1
        } catch (e: IllegalArgumentException) {
            false
        }
    }

    fun parse(input: String, today: Calendar = Calendar.getInstance()): Result {
        val digits = normalize(input)
        val errors = mutableListOf<Error>()
        val warnings = mutableListOf<Warning>()

        if (digits.length != 14) {
            errors.add(Error(ErrorCode.LENGTH, digits.length.toString()))
            return Result(
                digits, false, null, null, null, null, null, null, null, false,
                errors, warnings
            )
        }

        val centuryDigit = digits[0]
        val centuryBase = when (centuryDigit) {
            '2' -> 1900
            '3' -> 2000
            else -> null
        }
        if (centuryBase == null) errors.add(Error(ErrorCode.CENTURY))

        val yy = digits.substring(1, 3).toInt()
        val mm = digits.substring(3, 5).toInt()
        val dd = digits.substring(5, 7).toInt()
        val year = centuryBase?.plus(yy)

        var birth: String? = null
        var age: Int? = null

        if (year != null) {
            if (!realDate(year, mm, dd)) {
                errors.add(Error(ErrorCode.DATE, "%02d/%02d/%d".format(dd, mm, year)))
            } else {
                val birthCal = GregorianCalendar(year, mm - 1, dd, 12, 0, 0)
                if (birthCal.after(today)) {
                    errors.add(Error(ErrorCode.FUTURE))
                } else {
                    birth = "%04d-%02d-%02d".format(year, mm, dd)
                    var years = today.get(Calendar.YEAR) - year
                    val todayMonth = today.get(Calendar.MONTH) + 1
                    val todayDay = today.get(Calendar.DAY_OF_MONTH)
                    if (todayMonth < mm || (todayMonth == mm && todayDay < dd)) years -= 1
                    age = years
                }
            }
        }

        val govCode = digits.substring(7, 9)
        val governorate = GOVERNORATES[govCode]
        if (governorate == null) errors.add(Error(ErrorCode.GOVERNORATE, govCode))

        val serial = digits.substring(9, 13)
        val gender = if ((serial[3] - '0') % 2 == 1) "male" else "female"
        val expected = computeCheckDigit(digits.substring(0, 13))
        val actual = digits[13] - '0'
        val matches = expected == actual
        if (!matches && expected != null) warnings.add(Warning("checksum", expected, actual))

        return Result(
            digits = digits,
            ok = errors.isEmpty(),
            birthDate = birth,
            age = age,
            gender = gender,
            governorate = governorate,
            serial = serial,
            checkDigit = actual,
            expectedCheckDigit = expected,
            checksumMatches = matches,
            errors = errors,
            warnings = warnings
        )
    }

    /** Find 14-digit runs in OCR text, structurally valid ones first. */
    fun findCandidates(text: String): List<String> {
        val digits = normalize(text)
        val found = LinkedHashSet<String>()
        var i = 0
        while (i + 14 <= digits.length) {
            val slice = digits.substring(i, i + 14)
            if (parse(slice).ok) found.add(slice)
            i++
        }
        return found.toList()
    }
}
