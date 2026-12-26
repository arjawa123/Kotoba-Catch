package id.kotobacatch.capture.ocr

import android.graphics.Bitmap
import android.graphics.Rect
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.tasks.await

/**
 * Hasil OCR berbentuk teks datar. charBoxes[i] adalah kotak layar untuk karakter text[i].
 * Karakter pemisah baris ('\n') punya box null.
 */
data class OcrPage(val text: String, val charBoxes: List<Rect?>)

/** Wrapper ML Kit Japanese (on-device). */
object OcrEngine {

    private val recognizer by lazy {
        TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(bitmap: Bitmap): OcrPage {
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        val text = StringBuilder()
        val boxes = ArrayList<Rect?>()
        // Furigana dibuang dan kolom tegak diurutkan sebelum teks disusun
        for (line in OcrLayout.arrange(result.textBlocks)) {
            for (element in line.elements) {
                val box = element.boundingBox
                val chars = element.text
                val n = chars.length
                for ((k, ch) in chars.withIndex()) {
                    text.append(ch)
                    boxes.add(if (box == null) null else charBox(box, k, n))
                }
            }
            text.append('\n')
            boxes.add(null)
        }
        return OcrPage(text.toString(), boxes)
    }

    /**
     * Estimasi kotak satu karakter dengan membagi kotak elemen secara proporsional.
     * Teks tegak (tinggi > lebar) dibagi dari atas ke bawah, teks mendatar dari kiri ke kanan.
     */
    private fun charBox(box: Rect, k: Int, n: Int): Rect {
        return if (box.height() > box.width()) {
            val step = box.height().toFloat() / n
            Rect(
                box.left,
                (box.top + k * step).toInt(),
                box.right,
                (box.top + (k + 1) * step).toInt()
            )
        } else {
            val step = box.width().toFloat() / n
            Rect(
                (box.left + k * step).toInt(),
                box.top,
                (box.left + (k + 1) * step).toInt(),
                box.bottom
            )
        }
    }
}
