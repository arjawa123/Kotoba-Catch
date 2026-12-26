package id.kotobacatch.capture

import android.graphics.Bitmap
import id.kotobacatch.segmentation.Token
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Frame layar yang sudah dibekukan beserta kata-kata yang terdeteksi di atasnya. */
data class CaptureResult(val frame: Bitmap, val tokens: List<Token>)

/**
 * Jembatan state dari CaptureService ke UI.
 * Service tidak punya UI Compose, jadi hasil dikirim lewat sini.
 */
object CaptureBus {
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _status = MutableStateFlow("")
    val status: StateFlow<String> = _status.asStateFlow()

    private val _lastText = MutableStateFlow("")
    val lastText: StateFlow<String> = _lastText.asStateFlow()

    private val _result = MutableStateFlow<CaptureResult?>(null)
    val result: StateFlow<CaptureResult?> = _result.asStateFlow()

    private val _mode = MutableStateFlow(CaptureMode.MANUAL)
    val mode: StateFlow<CaptureMode> = _mode.asStateFlow()

    fun setMode(value: CaptureMode) { _mode.value = value }

    /** Kata yang sedang dibuka di popup mode Live/Video. */
    private val _popup = MutableStateFlow<Token?>(null)
    val popup: StateFlow<Token?> = _popup.asStateFlow()

    fun setPopup(value: Token?) { _popup.value = value }
    fun setRunning(value: Boolean) { _running.value = value }
    fun setStatus(value: String) { _status.value = value }
    fun setLastText(value: String) { _lastText.value = value }

    /** Ownership frame berpindah ke bus. Dilepas oleh clearResult(). */
    fun setResult(value: CaptureResult) { _result.value = value }

    /** Dipanggil saat CaptureResultActivity ditutup. Frame dilepas di sini. */
    fun clearResult() {
        val old = _result.value
        _result.value = null
        if (old != null && !old.frame.isRecycled) old.frame.recycle()
    }
}
