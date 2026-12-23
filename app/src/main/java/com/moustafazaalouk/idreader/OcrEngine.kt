package com.moustafazaalouk.idreader

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * On-device OCR with Tesseract 4 and the Arabic LSTM model.
 *
 * The model ships in the APK assets and is copied to the app's private storage on
 * first use (Tesseract needs a real file, not an asset stream). Nothing leaves
 * the device and the app holds no network permission at all.
 */
class OcrEngine(private val context: Context) {

    /** One recognised word with its box on the rectified card. */
    data class Word(val text: String, val x: Int, val y: Int, val w: Int, val h: Int, val confidence: Int)

    data class Result(
        val text: String,
        val lines: List<String>,
        val confidence: Int,
        val words: List<Word> = emptyList()
    )

    private var api: TessBaseAPI? = null

    private fun dataPath(): File {
        val dir = File(context.filesDir, "tessdata")
        if (!dir.exists()) dir.mkdirs()
        val model = File(dir, "ara.traineddata")
        if (!model.exists() || model.length() == 0L) {
            context.assets.open("tessdata/ara.traineddata").use { input ->
                model.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return dir
    }

    fun ensureReady(): Boolean {
        api?.let { return true }
        val dir = dataPath()
        val base = TessBaseAPI()
        val ok = base.init(dir.absolutePath, "ara")
        if (!ok) {
            base.recycle()
            return false
        }
        base.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        base.setVariable("preserve_interword_spaces", "1")
        api = base
        return true
    }

    fun recognize(bitmap: Bitmap): Result {
        val base = api ?: TessBaseAPI().also { api = it }
        base.setImage(bitmap)
        val text = base.getUTF8Text() ?: ""
        val confidence = base.meanConfidence()
        val words = ArrayList<Word>()
        // Word boxes are what the positional reader needs: a real card has no
        // field labels, so where a word sits is the only signal there is.
        base.resultIterator?.let { it ->
            it.begin()
            do {
                val level = TessBaseAPI.PageIteratorLevel.RIL_WORD
                val word = it.getUTF8Text(level)
                val rect = it.getBoundingRect(level)
                if (!word.isNullOrBlank() && rect != null) {
                    words.add(Word(word.trim(), rect.left, rect.top, rect.width(), rect.height(), 0))
                }
            } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
        }
        base.clear()
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        return Result(text, lines, confidence, words)
    }

    /**
     * One line, digits only, on an already-prepared crop. Used by the number pass.
     */
    fun recognizeDigits(bitmap: Bitmap): String {
        val base = api ?: return ""
        return try {
            base.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_LINE)
            base.setVariable("tessedit_char_whitelist", "0123456789\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669")
            base.setImage(bitmap)
            val text = base.getUTF8Text() ?: ""
            base.clear()
            text
        } finally {
            base.setVariable("tessedit_char_whitelist", "")
            base.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
        }
    }

    fun close() {
        api?.recycle()
        api = null
    }
}
