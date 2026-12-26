package id.kotobacatch.capture.overlay

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import id.kotobacatch.capture.CaptureMode
import id.kotobacatch.ui.theme.OverlayColors
import id.kotobacatch.ui.theme.ThemePrefs
import id.kotobacatch.ui.theme.overlayColors
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

private const val CLOSE_RADIUS_DP = 80f

/** Setelah sekian lama tidak disentuh, FAB menempel ke tepi layar dan memudar. */
private const val IDLE_BEFORE_DOCK_MS = 2500L
private const val DOCKED_ALPHA = 0.35f
private const val DOCK_ANIM_MS = 600L
private const val EDGE_MARGIN_DP = 8
private const val MIN_SCAN_MS = 500L

/**
 * FAB melayang berbentuk kotak tajam, warnanya mengikuti tema (cap merah).
 * - Bisa di-drag. Saat di-drag, tombol ✕ muncul di bawah layar. Dilepas di dekat ✕ = onDragClose.
 * - Tap biasa = onTap.
 * - Tidak disentuh beberapa detik: menempel ke tepi layar, transparan, dan bergerak
 *   dengan pegas (overshoot + squash) supaya terasa seperti cairan.
 * - Sentuhan berikutnya membangunkan FAB.
 *
 * Dibuat dari View biasa, bukan Compose, karena Compose di service butuh
 * LifecycleOwner dan SavedStateRegistry tambahan.
 */
