package id.kotobacatch.capture.live

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs

/**
 * Sidik frame yang murah: sampel kecerahan pada grid. Dipakai untuk memutuskan
 * apakah OCR perlu dijalankan. Titik yang tertutup overlay sendiri diberi -1.
 */
object FrameSignature {

    private const val LUMA_DELTA = 24
    private const val BRIGHT = 190

    fun sample(bitmap: Bitmap, region: Rect, mask: List<Rect>, cols: Int, rows: Int): IntArray {
        val out = IntArray(cols * rows)
        for (gy in 0 until rows) {
            val y = (region.top + (gy * 2 + 1) * region.height() / (rows * 2))
                .coerceIn(0, bitmap.height - 1)
            for (gx in 0 until cols) {
                val x = (region.left + (gx * 2 + 1) * region.width() / (cols * 2))
                    .coerceIn(0, bitmap.width - 1)
                out[gy * cols + gx] = if (mask.any { it.contains(x, y) }) {
                    -1
                } else {
                    val c = bitmap.getPixel(x, y)
                    (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                }
            }
        }
        return out
    }

    /** Untuk mode Live: apakah isi layar bergeser/berubah. */
    fun changed(a: IntArray?, b: IntArray): Boolean {
        if (a == null || a.size != b.size) return true
        var valid = 0
        var diff = 0
        for (i in a.indices) {
            if (a[i] < 0 || b[i] < 0) continue
            valid++
            if (abs(a[i] - b[i]) > LUMA_DELTA) diff++
        }
        return valid > 0 && diff * 33 > valid // lebih dari 3%
    }

    /** Untuk mode Video: hanya piksel terang (umumnya subtitle) yang dibandingkan. */
    fun brightChanged(a: IntArray?, b: IntArray): Boolean {
        if (a == null || a.size != b.size) return true
        var union = 0
        var diff = 0
        for (i in a.indices) {
            if (a[i] < 0 || b[i] < 0) continue
            val x = a[i] > BRIGHT
            val y = b[i] > BRIGHT
            if (x || y) union++
            if (x != y) diff++
        }
        return diff >= 6 && diff * 100 > union * 15
    }
}
