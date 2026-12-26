package id.kotobacatch.capture.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import id.kotobacatch.capture.CaptureMode
import id.kotobacatch.ui.theme.OverlayColors
import id.kotobacatch.ui.theme.ThemePrefs
import id.kotobacatch.ui.theme.overlayColors

/** Menu kotak pilihan mode, dibuka dengan tekan lama pada FAB. Warnanya mengikuti tema. */
class ModeMenu(
    private val context: Context,
    private val onPick: (CaptureMode) -> Unit
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val colors: OverlayColors = overlayColors(ThemePrefs(context).isDark(context))
    private var view: LinearLayout? = null

    val isShowing: Boolean get() = view != null

    fun show(current: CaptureMode) {
        hide()
        val pad = (12 * density).toInt()
        val paper = colors.paper
        val ink = colors.ink
        val onInk = colors.onInk
        val panel = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 0f
            setColor(paper)
            setStroke((2 * density).toInt(), ink)
        }
        val menu = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = panel
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) hide()
                false
            }
        }
        menu.addView(TextView(context).apply {
            text = "MODE"
            textSize = 11f
            setTextColor(ink)
            alpha = 0.6f
            setPadding(pad * 2, pad, pad * 2, 0)
        })
        for (mode in CaptureMode.values()) {
            val selected = mode == current
            menu.addView(TextView(context).apply {
                text = mode.title
                textSize = 16f
                setTextColor(if (selected) onInk else ink)
                background = ColorDrawable(if (selected) ink else Color.TRANSPARENT)
                setPadding(pad * 2, pad, pad * 2, pad)
                setOnClickListener {
                    hide()
                    onPick(mode)
                }
            })
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        windowManager.addView(menu, params)
        view = menu
    }

    fun hide() {
        val v = view ?: return
        view = null
        try {
            windowManager.removeView(v)
        } catch (_: IllegalArgumentException) {
        }
    }
}