class FabOverlay(
    private val context: Context,
    private val onTap: () -> Unit,
    private val onDragClose: () -> Unit,
    private val onLongPress: () -> Unit = {}
) {
    private var longPressed = false
    private val longPressRunnable = Runnable {
        longPressed = true
        onLongPress()
    }

    /** Di Live/Video tombol ini start/pause, jadi satu tap langsung bekerja walau sedang menepi. */
    private var tapWhenDocked = false

    fun setState(mode: CaptureMode, scanning: Boolean) {
        val manual = mode == CaptureMode.MANUAL
        tapWhenDocked = !manual
        val icon = if (scanning) "❚❚" else "▶\uFE0E"
        idleText = if (manual) mode.fabLabel else "$icon\n${mode.fabLabel}"
        idleSize = if (manual) 22f else 12f
        endScanning()
    }

    private var idleText = "辞"
    private var idleSize = 22f
    private var spinner: ValueAnimator? = null
    private var scanStartedAt = 0L
    private val endScanRunnable = Runnable { endScanning() }

    /** Loading di tombol: tulisan "scanning" dengan garis yang berputar di dalam kotak. */
    fun setScanning(on: Boolean) {
        handler.removeCallbacks(endScanRunnable)
        if (!on) {
            // Tampil sebentar walau OCR sangat cepat, supaya tidak hanya berkedip
            val left = MIN_SCAN_MS - (SystemClock.uptimeMillis() - scanStartedAt)
            handler.postDelayed(endScanRunnable, left.coerceAtLeast(0L))
            return
        }
        scanStartedAt = SystemClock.uptimeMillis()
        if (spinner != null) return
        handler.removeCallbacks(dockRunnable)
        if (docked) {
            docked = false
            animateTo(undockedX(), 1f)
        }
        val sweep = ScanSquare(colors.accent, colors.onAccent, colors.ink, density)
        view.background = sweep
        view.text = ""
        view.textSize = 10f
        spinner = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 800L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { sweep.angle = it.animatedValue as Float }
            start()
        }
    }

    private fun endScanning() {
        handler.removeCallbacks(endScanRunnable)
        val wasSpinning = spinner != null
        spinner?.cancel()
        spinner = null
        view.background = square(colors.accent, colors.ink, density)
        view.text = idleText
        view.textSize = idleSize
        if (wasSpinning) scheduleDock()
    }

    /** Kotak FAB di layar, supaya diabaikan oleh pemindai. */
    fun bounds(): Rect? {
        if (!added) return null
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        return Rect(at[0], at[1], at[0] + fabPx, at[1] + fabPx)
    }

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val colors: OverlayColors = overlayColors(ThemePrefs(context).isDark(context))
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private val fabPx = (56 * density).toInt()
    private val marginPx = (EDGE_MARGIN_DP * density).toInt()
    private val closeTarget = CloseTarget(context, colors)
    private val handler = Handler(Looper.getMainLooper())
    private val dockRunnable = Runnable { dock() }
    private var animator: ValueAnimator? = null
    private var docked = false
    private var dockedLeft = false
    private var added = false

    private val view: TextView = TextView(context).apply {
        text = "辞"
        setTextColor(colors.onAccent)
        textSize = 22f
        gravity = Gravity.CENTER
        background = square(colors.accent, colors.ink, density)
        elevation = 0f
        contentDescription = "Tangkap kotoba"
    }

    private val params = WindowManager.LayoutParams(
        fabPx,
        fabPx,
        overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = (context.resources.displayMetrics.widthPixels - 80 * density).toInt()
        y = (context.resources.displayMetrics.heightPixels / 2).toInt()
    }

    init {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        // Tap yang hanya membangunkan FAB dari tepi tidak memicu capture
        var wasDocked = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    handler.removeCallbacks(dockRunnable)
                    wasDocked = docked
                    if (docked) {
                        // Sentuhan membangunkan FAB dari tepi
                        docked = false
                        animateTo(undockedX(), 1f)
                    }
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    longPressed = false
                    handler.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    if (!moved && (abs(dx) > slop || abs(dy) > slop)) {
                        moved = true
                        handler.removeCallbacks(longPressRunnable)
                        animator?.cancel()
                        closeTarget.show()
                    }
                    if (moved) {
                        params.x = (startX + dx).toInt()
                        params.y = (startY + dy).toInt()
                        if (added) windowManager.updateViewLayout(view, params)
                        closeTarget.setHighlighted(isOverCloseTarget())
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    if (!moved) {
                        if ((!wasDocked || tapWhenDocked) && !longPressed) onTap()
                    } else {
                        val close = isOverCloseTarget()
                        closeTarget.hide()
                        if (close) onDragClose()
                    }
                    scheduleDock()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    closeTarget.hide()
                    scheduleDock()
                    true
                }
                else -> false
            }
        }
    }

    /** Pusat FAB dalam koordinat layar. */
    private fun isOverCloseTarget(): Boolean {
        val cx = params.x + fabPx / 2f
        val cy = params.y + fabPx / 2f
        return closeTarget.isNear(cx, cy)
    }

    fun show() {
        if (added) return
        windowManager.addView(view, params)
        added = true
        scheduleDock()
    }

    fun setHidden(hidden: Boolean) {
        view.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
    }

    fun remove() {
        handler.removeCallbacks(dockRunnable)
        handler.removeCallbacks(longPressRunnable)
        handler.removeCallbacks(endScanRunnable)
        spinner?.cancel()
        spinner = null
        animator?.cancel()
        animator = null
        closeTarget.hide()
        if (!added) return
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
            // view sudah dilepas sistem; abaikan
        }
        added = false
    }

    private fun scheduleDock() {
        handler.removeCallbacks(dockRunnable)
        if (added) handler.postDelayed(dockRunnable, IDLE_BEFORE_DOCK_MS)
    }

    private fun dock() {
        if (!added || docked) return
        val screenCenter = screenWidth() / 2
        dockedLeft = params.x + fabPx / 2 < screenCenter
        docked = true
        animateTo(if (dockedLeft) dockedLeftX() else dockedRightX(), DOCKED_ALPHA)
    }

    private fun screenWidth(): Int = context.resources.displayMetrics.widthPixels

    /** Hanya 45% FAB yang tersisa di tepi. */
    private fun dockedLeftX(): Int = -(fabPx * 0.55f).toInt()
    private fun dockedRightX(): Int = screenWidth() - (fabPx * 0.45f).toInt()

    private fun undockedX(): Int =
        if (dockedLeft) marginPx else screenWidth() - fabPx - marginPx

    /**
     * Animasi pegas: posisi overshoot lalu kembali, dengan squash ringan di tengah gerakan.
     * Animasi yang dibatalkan (karena disentuh) tidak melompat ke posisi akhir.
     */
    private fun animateTo(targetX: Int, targetAlpha: Float) {
        animator?.cancel()
        val startX = params.x.toFloat()
        val startAlpha = view.alpha
        var cancelled = false
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = DOCK_ANIM_MS
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener { a ->
                val f = (a.animatedValue as Float)
                val clamped = f.coerceIn(0f, 1f)
                val squash = sin(clamped * Math.PI).toFloat()
                params.x = (startX + (targetX - startX) * f).toInt()
                view.alpha = startAlpha + (targetAlpha - startAlpha) * clamped
                view.scaleX = 1f - 0.12f * squash
                view.scaleY = 1f + 0.06f * squash
                if (added) windowManager.updateViewLayout(view, params)
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    view.scaleX = 1f
                    view.scaleY = 1f
                    if (!cancelled) {
                        params.x = targetX
                        view.alpha = targetAlpha
                        if (added) windowManager.updateViewLayout(view, params)
                    }
                }
            })
            start()
        }
    }
}

