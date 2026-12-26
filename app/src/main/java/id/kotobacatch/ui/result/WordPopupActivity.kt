package id.kotobacatch.ui.result

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.segmentation.Token
import id.kotobacatch.ui.theme.KotobaTheme

/**
 * Popup kamus mode Live/Video: activity transparan di atas aplikasi yang sedang dibuka,
 * memakai WordPopup yang sama dengan mode Manual.
 */
class WordPopupActivity : ComponentActivity() {

    // Satu koneksi database dipakai ulang, supaya popup tidak membukanya lagi setiap kali
    private val db: KotobaDatabase by lazy {
        shared ?: KotobaDatabase(applicationContext).also { shared = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        noTransition()
        val token = CaptureBus.popup.value
        if (token == null) {
            finish()
            return
        }
        setContent {
            KotobaTheme {
                PopupScreen(db = db, token = token, onClose = { finish() })
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // User pindah aplikasi: popup tidak perlu tertinggal
        if (!isChangingConfigurations) finish()
    }

    override fun finish() {
        CaptureBus.setPopup(null)
        super.finish()
        noTransition()
    }

    override fun onDestroy() {
        if (isFinishing) CaptureBus.setPopup(null)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    private fun noTransition() {
        overridePendingTransition(0, 0)
    }

    private companion object {
        var shared: KotobaDatabase? = null
    }
}

@Composable
private fun PopupScreen(db: KotobaDatabase, token: Token, onClose: () -> Unit) {
    val view = LocalView.current
    // Posisi konten di layar; kotak kata memakai koordinat layar
    var origin by remember { mutableStateOf<Offset?>(null) }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val at = IntArray(2)
                view.getLocationOnScreen(at)
                val inRoot = it.positionInRoot()
                origin = Offset(at[0] + inRoot.x, at[1] + inRoot.y)
            }
            .pointerInput(Unit) { detectTapGestures { onClose() } }
    ) {
        origin?.let { o ->
            val anchor = Rect(
                token.box.left - o.x,
                token.box.top - o.y,
                token.box.right - o.x,
                token.box.bottom - o.y
            )
            // Sorotan yang sama dengan kata aktif di mode Manual
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Color(0x55B3302AL), anchor.topLeft, anchor.size)
            }
            WordPopup(db = db, token = token, anchor = anchor, onDismiss = onClose)
        }
    }
}
