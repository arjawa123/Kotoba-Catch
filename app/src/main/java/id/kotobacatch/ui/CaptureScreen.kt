package id.kotobacatch.ui

import id.kotobacatch.i18n.tr

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.capture.CaptureConsentActivity
import id.kotobacatch.capture.CaptureMode
import id.kotobacatch.capture.CapturePrefs
import id.kotobacatch.capture.ScanRate
import id.kotobacatch.capture.VideoArea
import id.kotobacatch.capture.service.CaptureService
import id.kotobacatch.share.ShareActivity
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel

/** Tab Capture: izin (bila belum lengkap), status sesi, mode, lalu teks dari clipboard. */
@Composable
fun CaptureScreen() {
    val context = LocalContext.current
    val running by CaptureBus.running.collectAsState()
    val status by CaptureBus.status.collectAsState()

    // Dihitung ulang setiap kali layar kembali ke foreground (setelah dari Settings)
    var refresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refresh++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val canOverlay = remember(refresh) { Settings.canDrawOverlays(context) }
    val canNotify = remember(refresh) { hasNotificationPermission(context) }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refresh++ }

    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hanya muncul bila ada izin yang belum diberikan
        if (!canOverlay || !canNotify) {
            PermissionCard(
                canOverlay = canOverlay,
                canNotify = canNotify,
                onRequestNotify = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }
            )
        }

        SessionCard(
            running = running,
            status = status,
            canOverlay = canOverlay
        )

        ModeCard()

        InkCard {
            SectionLabel("写", tr("From clipboard", "Dari clipboard"))
            Text(
                tr("Process the copied text the same way as Share.", "Proses teks yang sedang disalin lewat jalur yang sama dengan Share."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            InkButton(
                text = tr("Analyze clipboard text", "Analisis teks dari clipboard"),
                onClick = { analyzeClipboard(context) },
                modifier = Modifier.fillMaxWidth(),
                style = InkStyle.SECONDARY
            )
        }
    }
}

@Composable
private fun PermissionCard(
    canOverlay: Boolean,
    canNotify: Boolean,
    onRequestNotify: () -> Unit
) {
    val context = LocalContext.current
    InkCard {
        SectionLabel("許", tr("Permissions needed", "Perlu izin"))
        Text(
            tr("Overlay: ${if (canOverlay) "allowed" else "not allowed"}", "Overlay: ${if (canOverlay) "sudah diizinkan" else "belum diizinkan"}"),
            style = MaterialTheme.typography.bodyMedium
        )
        if (!canOverlay) {
            InkButton(
                text = tr("Open overlay settings", "Buka pengaturan overlay"),
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                style = InkStyle.SECONDARY
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Text(
                tr("Notifications: ${if (canNotify) "allowed" else "not allowed"}", "Notifikasi: ${if (canNotify) "sudah diizinkan" else "belum diizinkan"}"),
                style = MaterialTheme.typography.bodyMedium
            )
            if (!canNotify) {
                InkButton(
                    text = tr("Allow notifications", "Izinkan notifikasi"),
                    onClick = onRequestNotify,
                    modifier = Modifier.fillMaxWidth(),
                    style = InkStyle.SECONDARY
                )
            }
        }
    }
}

@Composable
private fun SessionCard(running: Boolean, status: String, canOverlay: Boolean) {
    val context = LocalContext.current
    InkCard(spacing = 12.dp) {
        SectionLabel("録", tr("Capture session", "Sesi capture"))
        Text(
            if (running) tr("● ACTIVE", "● AKTIF") else tr("○ STOPPED", "○ BERHENTI"),
            style = MaterialTheme.typography.titleLarge,
            color = if (running) MaterialTheme.colorScheme.secondary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (status.isNotBlank()) {
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (running) {
            InkButton(
                text = tr("Stop session", "Hentikan sesi"),
                onClick = {
                    context.startService(
                        Intent(context, CaptureService::class.java)
                            .setAction(CaptureService.ACTION_STOP)
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                style = InkStyle.DANGER
            )
        } else {
            InkButton(
                text = tr("Start session", "Mulai sesi"),
                onClick = {
                    context.startActivity(
                        Intent(context, CaptureConsentActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                enabled = canOverlay,
                modifier = Modifier.fillMaxWidth()
            )
            if (!canOverlay) {
                Text(
                    tr("Allow overlay first in the Permissions card.", "Izinkan overlay dulu di kartu Perlu izin."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun ModeCard() {
    val context = LocalContext.current
    val prefs = remember { CapturePrefs(context) }
    val running by CaptureBus.running.collectAsState()
    val busMode by CaptureBus.mode.collectAsState()
    var saved by remember { mutableStateOf(prefs.mode) }
    var rate by remember { mutableStateOf(prefs.rate) }
    var area by remember { mutableStateOf(prefs.videoArea) }
    // Saat sesi aktif, mode bisa diganti dari tombol melayang
    val mode = if (running) busMode else saved

    InkCard(spacing = 12.dp) {
        SectionLabel("態", "Mode")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CaptureMode.values().forEach { option ->
                InkOption(
                    label = option.title,
                    selected = option == mode,
                    onClick = {
                        prefs.mode = option
                        saved = option
                        CaptureBus.setMode(option)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            when (mode) {
                CaptureMode.MANUAL -> tr("Tap the button to capture the screen.", "Tap tombol untuk menangkap layar.")
                CaptureMode.LIVE -> tr("Tap the button to start or pause. Tap an underlined word to see its meaning.", "Tap tombol untuk mulai atau jeda. Tap kata bergaris untuk melihat arti.")
                CaptureMode.VIDEO -> tr("Tap the button to start or pause subtitle scanning. Tap a word to see its meaning.", "Tap tombol untuk mulai atau jeda pemindaian subtitle. Tap kata untuk melihat arti.")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (mode != CaptureMode.MANUAL) {
            Text(tr("OCR limit", "Batas OCR"), style = MaterialTheme.typography.titleSmall)
            Stacked(ScanRate.values().toList(), rate, { it.title }) {
                prefs.rate = it
                rate = it
            }
        }
        if (mode == CaptureMode.VIDEO) {
            Text("Area subtitle", style = MaterialTheme.typography.titleSmall)
            Stacked(VideoArea.values().toList(), area, { it.title }) {
                prefs.videoArea = it
                area = it
            }
        }
    }
}

/** Pilihan bertumpuk selebar kartu, dipakai untuk opsi yang labelnya panjang. */
@Composable
private fun <T> Stacked(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            InkOption(
                label = label(option),
                selected = option == selected,
                onClick = { onPick(option) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** Teks clipboard diproses lewat jalur yang sama dengan Share Sheet. */
private fun analyzeClipboard(context: Context) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)
    context.startActivity(
        Intent(context, ShareActivity::class.java)
            .setAction(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text?.toString().orEmpty())
    )
}

private fun hasNotificationPermission(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context, Manifest.permission.POST_NOTIFICATIONS
    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
}
