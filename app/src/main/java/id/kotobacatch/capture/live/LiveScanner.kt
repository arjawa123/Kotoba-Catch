package id.kotobacatch.capture.live

import id.kotobacatch.i18n.tr

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.PowerManager
import android.os.SystemClock
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.capture.CaptureMode
import id.kotobacatch.capture.CapturePrefs
import id.kotobacatch.capture.VideoArea
import id.kotobacatch.capture.frame.BlackFrameDetector
import id.kotobacatch.capture.frame.CaptureSession
import id.kotobacatch.capture.ocr.OcrEngine
import id.kotobacatch.capture.ocr.OcrPage
import id.kotobacatch.capture.overlay.LiveOverlay
import id.kotobacatch.segmentation.LongestMatchSegmenter
import id.kotobacatch.segmentation.Token
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val STABLE_MS = 350L
private const val VIDEO_FORCE_MS = 5000L
private const val HIDE_SETTLE_MS = 120L
private const val AFTER_POPUP_MS = 800L

/**
 * Loop pemindaian untuk mode Live dan Video. Hemat daya:
 * - OCR dibatasi ScanRate (dua kali lebih jarang saat Penghemat Baterai).
 * - Layar tidak berubah = tidak ada OCR.
 * - Live: menunggu scroll berhenti dulu.
 * - Video: hanya area subtitle, OCR saat bagian terangnya berubah.
 * - Layar mati atau sedang memilih kata = jeda.
 */
class LiveScanner(
    private val context: Context,
    private val session: CaptureSession,
    private val overlay: LiveOverlay,
    private val segmenter: LongestMatchSegmenter,
    private val fabBounds: () -> Rect?,
    private val isPaused: () -> Boolean,
    private val onScanning: (Boolean) -> Unit
) {
    private val power = context.getSystemService(PowerManager::class.java)
    private val prefs = CapturePrefs(context)

    /** Berjalan sampai coroutine dibatalkan. */
    suspend fun run(mode: CaptureMode) {
        val video = mode == CaptureMode.VIDEO
        var latest: Bitmap? = null
        var previous: IntArray? = null
        var scanned: IntArray? = null
        var dirty = false
        var changedAt = 0L
        var scannedAt = 0L

        var wasCovered = false
        // Hasil scan terakhir, dipakai lagi bila layar kembali ke posisi yang sama
        var saved: List<Token> = emptyList()

        while (true) {
            if (!power.isInteractive || isPaused()) {
                if (isPaused()) wasCovered = true
                delay(200)
                continue
            }
            if (wasCovered) {
                // Popup/menu baru ditutup: jadikan layar ini acuan, jangan scan ulang
                wasCovered = false
                delay(AFTER_POPUP_MS)
                val after = withContext(Dispatchers.IO) { session.takeLatest() }
                if (after != null) {
                    latest?.recycle()
                    latest = after
                    if (scanned != null) {
                        previous = signatureOf(after, video)
                        scanned = previous
                        dirty = false
                    }
                }
                continue
            }
            val interval = prefs.rate.minIntervalMs * if (power.isPowerSaveMode) 2 else 1
            val frame = withContext(Dispatchers.IO) { session.takeLatest() }
            val now = SystemClock.uptimeMillis()

            if (frame != null) {
                latest?.recycle()
                latest = frame
                val signature = signatureOf(frame, video)
                if (video) {
                    if (FrameSignature.brightChanged(scanned, signature) ||
                        now - scannedAt > VIDEO_FORCE_MS
                    ) {
                        dirty = true
                    }
                } else {
                    if (FrameSignature.changed(previous, signature)) changedAt = now
                    // Dibandingkan dengan layar yang terakhir discan: hanya pergeseran
                    // isi (scroll) yang memicu scan, bukan perubahan kecil
                    if (FrameSignature.changed(scanned, signature)) {
                        dirty = true
                        overlay.clearWords()
                    } else {
                        dirty = false
                        if (!overlay.hasWords() && saved.isNotEmpty()) overlay.setWords(saved)
                    }
                }
                previous = signature
            }

            val current = latest
            val stable = video || now - changedAt >= STABLE_MS
            if (dirty && current != null && stable && now - scannedAt >= interval) {
                dirty = false
                scannedAt = now
                scanned = previous
                saved = scan(current, video)
            }

            delay(
                when {
                    video -> (interval / 3).coerceAtLeast(200L)
                    dirty -> 150L
                    else -> 400L
                }
            )
        }
    }

    private fun signatureOf(frame: Bitmap, video: Boolean): IntArray {
        val mask = overlay.wordRects() + listOfNotNull(fabBounds())
        return FrameSignature.sample(
            frame, regionOf(frame, video), mask,
            if (video) 96 else 48, if (video) 40 else 96
        )
    }

    private fun regionOf(frame: Bitmap, video: Boolean): Rect {
        val w = frame.width
        val h = frame.height
        if (!video) return Rect(0, 0, w, h)
        val landscape = context.resources.configuration.orientation ==
            Configuration.ORIENTATION_LANDSCAPE
        return when (prefs.videoArea) {
            // Tegak: pemutar video biasanya di atas. Mendatar: subtitle di bawah.
            VideoArea.AUTO -> if (landscape) Rect(0, h * 55 / 100, w, h) else Rect(0, 0, w, h / 2)
            VideoArea.TOP -> Rect(0, 0, w, h * 45 / 100)
            VideoArea.MIDDLE -> Rect(0, h * 30 / 100, w, h * 70 / 100)
            VideoArea.BOTTOM -> Rect(0, h * 55 / 100, w, h)
        }
    }

    private suspend fun scan(frame: Bitmap, video: Boolean): List<Token> {
        val region = regionOf(frame, video)
        if (BlackFrameDetector.isMostlyBlack(frame)) {
            overlay.clearWords()
            CaptureBus.setStatus(tr("Screen is dark or protected (DRM). Can't be read.", "Layar gelap atau terlindungi (DRM). Tidak bisa dibaca."))
            return emptyList()
        }
        onScanning(true)
        var found: List<Token> = emptyList()
        try {
            val input = if (region.width() == frame.width && region.height() == frame.height) {
                frame
            } else {
                Bitmap.createBitmap(frame, region.left, region.top, region.width(), region.height())
            }
            val page = OcrEngine.recognize(input)
            if (input !== frame) input.recycle()

            val shifted = OcrPage(
                page.text,
                page.charBoxes.map { box ->
                    box?.let { Rect(it).apply { offset(region.left, region.top) } }
                }
            )
            val fab = fabBounds()
            val tokens = withContext(Dispatchers.IO) { segmenter.segment(shifted) }
                .filter { fab == null || !Rect.intersects(fab, it.box) }
            overlay.setWords(tokens)
            found = tokens
            CaptureBus.setLastText(page.text)
            CaptureBus.setStatus(tr("${tokens.size} kotoba on screen.", "${tokens.size} kotoba di layar."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CaptureBus.setStatus(tr("Failed: ${e.message}", "Gagal: ${e.message}"))
        }
        onScanning(false)
        delay(HIDE_SETTLE_MS)
        return found
    }
}
