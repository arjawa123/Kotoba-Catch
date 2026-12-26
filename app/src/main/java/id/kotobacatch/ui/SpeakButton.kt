package id.kotobacatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import id.kotobacatch.speech.JapaneseSpeaker

/** Tombol audio minimalis: segitiga putar. Membacakan [text] (bacaan kana) dalam bahasa Jepang. */
@Composable
fun SpeakButton(text: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val color = MaterialTheme.colorScheme.onSurface
    Canvas(
        modifier
            .size(32.dp)
            .clickable(onClickLabel = "Putar pengucapan", role = Role.Button) {
                JapaneseSpeaker.speak(context, text)
            }
    ) {
        val w = size.width
        val h = size.height
        val triangle = Path().apply {
            moveTo(w * 0.32f, h * 0.30f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.32f, h * 0.70f)
            close()
        }
        drawPath(triangle, color)
    }
}
