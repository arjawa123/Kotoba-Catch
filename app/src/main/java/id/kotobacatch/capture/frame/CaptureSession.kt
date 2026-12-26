package id.kotobacatch.capture.frame

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.delay

/**
 * Satu sesi MediaProjection: VirtualDisplay + ImageReader.
 * Hanya memegang satu frame terbaru. Bitmap dibuat per permintaan lalu langsung dilepas.
 */
class CaptureSession(
    context: Context,
    private val projection: MediaProjection
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var reader: ImageReader? = null
    private var display: android.hardware.display.VirtualDisplay? = null
    private var held: Image? = null
    private var streaming = false

    init {
        createDisplay()
    }

    /**
     * Dipanggil saat rotasi/perubahan ukuran layar. Android 14+ hanya mengizinkan
     * createVirtualDisplay sekali per MediaProjection, jadi display yang ada diubah ukurannya.
     */
    @Synchronized
    fun rebuild() {
        val current = display ?: return
        val metrics = realMetrics()
        val old = reader
        if (old != null && old.width == metrics.widthPixels && old.height == metrics.heightPixels) return
        dropHeld()
        val newReader = newReader(metrics)
        reader = newReader
        current.resize(metrics.widthPixels, metrics.heightPixels, metrics.densityDpi)
        current.surface = newReader.surface
        old?.setOnImageAvailableListener(null, null)
        old?.close()
        if (streaming) listen(newReader)
    }

    /** Mode Live/Video: selalu menyimpan frame terbaru, dikonversi hanya saat diminta. */
    @Synchronized
    fun startStreaming() {
        streaming = true
        reader?.let {
            listen(it)
            // Buang frame lama yang tertahan selama jeda
            it.acquireLatestImage()?.close()
        }
    }

    @Synchronized
    fun stopStreaming() {
        streaming = false
        reader?.setOnImageAvailableListener(null, null)
        dropHeld()
    }

    /** null bila layar tidak berubah sejak pengambilan terakhir. */
    @Synchronized
    fun takeLatest(): Bitmap? {
        val image = held ?: return null
        held = null
        return try {
            imageToBitmap(image)
        } finally {
            image.close()
        }
    }

    private fun listen(r: ImageReader) {
        r.setOnImageAvailableListener({ keepLatest(it) }, Handler(Looper.getMainLooper()))
    }

    @Synchronized
    private fun keepLatest(r: ImageReader) {
        if (!streaming || r !== reader) return
        val image = r.acquireLatestImage() ?: return
        held?.close()
        held = image
    }

    private fun dropHeld() {
        held?.close()
        held = null
    }

    private fun newReader(metrics: DisplayMetrics): ImageReader = ImageReader.newInstance(
        metrics.widthPixels, metrics.heightPixels, PixelFormat.RGBA_8888, MAX_IMAGES
    )

    private fun createDisplay() {
        releaseDisplay()
        val metrics = realMetrics()
        val newReader = newReader(metrics)
        reader = newReader
        display = projection.createVirtualDisplay(
            "KotobaCapture",
            metrics.widthPixels,
            metrics.heightPixels,
            metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            newReader.surface,
            null,
            null
        )
    }

    /**
     * Mengambil frame terbaru lalu memotong area [viewRect] (koordinat layar).
     * Mengembalikan null jika belum ada frame. Caller bertanggung jawab me-recycle bitmap.
     */
    suspend fun grabCropped(viewRect: Rect): Bitmap? {
        val r = reader ?: return null
        val image = acquireFresh(r) ?: return null
        try {
            val full = imageToBitmap(image)
            val crop = Rect(viewRect).apply {
                intersect(0, 0, full.width, full.height)
            }
            if (crop.width() <= 0 || crop.height() <= 0) {
                full.recycle()
                return null
            }
            val cropped = Bitmap.createBitmap(full, crop.left, crop.top, crop.width(), crop.height())
            if (cropped !== full) full.recycle()
            return cropped
        } finally {
            image.close() // WAJIB, kalau tidak ImageReader kehabisan buffer
        }
    }

    /** Seluruh layar, untuk alur tap FAB langsung tanpa crop. */
    suspend fun grabFullFrame(): Bitmap? = grabCropped(Rect(0, 0, Int.MAX_VALUE, Int.MAX_VALUE))

    private suspend fun acquireFresh(r: ImageReader): Image? {
        repeat(MAX_TRIES) {
            val img = r.acquireLatestImage()
            if (img != null) return img
            delay(RETRY_DELAY_MS)
        }
        return null
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val rowPaddingPx = plane.rowStride - plane.pixelStride * image.width
        val padded = Bitmap.createBitmap(
            image.width + rowPaddingPx / plane.pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )
        padded.copyPixelsFromBuffer(plane.buffer)
        val exact = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        if (exact !== padded) padded.recycle()
        return exact
    }

    private fun realMetrics(): DisplayMetrics {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(dm)
        return dm
    }

    @Synchronized
    private fun releaseDisplay() {
        streaming = false
        dropHeld()
        display?.release()
        display = null
        reader?.close()
        reader = null
    }

    fun close() {
        releaseDisplay()
    }

    companion object {
        // Satu dipegang saat streaming, dua untuk acquireLatestImage
        private const val MAX_IMAGES = 3
        private const val MAX_TRIES = 15
        private const val RETRY_DELAY_MS = 80L
    }
}
