package id.kotobacatch.share

import id.kotobacatch.i18n.tr

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.ComponentActivity
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.capture.CaptureResult
import id.kotobacatch.capture.ocr.OcrEngine
import id.kotobacatch.capture.ocr.OcrPage
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.segmentation.LongestMatchSegmenter
import id.kotobacatch.ui.result.CaptureResultActivity
import id.kotobacatch.ui.theme.InkToast
import id.kotobacatch.ui.theme.ThemePrefs
import id.kotobacatch.ui.theme.overlayColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Menerima gambar atau teks dari Share Sheet, lalu menampilkannya di layar hasil yang sama
 * dengan capture. Teks digambar dulu menjadi bitmap agar tiap kata bisa di-tap.
 */
class ShareActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        InkToast.show(this, tr("Processing...", "Memproses..."))
        lifecycleScope.launch {
            try {
                process()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(tr("Failed: ${e.message}", "Gagal: ${e.message}"))
            }
            finish()
        }
    }

    private suspend fun process() {
        if (intent.action != Intent.ACTION_SEND) return

        val (frame, page) = if (intent.type?.startsWith("image/") == true) {
            val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?: return toast(tr("Image not found.", "Gambar tidak ditemukan."))
            val bitmap = withContext(Dispatchers.IO) { loadImage(uri) }
                ?: return toast(tr("Image can't be opened.", "Gambar tidak bisa dibuka."))
            bitmap to OcrEngine.recognize(bitmap)
        } else {
            val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            if (text.isEmpty()) return toast(tr("Text is empty.", "Teks kosong."))
            if (text.length > MAX_TEXT) toast(tr("Text trimmed to $MAX_TEXT characters.", "Teks dipotong sampai $MAX_TEXT karakter."))
            withContext(Dispatchers.Default) { renderText(text.take(MAX_TEXT)) }
        }

        val tokens = withContext(Dispatchers.IO) {
            val db = KotobaDatabase(applicationContext)
            try {
                LongestMatchSegmenter(DictRepository(db)).segment(page)
            } finally {
                db.close()
            }
        }
        if (tokens.isEmpty()) {
            frame.recycle()
            return toast(tr("No kotoba matched the dictionary.", "Tidak ada kotoba yang cocok dengan kamus."))
        }

        CaptureBus.setResult(CaptureResult(frame, tokens))
        startActivity(
            Intent(this, CaptureResultActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }

    /** Gambar besar diperkecil supaya tidak kehabisan memori. */
    private fun loadImage(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > MAX_SIDE) {
                    decoder.setTargetSampleSize((longest + MAX_SIDE - 1) / MAX_SIDE)
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            while (longest / inSampleSize.coerceAtLeast(1) > MAX_SIDE) {
                inSampleSize = inSampleSize.coerceAtLeast(1) * 2
            }
        }
        return contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun renderText(text: String): Pair<Bitmap, OcrPage> {
        val colors = overlayColors(ThemePrefs(this).isDark(this))
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            textSize = TEXT_SIZE
            color = colors.ink
        }
        val layout = StaticLayout.Builder
            .obtain(text, 0, text.length, paint, PAGE_WIDTH - 2 * PADDING)
            .setLineSpacing(0f, 1.4f)
            .build()

        // Halaman minimal setinggi layar, supaya teks pendek tidak menyisakan ruang hitam
        val screen = resources.displayMetrics
        val shortSide = minOf(screen.widthPixels, screen.heightPixels)
        val longSide = maxOf(screen.widthPixels, screen.heightPixels)
        val portrait = screen.heightPixels >= screen.widthPixels
        val minHeight = if (portrait) PAGE_WIDTH * longSide / shortSide else 0
        val pageHeight = maxOf(minHeight, TOP_SPACE + layout.height + FOOTER_SPACE + BOTTOM_SPACE)
        // Teks pendek diletakkan agak ke tengah
        val top = maxOf(TOP_SPACE, (pageHeight - layout.height - FOOTER_SPACE - BOTTOM_SPACE) * 2 / 5)

        val bitmap = Bitmap.createBitmap(PAGE_WIDTH, pageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(colors.paper)
        canvas.save()
        canvas.translate(PADDING.toFloat(), top.toFloat())
        layout.draw(canvas)
        canvas.restore()

        // Penutup halaman, di atas tombol tutup. Tidak ikut dianalisis.
        val footer = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = colors.accent
            textSize = 48f
        }
        val footerY = (pageHeight - BOTTOM_SPACE).toFloat()
        canvas.drawText(tr("( ˘ω˘ )つ Read", "( ˘ω˘ )つ 読"), PAGE_WIDTH / 2f, footerY - 64f, footer)
        footer.color = colors.ink
        footer.alpha = 140
        footer.textSize = 32f
        canvas.drawText(tr("Tap an underlined word to see its meaning", "Ketuk kata bergaris untuk melihat arti"), PAGE_WIDTH / 2f, footerY, footer)

        val boxes = List(text.length) { i ->
            if (text[i] == '\n') {
                null
            } else {
                val line = layout.getLineForOffset(i)
                val left = layout.getPrimaryHorizontal(i)
                val right = left + paint.measureText(text, i, i + 1)
                Rect(
                    PADDING + left.toInt(),
                    top + layout.getLineTop(line),
                    PADDING + right.toInt(),
                    top + layout.getLineBaseline(line) + paint.fontMetricsInt.descent
                )
            }
        }
        return bitmap to OcrPage(text, boxes)
    }

    private fun toast(message: String) {
        InkToast.show(this, message)
    }

    private companion object {
        const val MAX_SIDE = 4096
        const val MAX_TEXT = 1500
        const val PAGE_WIDTH = 1080
        const val PADDING = 40
        const val TOP_SPACE = 140
        const val FOOTER_SPACE = 200
        const val BOTTOM_SPACE = 260
        const val TEXT_SIZE = 52f
    }
}
