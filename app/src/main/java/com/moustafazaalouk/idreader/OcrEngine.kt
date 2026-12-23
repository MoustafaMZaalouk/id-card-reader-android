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

    data class Result(val text: String, val lines: List<String>, val confidence: Int)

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
        base.clear()
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        return Result(text, lines, confidence)
    }

    fun close() {
        api?.recycle()
        api = null
    }
}
