package id.kotobacatch.capture.service

import id.kotobacatch.i18n.tr

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.pm.ServiceInfo
import android.content.Intent
import android.content.res.Configuration
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import id.kotobacatch.ui.result.WordPopupActivity
import id.kotobacatch.capture.CaptureMode
import id.kotobacatch.capture.CapturePrefs
import id.kotobacatch.capture.live.LiveScanner
import id.kotobacatch.capture.overlay.LiveOverlay
import id.kotobacatch.capture.overlay.ModeMenu
import id.kotobacatch.segmentation.Token
import id.kotobacatch.capture.CaptureBus
import id.kotobacatch.capture.CaptureResult
import id.kotobacatch.capture.frame.BlackFrameDetector
import id.kotobacatch.capture.frame.CaptureSession
import id.kotobacatch.capture.overlay.FabOverlay
import id.kotobacatch.capture.ocr.OcrEngine
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.segmentation.LongestMatchSegmenter
import id.kotobacatch.ui.result.CaptureResultActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lifecycle:
 * IDLE -> (ACTION_START + consent OK) -> RUNNING (FAB tampil)
 * RUNNING -> tap FAB -> capture layar penuh -> OCR -> segmentasi -> CaptureResultActivity
 * RUNNING -> ACTION_STOP / onStop dari sistem -> IDLE (semua resource dilepas)
 */
