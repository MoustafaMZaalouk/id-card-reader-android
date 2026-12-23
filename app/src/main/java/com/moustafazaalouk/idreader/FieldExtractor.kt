package com.moustafazaalouk.idreader

/**
 * Turns recognised text lines into labelled field candidates.
 *
 * A card line can come out of OCR either as "الاسم : فاطمة أحمد علي" (label first)
 * or as "فاطمة أحمد علي الاسم:" (value first, which a right-to-left layout usually
 * produces). Both sides of the matched label are considered and the longer
 * plausible one wins. A value shorter than three characters is not accepted, and
 * a field whose text looks wrong (Latin letters inside an Arabic name, digits
 * inside a name) is flagged CHECK rather than presented as read.
 */
object FieldExtractor {

    enum class Status { READ, CHECK }

    data class Field(val key: String, val value: String, val status: Status)

    val FRONT_KEYS = listOf("number", "name", "address", "birthPlace", "gender", "religion", "marital", "job")
    val BACK_KEYS = listOf("number", "job", "employer", "marital", "religion", "spouse", "issue", "issueDate", "expiry")

    private data class LabelDef(val key: String, val labels: List<String>)

    private val LABELS = listOf(
        LabelDef("number", listOf("الرقم القومي", "national id")),
        LabelDef("name", listOf("الاسم", "name")),
        LabelDef("address", listOf("العنوان", "address")),
        LabelDef("birthPlace", listOf("محل الميلاد", "place of birth")),
        LabelDef("job", listOf("المهنة", "الوظيفة", "occupation", "profession")),
        LabelDef("employer", listOf("جهة العمل", "اسم جهة العمل", "employer")),
        LabelDef("marital", listOf("الحالة الاجتماعية", "marital status", "marital")),
        LabelDef("religion", listOf("الديانة", "religion")),
        LabelDef("spouse", listOf("اسم الزوجة", "اسم الزوج", "الزوجة", "الزوج", "spouse")),
        LabelDef("issue", listOf("جهة الإصدار", "مكتب الإصدار", "issuing office")),
        LabelDef("issueDate", listOf("تاريخ الإصدار", "issue date")),
        LabelDef("expiry", listOf("تاريخ الانتهاء", "الانتهاء", "expiry"))
    )

    private const val SEP = "[\\s:.\\-\\u0640\\u200e\\u200f]*"

    private fun escape(c: Char): String =
        if (c in ".\\+*?^$()[]{}|") "\\" + c else c.toString()

    private fun classFor(c: Char): String = when (c) {
        'ا' -> "[اأإآ]"
        'ي' -> "[يى]"
        'ه' -> "[هة]"
        'و' -> "[وؤ]"
        else -> escape(c)
    }

    /** Regex that tolerates separators between letters and the usual letter variants. */
    private fun patternFor(label: String): Regex {
        val sb = StringBuilder()
        for (c in label) {
            if (c == ' ') continue
            sb.append(classFor(c)).append(SEP)
        }
        return Regex(sb.toString(), RegexOption.IGNORE_CASE)
    }

    private val PATTERNS: List<Pair<LabelDef, List<Regex>>> =
        LABELS.map { def -> def to def.labels.map { patternFor(it) } }

    private fun findLabel(line: String): Pair<LabelDef, IntRange>? {
        for ((def, regexes) in PATTERNS) {
            for (re in regexes) {
                val m = re.find(line) ?: continue
                if (m.value.replace(" ", "").length >= 3) {
                    return def to m.range
                }
            }
        }
        return null
    }

    private fun clean(value: String): String = value
        .replace(Regex("[\\u200e\\u200f\\u202a-\\u202e]"), "")
        .trim { it <= ' ' || it == ':' || it == '.' || it == '-' || it == '–' || it == '—' }
        .replace(Regex("\\s{2,}"), " ")
        .trim()

    private val LATIN = Regex("[A-Za-z]")
    private val ANY_DIGIT = Regex("[0-9٠-٩]")

    /** Content-based review flag. This is a heuristic, not a model probability. */
    private fun statusFor(key: String, value: String, duplicate: Boolean): Status {
        if (duplicate) return Status.CHECK
        if (value.length < 3) return Status.CHECK
        val arabicOnly = key == "name" || key == "address" || key == "birthPlace" ||
            key == "job" || key == "employer" || key == "spouse"
        if (arabicOnly && LATIN.containsMatchIn(value)) return Status.CHECK
        if ((key == "name" || key == "spouse") && ANY_DIGIT.containsMatchIn(value)) return Status.CHECK
        if (key == "number" && !IdNumber.parse(value).ok) return Status.CHECK
        return Status.READ
    }

    fun extract(lines: List<String>, keys: List<String>): Map<String, Field> {
        val out = LinkedHashMap<String, Field>()
        val seenValues = HashMap<String, MutableSet<String>>()

        for (i in lines.indices) {
            val raw = lines[i]
            if (raw.isBlank()) continue
            val hit = findLabel(raw) ?: continue
            val (def, range) = hit
            if (def.key !in keys || out.containsKey(def.key)) continue

            val before = clean(raw.substring(0, range.first))
            val after = clean(raw.substring(range.last + 1))
            var value = if (before.length >= after.length) before else after
            if (value.length < 3) value = if (before.length >= after.length) after else before

            if (value.length < 3 && i + 1 < lines.size) {
                val next = lines[i + 1]
                if (next.isNotBlank() && findLabel(next) == null) value = clean(next)
            }
            if (value.length < 3) continue

            val seen = seenValues.getOrPut(def.key) { mutableSetOf() }
            val duplicate = seen.isNotEmpty() && !seen.contains(value)
            seen.add(value)

            out[def.key] = Field(def.key, value, statusFor(def.key, value, duplicate))
        }
        return out
    }
}
