package id.kotobacatch.capture.frame

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Mendeteksi frame hitam. Pada konten DRM (Widevine) atau FLAG_SECURE,
 * MediaProjection mengembalikan frame hitam. Frame yang gelap pekat
 * di hampir semua titik sampel diperlakukan sebagai terproteksi.
 */
object BlackFrameDetector {

    private const val GRID = 16
    private const val LUMA_LIMIT = 12
    private const val DARK_RATIO = 0.98

    fun isMostlyBlack(bitmap: Bitmap): Boolean {
        if (bitmap.width < GRID || bitmap.height < GRID) return false
        var dark = 0
        val total = GRID * GRID
        for (gy in 0 until GRID) {
            for (gx in 0 until GRID) {
                val x = (gx * bitmap.width) / GRID + bitmap.width / (GRID * 2)
                val y = (gy * bitmap.height) / GRID + bitmap.height / (GRID * 2)
                val c = bitmap.getPixel(x, y)
                val luma = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                if (luma < LUMA_LIMIT) dark++
            }
        }
        return dark.toDouble() / total >= DARK_RATIO
    }
}