class CaptureService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val db by lazy { KotobaDatabase(applicationContext) }
    private val segmenter by lazy { LongestMatchSegmenter(DictRepository(db)) }

    private var projection: MediaProjection? = null
    private var session: CaptureSession? = null
    private var fab: FabOverlay? = null
    private var job: Job? = null
    private var modeJob: Job? = null
    private var liveJob: Job? = null
    private var liveOverlay: LiveOverlay? = null
    private var modeMenu: ModeMenu? = null
    private var popupJob: Job? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            // Dipanggil sistem, misalnya user menekan Stop di notifikasi
            stopCapture()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (intent != null) startSession(intent)
            ACTION_STOP -> stopCapture()
        }
        return START_NOT_STICKY
    }

    private fun startSession(intent: Intent) {
        // Urutan wajib (Android 14+): startForeground(type=mediaProjection) sebelum getMediaProjection
        startInForeground()

        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
        val data = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
        if (resultCode != Activity.RESULT_OK || data == null) {
            stopCapture()
            return
        }
        if (projection != null) return // sesi sudah berjalan

        val manager = getSystemService(MediaProjectionManager::class.java)
        val p: MediaProjection = manager.getMediaProjection(resultCode, data) ?: run {
            stopCapture()
            return
        }
        // Callback harus terdaftar sebelum createVirtualDisplay (wajib di Android 14+)
        p.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        projection = p
        session = CaptureSession(this, p)

        fab = FabOverlay(
            this,
            onTap = { onFabTap() },
            onDragClose = { stopCapture() },
            onLongPress = { showModeMenu() }
        ).also { it.show() }
        CaptureBus.setRunning(true)
        CaptureBus.setStatus(tr("Active. Tap the button to use it, long-press to change mode.", "Aktif. Tap tombol untuk memakai, tekan lama untuk ganti mode."))

        CaptureBus.setMode(CapturePrefs(this).mode)
        modeJob = scope.launch { CaptureBus.mode.collect { applyMode(it) } }
        // Popup ditutup: tampilkan lagi overlay dan tombol
        popupJob = scope.launch {
            CaptureBus.popup.collect { token ->
                if (token == null) {
                    liveOverlay?.setHidden(false)
                    fab?.setHidden(false)
                }
            }
        }
    }

    private fun showModeMenu() {
        val menu = modeMenu ?: ModeMenu(this) { mode ->
            CapturePrefs(this).mode = mode
            CaptureBus.setMode(mode)
        }.also { modeMenu = it }
        menu.show(CaptureBus.mode.value)
    }

    private fun onFabTap() {
        val mode = CaptureBus.mode.value
        when {
            mode == CaptureMode.MANUAL -> captureFullScreen()
            liveJob == null -> startScanning(mode)
            else -> pauseScanning(mode)
        }
    }

    /** Menghentikan pekerjaan mode lama. Live/Video mulai dalam keadaan jeda. */
    private fun applyMode(mode: CaptureMode) {
        if (session == null) return
        job?.cancel()
        pauseScanning(mode)
        liveOverlay?.remove()
        liveOverlay = null
        fab?.setHidden(false)
        if (mode != CaptureMode.MANUAL) {
            liveOverlay = LiveOverlay(this, onWordTap = { openPopup(it) }).also { it.show() }
        }
    }

    private fun startScanning(mode: CaptureMode) {
        val s = session ?: return
        val overlay = liveOverlay ?: return
        s.startStreaming()
        // Perubahan label tombol juga memicu frame baru untuk dipindai
        fab?.setState(mode, true)
        val scanner = LiveScanner(
            this, s, overlay, segmenter,
            fabBounds = { fab?.bounds() },
            isPaused = { CaptureBus.popup.value != null || modeMenu?.isShowing == true },
            onScanning = { fab?.setScanning(it) }
        )
        liveJob = scope.launch { scanner.run(mode) }
        CaptureBus.setStatus(tr("Scanning. Tap the button to pause.", "Memindai. Tap tombol untuk jeda."))
    }

    private fun pauseScanning(mode: CaptureMode) {
        liveJob?.cancel()
        liveJob = null
        session?.stopStreaming()
        liveOverlay?.clearWords()
        fab?.setState(mode, false)
        if (mode != CaptureMode.MANUAL) CaptureBus.setStatus(tr("Paused. Tap the button to start scanning.", "Dijeda. Tap tombol untuk mulai memindai."))
    }

    /** Popup yang sama dengan mode Manual, di atas aplikasi yang sedang dibuka. */
    private fun openPopup(token: Token) {
        CaptureBus.setPopup(token)
        // Buka popup dulu, baru bereskan overlay, supaya tap terasa langsung direspons
        startActivity(
            Intent(this, WordPopupActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        liveOverlay?.setHidden(true)
        fab?.setHidden(true)
    }

    private fun captureFullScreen() {
        if (session == null || job?.isActive == true) return
        fab?.setHidden(true)
        job = scope.launch { handleCapture() }
    }

    private suspend fun handleCapture() {
        CaptureBus.setStatus(tr("Capturing screen...", "Menangkap layar..."))
        try {
            // Beri waktu FAB hilang dari layar sebelum frame diambil
            delay(FAB_SETTLE_MS)
            val frame = withContext(Dispatchers.IO) { session?.grabFullFrame() }
            if (frame == null) {
                CaptureBus.setStatus(tr("Frame not ready yet, try again.", "Frame belum tersedia, coba lagi."))
                return
            }

            var handedOver = false
            try {
                if (BlackFrameDetector.isMostlyBlack(frame)) {
                    CaptureBus.setStatus(tr("Protected content (DRM/FLAG_SECURE). Can't be read.", "Konten terlindungi (DRM/FLAG_SECURE). Tidak bisa dibaca."))
                    return
                }
                // Frame sudah diambil, jadi tombol loading tidak ikut terbaca
                val tokens = try {
                    fab?.setHidden(false)
                    fab?.setScanning(true)
                    val page = OcrEngine.recognize(frame)
                    CaptureBus.setLastText(page.text)
                    withContext(Dispatchers.IO) { segmenter.segment(page) }
                } finally {
                    fab?.setScanning(false)
                }
                if (tokens.isEmpty()) {
                    CaptureBus.setStatus(tr("No kotoba matched the dictionary.", "Tidak ada kotoba yang cocok dengan kamus."))
                    return
                }

                // Ownership frame pindah ke CaptureBus, dilepas saat activity hasil ditutup
                CaptureBus.setResult(CaptureResult(frame, tokens))
                handedOver = true
                startActivity(
                    Intent(this, CaptureResultActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
                CaptureBus.setStatus(tr("${tokens.size} kotoba found.", "${tokens.size} kotoba ditemukan."))
            } finally {
                if (!handedOver) frame.recycle()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CaptureBus.setStatus(tr("Failed: ${e.message}", "Gagal: ${e.message}"))
        } finally {
            fab?.setHidden(false)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotasi: buat ulang VirtualDisplay dengan ukuran layar baru
        fab?.setHidden(false)
        session?.rebuild()
        // Manual tidak perlu diulang, supaya OCR yang sedang berjalan tidak dibatalkan
        val mode = CaptureBus.mode.value
        if (session != null && mode != CaptureMode.MANUAL) {
            val wasScanning = liveJob != null
            applyMode(mode)
            if (wasScanning) startScanning(mode)
            if (CaptureBus.popup.value != null) {
                liveOverlay?.setHidden(true)
                fab?.setHidden(true)
            }
        }
    }

    private fun stopCapture() {
        job?.cancel()
        job = null
        modeJob?.cancel()
        modeJob = null
        liveJob?.cancel()
        liveJob = null
        liveOverlay?.remove()
        liveOverlay = null
        modeMenu?.hide()
        modeMenu = null
        popupJob?.cancel()
        popupJob = null
        fab?.remove()
        fab = null
        session?.close()
        session = null

        val p = projection
        projection = null
        if (p != null) {
            try {
                p.unregisterCallback(projectionCallback)
            } catch (_: IllegalArgumentException) {
            }
            p.stop()
        }

        CaptureBus.setRunning(false)
        CaptureBus.setStatus(tr("Stopped.", "Dihentikan."))
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopCapture()
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Kotoba Catch", NotificationManager.IMPORTANCE_LOW)
            )
        }

        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, CaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle(tr("Kotoba Catch active", "Kotoba Catch aktif"))
            .setContentText(tr("Tap 拾 to capture kotoba from the screen.", "Tap 拾 untuk menangkap kotoba dari layar."))
            .setOngoing(true)
            .addAction(0, tr("Stop", "Hentikan"), stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "id.kotobacatch.capture.START"
        const val ACTION_STOP = "id.kotobacatch.capture.STOP"
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "data"

        private const val CHANNEL_ID = "capture"
        private const val NOTIF_ID = 1001
        private const val FAB_SETTLE_MS = 250L
    }
}
