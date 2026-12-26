package id.kotobacatch.capture

import android.content.Context
import id.kotobacatch.i18n.tr

enum class CaptureMode(val fabLabel: String) {
    MANUAL("辞"),
    LIVE("LIVE"),
    VIDEO("VID");

    val title: String
        get() = when (this) {
            MANUAL -> "Manual"
            LIVE -> "Live"
            VIDEO -> "Video"
        }
}

/** Batas OCR: jeda minimum antar pemindaian. */
enum class ScanRate(val minIntervalMs: Long) {
    SAVER(2000L),
    NORMAL(1000L),
    FAST(500L);

    val title: String
        get() = when (this) {
            SAVER -> tr("Saver (1x / 2 s)", "Hemat (1x / 2 dtk)")
            NORMAL -> tr("Normal (1x / s)", "Normal (1x / dtk)")
            FAST -> tr("Fast (2x / s)", "Cepat (2x / dtk)")
        }
}

/** Bagian layar yang dipindai di mode Video. */
enum class VideoArea {
    AUTO, TOP, MIDDLE, BOTTOM;

    val title: String
        get() = when (this) {
            AUTO -> tr("Auto", "Otomatis")
            TOP -> tr("Top", "Atas")
            MIDDLE -> tr("Middle", "Tengah")
            BOTTOM -> tr("Bottom", "Bawah")
        }
}

class CapturePrefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("capture_prefs", Context.MODE_PRIVATE)

    var mode: CaptureMode
        get() = CaptureMode.values().firstOrNull { it.name == sp.getString("mode", null) }
            ?: CaptureMode.MANUAL
        set(value) { sp.edit().putString("mode", value.name).apply() }

    var rate: ScanRate
        get() = ScanRate.values().firstOrNull { it.name == sp.getString("rate", null) }
            ?: ScanRate.NORMAL
        set(value) { sp.edit().putString("rate", value.name).apply() }

    var videoArea: VideoArea
        get() = VideoArea.values().firstOrNull { it.name == sp.getString("video_area", null) }
            ?: VideoArea.AUTO
        set(value) { sp.edit().putString("video_area", value.name).apply() }
}
