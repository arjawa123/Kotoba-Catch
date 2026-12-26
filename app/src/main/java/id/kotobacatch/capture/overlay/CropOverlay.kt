package id.kotobacatch.capture.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager

/**
 * Overlay layar penuh untuk drag-to-select.
 * Selesai saat jari diangkat. Area terlalu kecil atau tap biasa dianggap batal (null).
 * Overlay dilepas dulu sebelum callback, supaya tidak ikut tertangkap di frame.
 */
class CropOverlay(
    private val context: Context,
    private val onResult: (Rect?) -> Unit
) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val minSizePx = (48 * density).toInt()

    private var startX = 0f
    private var startY = 0f
    private var curX = 0f
    private var curY = 0f
    private var dragging = false
    private var added = false

    private val dimPaint = Paint().apply { color = 0x88000000.toInt() }
    private val borderPaint = Paint().apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
    }

    private val view = object : View(context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (!dragging) {
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
                return
            }
            val r = selectionRect()
            // Gelapkan empat sisi di sekitar area terpilih, area terpilih tetap terang
            canvas.drawRect(0f, 0f, width.toFloat(), r.top.toFloat(), dimPaint)
            canvas.drawRect(0f, r.bottom.toFloat(), width.toFloat(), height.toFloat(), dimPaint)
            canvas.drawRect(0f, r.top.toFloat(), r.left.toFloat(), r.bottom.toFloat(), dimPaint)
            canvas.drawRect(r.right.toFloat(), r.top.toFloat(), width.toFloat(), r.bottom.toFloat(), dimPaint)
            canvas.drawRect(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat(), borderPaint)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    curX = event.rawX
                    curY = event.rawY
                    dragging = true
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    curX = event.rawX
                    curY = event.rawY
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    curX = event.rawX
                    curY = event.rawY
                    val r = selectionRect()
                    val valid = r.width() >= minSizePx && r.height() >= minSizePx
                    finish(if (valid) r else null)
                }
                MotionEvent.ACTION_CANCEL -> finish(null)
            }
            return true
        }
    }

    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        },
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    )

    fun show() {
        if (added) return
        windowManager.addView(view, params)
        added = true
    }

    private fun selectionRect(): Rect = Rect(
        minOf(startX, curX).toInt(),
        minOf(startY, curY).toInt(),
        maxOf(startX, curX).toInt(),
        maxOf(startY, curY).toInt()
    )

    private fun finish(result: Rect?) {
        if (added) {
            try {
                windowManager.removeView(view)
            } catch (_: IllegalArgumentException) {
                // sudah dilepas
            }
            added = false
        }
        onResult(result)
    }

    /** Melepas overlay tanpa callback (dipakai saat service berhenti). */
    fun dismiss() {
        if (!added) return
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
        }
        added = false
    }
}
