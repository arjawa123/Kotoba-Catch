package id.kotobacatch.capture

import id.kotobacatch.i18n.tr

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import id.kotobacatch.capture.service.CaptureService

/**
 * Activity transparan. Dialog consent MediaProjection hanya bisa dipanggil dari Activity,
 * jadi tombol "Mulai" di app membuka activity ini, lalu hasilnya diteruskan ke service.
 * Consent harus diminta setiap sesi.
 */
class CaptureConsentActivity : ComponentActivity() {

    private val consentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val intent = Intent(this, CaptureService::class.java)
                .setAction(CaptureService.ACTION_START)
                .putExtra(CaptureService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(CaptureService.EXTRA_DATA, result.data)
            startForegroundService(intent)
        } else {
            CaptureBus.setStatus(tr("Screen permission cancelled.", "Izin layar dibatalkan."))
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val manager = getSystemService(MediaProjectionManager::class.java)
        // Android 14+: config layar default membuat dialog hanya menawarkan "seluruh layar",
        // jadi pilihan "satu aplikasi" tidak muncul lagi. Di bawah itu, pakai intent biasa.
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        consentLauncher.launch(intent)
    }
}
