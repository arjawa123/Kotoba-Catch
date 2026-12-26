package id.kotobacatch.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.kotobacatch.i18n.tr

enum class ThemeMode {
    LIGHT, DARK, SYSTEM;

    val title: String
        get() = when (this) {
            LIGHT -> tr("Light", "Terang")
            DARK -> tr("Dark", "Gelap")
            SYSTEM -> tr("System", "Ikuti sistem")
        }
}

/** Pilihan tema disimpan di SharedPreferences, dipakai bersama oleh Compose dan overlay. */
class ThemePrefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)

    var mode: ThemeMode
        get() = ThemeMode.values().firstOrNull { it.name == sp.getString("mode", null) }
            ?: ThemeMode.SYSTEM
        set(value) { sp.edit().putString("mode", value.name).apply() }

    /** Untuk View di service (FAB dan menu), yang dibaca sekali saat view dibuat. */
    fun isDark(context: Context): Boolean = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }
}

/**
 * Mode yang dipakai Compose. Null berarti belum diubah di sesi ini, jadi nilai dibaca dari
 * SharedPreferences. Mengubahnya dari tab Setting langsung memperbarui seluruh layar.
 */
object ThemeState {
    var mode: ThemeMode? by mutableStateOf<ThemeMode?>(null)

    fun set(context: Context, value: ThemeMode) {
        ThemePrefs(context).mode = value
        mode = value
    }
}

/** Warna untuk View overlay. Nilainya sama dengan palet di Theme.kt. */
class OverlayColors(
    val paper: Int,
    val ink: Int,
    val onInk: Int,
    val accent: Int,
    val onAccent: Int,
)

fun overlayColors(dark: Boolean): OverlayColors =
    if (dark) {
        OverlayColors(
            paper = 0xFF121211.toInt(),
            ink = 0xFFEDEAE0.toInt(),
            onInk = 0xFF121211.toInt(),
            accent = 0xFFE0574A.toInt(),
            onAccent = 0xFF121211.toInt(),
        )
    } else {
        OverlayColors(
            paper = 0xFFF3F0E7.toInt(),
            ink = 0xFF161614.toInt(),
            onInk = 0xFFF3F0E7.toInt(),
            accent = 0xFFB3302A.toInt(),
            onAccent = 0xFFF3F0E7.toInt(),
        )
    }
