package id.kotobacatch.capture.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import id.kotobacatch.segmentation.Token
import id.kotobacatch.ui.theme.ThemePrefs
import id.kotobacatch.ui.theme.overlayColors
import kotlin.math.abs

/** Android 12+ memblokir sentuhan tembus bila overlay lebih pekat dari 0.8. */
private const val PASS_THROUGH_ALPHA = 0.8f
private const val RESTORE_MS = 1500L
private const val MAX_HOTSPOTS = 30

/** Jendela diperbarui sedikit demi sedikit supaya main thread tidak tersendat. */
private const val SPOTS_PER_FRAME = 4
private const val FRAME_MS = 16L
private const val AFTER_POPUP_DELAY_MS = 300L

/**
 * Overlay layar penuh di atas aplikasi lain berisi garis bawah kata.
 * Overlay ini tembus sentuh sehingga aplikasi di bawah bisa di-scroll. Tap pada kata
 * ditangkap jendela kecil transparan di atas tiap baris kata. Jendela itu dipakai ulang:
 * saat tidak diperlukan hanya dibuat tembus sentuh, tidak dibongkar.
 */
class LiveOverlay(
    private val context: Context,
    private val onWordTap: (Token) -> Unit = {}
) {
    private class Spot(val view: View, val params: WindowManager.LayoutParams)

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val accent = overlayColors(ThemePrefs(context).isDark(context)).accent
    private val handler = Handler(Looper.getMainLooper())
    private var added = false
    private var hidden = false
    private var dragging = false
    private var words: List<Token> = emptyList()

    private val spots = ArrayList<Spot>()
    private var targets: List<Rect> = emptyList()
    private var cursor = 0

    private val applyRunnable = object : Runnable {
        override fun run() {
            if (!added) return
            var budget = SPOTS_PER_FRAME
            val count = maxOf(targets.size, spots.size)
            while (budget > 0 && cursor < count) {
                if (applySpot(cursor)) budget--
                cursor++
            }
            if (cursor < count) handler.postDelayed(this, FRAME_MS)
        }
    }

    private val restoreRunnable = Runnable {
        dragging = false
        updateHotspots()
    }

    private val view = object : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val origin = IntArray(2)

        override fun onDraw(canvas: Canvas) {
            if (hidden) return
            getLocationOnScreen(origin)
            canvas.save()
            canvas.translate(-origin[0].toFloat(), -origin[1].toFloat())
            drawWords(canvas, paint)
            canvas.restore()
        }
    }

    private val params = windowParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        baseFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    ).apply { alpha = PASS_THROUGH_ALPHA }

    fun show() {
        if (added) return
        windowManager.addView(view, params)
        added = true
    }

    fun remove() {
        handler.removeCallbacks(applyRunnable)
        handler.removeCallbacks(restoreRunnable)
        words = emptyList()
        targets = emptyList()
        for (spot in spots) removeSafely(spot.view)
        spots.clear()
        if (!added) return
        removeSafely(view)
        added = false
    }

    /** Disembunyikan selama popup kamus terbuka, karena overlay selalu di atas activity. */
    fun setHidden(value: Boolean) {
        if (hidden == value) return
        hidden = value
        view.invalidate()
        // Saat kembali, tunggu popup selesai menutup dulu
        updateHotspots(if (value) 0L else AFTER_POPUP_DELAY_MS)
    }

    fun setWords(value: List<Token>) {
        words = value
        view.invalidate()
        updateHotspots()
    }

    fun clearWords() {
        if (words.isEmpty()) return
        setWords(emptyList())
    }

    /** Area garis bawah, diabaikan saat mendeteksi perubahan layar. */
    fun wordRects(): List<Rect> {
        // Hanya garisnya yang diabaikan, supaya teksnya tetap ikut dibandingkan saat scroll
        val pad = (4 * density).toInt()
        return words.map {
            val b = it.box
            if (b.height() > b.width() * 1.5f) {
                Rect(b.left - pad, b.top, b.left + 1, b.bottom)
            } else {
                Rect(b.left, b.bottom - 1, b.right, b.bottom + pad)
            }
        }
    }

    fun hasWords(): Boolean = words.isNotEmpty()

    private fun updateHotspots(delayMs: Long = 0L) {
        handler.removeCallbacks(applyRunnable)
        if (!added) return
        targets = if (hidden || dragging) emptyList() else mergedAreas()
        cursor = 0
        handler.postDelayed(applyRunnable, delayMs)
    }

    /** Menyesuaikan jendela ke-[i] dengan targetnya. true bila ada panggilan ke WindowManager. */
    private fun applySpot(i: Int): Boolean {
        val area = targets.getOrNull(i)
        val spot = spots.getOrNull(i)
        if (spot == null) {
            if (area == null) return false
            val p = windowParams(area.width(), area.height(), baseFlags()).apply {
                x = area.left
                y = area.top
            }
            val v = hotspot()
            windowManager.addView(v, p)
            spots.add(Spot(v, p))
            return true
        }
        val p = spot.params
        val flags = if (area == null) {
            baseFlags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            baseFlags()
        }
        // Alpha 0 supaya jendela nganggur tidak menghalangi sentuhan ke aplikasi lain
        val alpha = if (area == null) 0f else 1f
        val same = p.flags == flags && p.alpha == alpha && (area == null ||
            (p.x == area.left && p.y == area.top && p.width == area.width() && p.height == area.height()))
        if (same) return false
        p.flags = flags
        p.alpha = alpha
        if (area != null) {
            p.x = area.left
            p.y = area.top
            p.width = area.width()
            p.height = area.height()
        }
        windowManager.updateViewLayout(spot.view, p)
        return true
    }

    /** Kata pada baris yang sama dan berdekatan digabung supaya jendelanya sedikit. */
    private fun mergedAreas(): List<Rect> {
        val pad = (4 * density).toInt()
        val areas = ArrayList<Rect>()
        for (t in words) {
            val r = Rect(t.box).apply { inset(-pad, -pad) }
            val near = areas.firstOrNull { a ->
                val overlap = minOf(a.bottom, r.bottom) - maxOf(a.top, r.top)
                val gap = maxOf(a.left, r.left) - minOf(a.right, r.right)
                overlap * 2 > minOf(a.height(), r.height()) && gap < r.height()
            }
            if (near != null) near.union(r) else areas.add(r)
        }
        return areas.take(MAX_HOTSPOTS)
    }

    private fun hotspot(): View {
        val slop = ViewConfiguration.get(context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var dragged = false
        return View(context).apply {
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = event.rawX
                        downY = event.rawY
                        dragged = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!dragged && (abs(event.rawX - downX) > slop || abs(event.rawY - downY) > slop)) {
                            // User mau scroll: minggir dulu supaya geseran berikutnya tembus
                            dragged = true
                            dragging = true
                            handler.removeCallbacks(restoreRunnable)
                            handler.postDelayed(restoreRunnable, RESTORE_MS)
                            v.post { updateHotspots() }
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!dragged) {
                            val x = event.rawX.toInt()
                            val y = event.rawY.toInt()
                            v.post { wordAt(x, y)?.let(onWordTap) }
                        }
                    }
                }
                true
            }
        }
    }

    private fun removeSafely(v: View) {
        try {
            windowManager.removeView(v)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun wordAt(x: Int, y: Int): Token? {
        val pad = (6 * density).toInt()
        return words
            .filter { Rect(it.box).apply { inset(-pad, -pad) }.contains(x, y) }
            .minByOrNull { it.box.width() * it.box.height() }
    }

    private fun drawWords(canvas: Canvas, paint: Paint) {
        val stroke = 2.5f * density
        paint.style = Paint.Style.FILL
        paint.color = accent
        for (t in words) {
            val b = t.box
            if (b.height() > b.width() * 1.5f) {
                canvas.drawRect(b.left - stroke, b.top.toFloat(), b.left.toFloat(), b.bottom.toFloat(), paint)
            } else {
                canvas.drawRect(b.left.toFloat(), b.bottom.toFloat(), b.right.toFloat(), b.bottom + stroke, paint)
            }
        }
    }

    private fun windowParams(width: Int, height: Int, flags: Int) =
        WindowManager.LayoutParams(width, height, overlayType(), flags, PixelFormat.TRANSLUCENT)
            .apply {
                gravity = Gravity.TOP or Gravity.START
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    setFitInsetsTypes(0)
                }
            }

    private fun baseFlags(): Int =
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
}
