package id.kotobacatch.ui.result

import id.kotobacatch.i18n.tr

import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.segmentation.Token
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkIconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.KotobaTheme
import id.kotobacatch.ui.theme.rememberToast
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Menampilkan frame layar yang dibekukan secara layar penuh tanpa system bar,
 * supaya terasa seperti masih di aplikasi asli. Tap kata membuka popup kamus.
 */
class CaptureResultActivity : ComponentActivity() {

    private val db by lazy { KotobaDatabase(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        noTransition()
        hideSystemBars()
        setContent {
            KotobaTheme {
                ResultScreen(db = db, onClose = { finish() })
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Dialog izin atau keyboard bisa memunculkan lagi system bar
        if (hasFocus) hideSystemBars()
    }

    override fun finish() {
        super.finish()
        noTransition()
    }

    override fun onDestroy() {
        // Frame dilepas hanya saat activity benar-benar ditutup, bukan saat rotasi
        if (isFinishing) CaptureBus.clearResult()
        super.onDestroy()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = attrs
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    @Suppress("DEPRECATION")
    private fun noTransition() {
        overridePendingTransition(0, 0)
    }
}

@Composable
fun ResultScreen(db: KotobaDatabase, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val result by CaptureBus.result.collectAsState()
    val current = result

    if (current == null) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(tr("No capture result.", "Tidak ada hasil capture."))
        }
        return
    }

    var active by remember(current) { mutableStateOf<Int?>(null) }
    var selected by remember(current) { mutableStateOf<Set<Int>>(emptySet()) }
    var message by rememberToast()
    var busy by remember(current) { mutableStateOf(false) }
    var origin by remember(current) { mutableStateOf(Offset.Zero) }
    var frameSize by remember(current) { mutableStateOf(IntSize.Zero) }

    fun toggle(i: Int) {
        selected = if (i in selected) selected - i else selected + i
    }

    fun runBatch(action: suspend (List<Token>) -> String) {
        val chosen = selected.sorted().map { current.tokens[it] }
        scope.launch {
            busy = true
            message = action(chosen)
            selected = emptySet()
            busy = false
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val frameAspect = current.frame.width.toFloat() / current.frame.height
            val viewAspect = constraints.maxWidth.toFloat() / constraints.maxHeight
            // Capture layar pas satu layar; gambar/teks dari Share bisa beda rasio
            val fullScreen = abs(frameAspect - viewAspect) / viewAspect < 0.03f
            val frameModifier = Modifier
                .onGloballyPositioned { origin = it.positionInRoot() }
                .onSizeChanged { frameSize = it }

            Box(
                if (fullScreen) Modifier.fillMaxSize()
                else Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            ) {
                FrameWithBoxes(
                    modifier = if (fullScreen) {
                        frameModifier.fillMaxSize()
                    } else {
                        frameModifier.fillMaxWidth().aspectRatio(frameAspect)
                    },
                    frame = current.frame,
                    tokens = current.tokens,
                    selected = selected,
                    active = active,
                    onTap = { i ->
                        if (i != null && selected.isNotEmpty()) toggle(i) else active = i
                    },
                    onLongPress = { i ->
                        active = null
                        toggle(i)
                    }
                )
            }
        }

        if (active == null) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (selected.isNotEmpty()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 0.dp,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            InkButton(
                                text = "Queue (${selected.size})",
                                enabled = !busy,
                                onClick = { runBatch { queueWords(db, it) } }
                            )
                            InkButton(
                                text = "Anki (${selected.size})",
                                enabled = !busy,
                                style = InkStyle.SECONDARY,
                                onClick = { runBatch { sendWordsToAnki(context, db, it) } }
                            )
                            InkButton(
                                text = tr("Cancel", "Batal"),
                                style = InkStyle.GHOST,
                                onClick = { selected = emptySet() }
                            )
                        }
                    }
                } else {
                    InkIconButton(icon = Icons.Filled.Close, label = tr("Close", "Tutup"), onClick = onClose, style = InkStyle.SECONDARY)
                }
            }
        }

        active?.let { i ->
            val token = current.tokens[i]
            val sx = frameSize.width.toFloat() / current.frame.width
            val sy = frameSize.height.toFloat() / current.frame.height
            val anchor = Rect(
                origin.x + token.box.left * sx,
                origin.y + token.box.top * sy,
                origin.x + token.box.right * sx,
                origin.y + token.box.bottom * sy
            )
            WordPopup(db = db, token = token, anchor = anchor, onDismiss = { active = null })
        }
    }
}

@Composable
fun FrameWithBoxes(
    modifier: Modifier,
    frame: Bitmap,
    tokens: List<Token>,
    selected: Set<Int>,
    active: Int?,
    onTap: (Int?) -> Unit,
    onLongPress: (Int) -> Unit
) {
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    val image = remember(frame) { frame.asImageBitmap() }
    // Gesture detector tidak dibuat ulang, jadi callback harus selalu yang terbaru
    val tap by rememberUpdatedState(onTap)
    val longPress by rememberUpdatedState(onLongPress)

    Box(
        modifier
            .onSizeChanged { viewSize = it }
            .pointerInput(tokens, viewSize) {
                detectTapGestures(
                    onTap = { offset ->
                        if (viewSize.width > 0) tap(findHit(tokens, offset, viewSize, frame))
                    },
                    onLongPress = { offset ->
                        if (viewSize.width > 0) {
                            findHit(tokens, offset, viewSize, frame)?.let { longPress(it) }
                        }
                    }
                )
            }
    ) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds
        )
        Canvas(Modifier.fillMaxSize()) {
            val sx = size.width / frame.width
            val sy = size.height / frame.height
            tokens.forEachIndexed { i, t ->
                val topLeft = Offset(t.box.left * sx, t.box.top * sy)
                val boxSize = Size(t.box.width() * sx, t.box.height() * sy)
                when {
                    i in selected -> drawRect(Color(0x66B3302AL), topLeft, boxSize)
                    i == active -> drawRect(Color(0x55B3302AL), topLeft, boxSize)
                }
                // Garis tipis saja: di bawah kata mendatar, di kiri kolom tegak
                val vertical = boxSize.height > boxSize.width * 1.5f
                val start = if (vertical) topLeft else Offset(topLeft.x + 2f, topLeft.y + boxSize.height)
                val end = if (vertical) {
                    Offset(topLeft.x, topLeft.y + boxSize.height)
                } else {
                    Offset(topLeft.x + boxSize.width - 2f, topLeft.y + boxSize.height)
                }
                drawLine(Color(0xE6B3302AL), start, end, strokeWidth = 3f)
            }
        }
    }
}

/** Indeks token yang kotaknya memuat titik sentuh. Bila bertumpuk, pilih yang paling kecil. */
private fun findHit(tokens: List<Token>, offset: Offset, viewSize: IntSize, frame: Bitmap): Int? {
    val sx = viewSize.width.toFloat() / frame.width
    val sy = viewSize.height.toFloat() / frame.height
    return tokens.indices
        .filter { i ->
            val b = tokens[i].box
            offset.x >= b.left * sx && offset.x <= b.right * sx &&
                offset.y >= b.top * sy && offset.y <= b.bottom * sy
        }
        .minByOrNull { i -> tokens[i].box.width() * tokens[i].box.height() }
}
