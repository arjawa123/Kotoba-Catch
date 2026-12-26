package id.kotobacatch.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlin.reflect.KProperty

/**
 * Toast bergaya kertas/tinta. Memakai Toast dengan view sendiri agar tampil di atas dialog dan
 * popup. Android hanya menampilkannya selama aplikasi berada di depan.
 */
object InkToast {
    private val main = Handler(Looper.getMainLooper())
    private var current: Toast? = null

    fun show(context: Context, message: String) {
        if (message.isBlank()) return
        val app = context.applicationContext
        main.post { present(app, message) }
    }

    @Suppress("DEPRECATION")
    private fun present(context: Context, message: String) {
        val colors = overlayColors(ThemePrefs(context).isDark(context))
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val warning = listOf("Gagal", "Izin", "Tidak", "Atur").any { message.startsWith(it) } ||
            message.contains("belum") ||
            listOf("failed", "permission", "not allowed", "not ", "set up").any { message.contains(it, ignoreCase = true) }

        val stamp = TextView(context).apply {
            text = if (warning) "注" else "済"
            textSize = 18f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(colors.onAccent)
            setBackgroundColor(colors.accent)
        }
        val body = TextView(context).apply {
            text = message
            textSize = 14f
            setTextColor(colors.ink)
            setPadding(dp(12), 0, dp(4), 0)
            maxWidth = dp(260)
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(colors.paper)
                setStroke(dp(2), colors.ink)
                cornerRadius = dp(2).toFloat()
            }
            addView(stamp, LinearLayout.LayoutParams(dp(36), dp(36)))
            addView(body)
        }

        current?.cancel()
        current = Toast(context).apply {
            view = box
            duration = if (warning) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
            setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(96))
            show()
        }
    }
}

/** Pengganti state teks status: setiap nilai yang diisi langsung tampil sebagai toast. */
class ToastMessage(private val context: Context) {
    operator fun getValue(thisRef: Any?, property: KProperty<*>): String = ""

    operator fun setValue(thisRef: Any?, property: KProperty<*>, value: String) {
        InkToast.show(context, value)
    }
}

@Composable
fun rememberToast(): ToastMessage {
    val context = LocalContext.current
    return remember(context) { ToastMessage(context) }
}
