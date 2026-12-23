package com.moustafazaalouk.idreader

/**
 * Reads the card by where things sit, not by labels.
 *
 * Real Egyptian ID cards carry no printed field labels, so a label matcher finds
 * nothing on a real card. This does what a person does: it knows the layout, so
 * it takes the words that fall inside a field's region, and it recognises the
 * few fields whose value is one of a fixed set of words (religion, marital
 * status, gender) by the word itself. Numbers and dates are found by shape.
 *
 * Slot rectangles are fractions of the rectified card, so they hold at any
 * output size. They are approximate on purpose: anything the geometry gets
 * wrong still goes through the review flag and shows up yellow in the UI.
 */
object SlotExtractor {

    data class Slot(val key: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

    data class Hit(val key: String, val value: String, val source: String)

    /** Front: number band across the top, name under it, address below. Photo sits left. */
    val FRONT_SLOTS = listOf(
        Slot("number", 0.30f, 0.03f, 1.0f, 0.22f),
        Slot("name", 0.28f, 0.20f, 1.0f, 0.40f),
        Slot("address", 0.28f, 0.38f, 1.0f, 0.66f)
    )

    /** Back: identity band, occupation, employer, then the validity phrase. Bottom quarter is the barcode. */
    val BACK_SLOTS = listOf(
        Slot("number", 0.15f, 0.02f, 1.0f, 0.20f),
        Slot("job", 0.15f, 0.18f, 1.0f, 0.42f),
        Slot("employer", 0.15f, 0.40f, 1.0f, 0.58f),
        Slot("expiry", 0.05f, 0.56f, 1.0f, 0.82f)
    )

    private val WORD_FIELDS = linkedMapOf(
        "religion" to listOf("مسلم", "مسلمة", "مسيحي", "مسيحية"),
        "marital" to listOf("أعزب", "اعزب", "عزباء", "متزوج", "متزوجة", "مطلق", "مطلقة", "أرمل", "ارمل", "أرملة"),
        "gender" to listOf("ذكر", "أنثى", "انثى")
    )

    private const val AR_DIGITS = "٠١٢٣٤٥٦٧٨٩"

    fun normalizeDigits(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            val i = AR_DIGITS.indexOf(c)
            sb.append(if (i >= 0) ('0' + i) else c)
        }
        return sb.toString()
    }

    fun normalizeArabic(s: String): String = s
        .replace(Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]"), "")
        .replace(Regex("[أإآٱ]"), "ا")
        .replace("ى", "ي")
        .replace("ة", "ه")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun clean(s: String): String = s
        .replace(Regex("[\\u200e\\u200f\\u202a-\\u202e]"), "")
        .replace(Regex("^[\\s:.\\-–—]+"), "")
        .replace(Regex("[\\s:.\\-–—]+$"), "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()

    private val DATE_LIKE = Regex("[0-9]{1,4}\\s*[/.\\-]\\s*[0-9]{1,2}\\s*[/.\\-]\\s*[0-9]{1,4}")

    private data class Word(val text: String, val cx: Float, val cy: Float, val x0: Float)

    /**
     * @param words recognised words with their pixel boxes on the rectified card
     * @param side "front" or "back"
     * @param width height of the rectified card the boxes are measured in
     */
    fun extract(words: List<OcrEngine.Word>, side: String, width: Int, height: Int): Map<String, Hit> {
        if (width <= 0 || height <= 0) return emptyMap()
        val norm = words.filter { it.text.isNotBlank() }.map {
            Word(
                it.text,
                cx = (it.x + it.w / 2f) / width,
                cy = (it.y + it.h / 2f) / height,
                x0 = it.x.toFloat() / width
            )
        }
        val out = LinkedHashMap<String, Hit>()
        val slots = if (side == "back") BACK_SLOTS else FRONT_SLOTS

        for (slot in slots) {
            val inside = norm.filter { it.cx >= slot.x0 && it.cx <= slot.x1 && it.cy >= slot.y0 && it.cy <= slot.y1 }
            if (inside.isEmpty()) continue
            if (slot.key == "number") {
                val found = findNumber(inside) ?: findNumber(norm)
                if (found != null) out["number"] = Hit("number", found, "pattern")
            } else if (slot.key == "expiry") {
                val found = findDate(inside)
                if (found != null) out["expiry"] = Hit("expiry", found, "pattern")
            } else {
                val text = joinSlot(inside)
                if (text.length >= 3) out[slot.key] = Hit(slot.key, text, "slot")
            }
        }

        for ((key, wordsForKey) in WORD_FIELDS) {
            findWordField(norm, wordsForKey)?.let { out[key] = Hit(key, clean(it), "word") }
        }
        return out
    }

    private fun joinSlot(items: List<Word>): String {
        if (items.isEmpty()) return ""
        val sorted = items.sortedWith(compareBy<Word> { it.cy }).groupBy { (it.cy * 1000 / 35).toInt() }
        val sb = StringBuilder()
        for (line in sorted.toSortedMap().values) {
            val lineText = line.sortedByDescending { it.x0 }.joinToString(" ") { it.text }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(lineText)
        }
        return clean(sb.toString())
    }

    private fun findWordField(items: List<Word>, words: List<String>): String? {
        for (item in items) {
            val norm = normalizeArabic(item.text)
            for (word in words) {
                val target = normalizeArabic(word)
                if (norm == target || norm.startsWith(target)) return item.text
            }
        }
        return null
    }

    private fun findNumber(items: List<Word>): String? {
        for (item in items) {
            val digits = normalizeDigits(item.text).filter { it in '0'..'9' }
            if (digits.length == 14) return digits
        }
        return null
    }

    private fun findDate(items: List<Word>): String? {
        for (item in items) {
            val norm = normalizeDigits(item.text)
            DATE_LIKE.find(norm)?.let { return it.value }
        }
        return null
    }
}