/** Kotak tajam dengan garis tepi, tanpa sudut membulat. */
private fun square(fill: Int, edge: Int, density: Float): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = 0f
        setColor(fill)
        setStroke((2 * density).toInt(), edge)
    }

/** Latar FAB saat OCR berjalan: kotak yang diisi merah dengan garis putih berputar di dalamnya. */
private class ScanSquare(
    private val fill: Int,
    private val spin: Int,
    private val edge: Int,
    private val density: Float
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val arc = RectF()

    var angle = 0f
        set(value) {
            field = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val border = 2f * density

        // Isi dan tepi kotak tetap digambar, sama seperti tombol saat diam
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawRect(b, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = border
        paint.color = edge
        canvas.drawRect(
            b.left + border / 2, b.top + border / 2,
            b.right - border / 2, b.bottom - border / 2,
            paint
        )

        // Busur berputar di dalam kotak, dengan ujung datar agar tetap tajam
        val inset = 12f * density
        arc.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f * density
        paint.strokeCap = Paint.Cap.BUTT
        paint.color = spin
        canvas.drawArc(arc, angle, 100f, false, paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** Tombol ✕ kotak di bagian bawah layar, muncul saat FAB sedang di-drag. */
private class CloseTarget(private val context: Context, private val colors: OverlayColors) {

    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val sizePx = (64 * density).toInt()
    private val bottomMarginPx = (48 * density).toInt()
    private var added = false

    private val view = TextView(context).apply {
        text = "✕"
        setTextColor(colors.onInk)
        textSize = 22f
        gravity = Gravity.CENTER
        background = square(colors.ink, colors.ink, density)
    }

    private val params = WindowManager.LayoutParams(
        sizePx,
        sizePx,
        overlayType(),
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        y = bottomMarginPx
    }

    private fun centerX(): Float = context.resources.displayMetrics.widthPixels / 2f

    private fun centerY(): Float =
        context.resources.displayMetrics.heightPixels - bottomMarginPx - sizePx / 2f

    fun isNear(x: Float, y: Float): Boolean =
        hypot(x - centerX(), y - centerY()) < CLOSE_RADIUS_DP * density

    fun show() {
        if (added) return
        windowManager.addView(view, params)
        added = true
    }

    fun hide() {
        if (!added) return
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
        }
        added = false
    }

    fun setHighlighted(on: Boolean) {
        view.background = if (on) {
            square(colors.accent, colors.accent, density)
        } else {
            square(colors.ink, colors.ink, density)
        }
        view.setTextColor(if (on) colors.onAccent else colors.onInk)
    }
}

@Suppress("DEPRECATION")
internal fun overlayType(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        WindowManager.LayoutParams.TYPE_PHONE
    }
