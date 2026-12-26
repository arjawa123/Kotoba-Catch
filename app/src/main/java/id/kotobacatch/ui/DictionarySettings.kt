package id.kotobacatch.ui

import id.kotobacatch.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.kotobacatch.data.DictImport
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bagian kamus di tab Setting. */
@Composable
fun DictionarySettings(db: KotobaDatabase) {
    val context = LocalContext.current
    val state by DictImport.state.collectAsState()
    val progress = state.progress
    val running = progress != null
    var count by remember { mutableStateOf<Long?>(null) }

    // Tidak menghitung saat impor berjalan karena database sedang dikunci transaksi
    LaunchedEffect(running) {
        if (!running) count = withContext(Dispatchers.IO) { DictRepository(db).count() }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) DictImport.start(context, db, uri)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("辞", tr("Dictionary", "Kamus"))

        if (progress != null) {
            Text(
                if (progress >= 1f) tr("Building search index...", "Membuat indeks pencarian...")
                else tr("Importing dictionary... ${(progress * 100).toInt()}%", "Mengimpor kamus... ${(progress * 100).toInt()}%"),
                style = MaterialTheme.typography.bodyMedium
            )
            if (progress >= 1f) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        } else {
            val n = count
            if (n == 0L) {
                InkButton(
                    text = tr("Pick the jmdict folder", "Pilih folder jmdict"),
                    onClick = { picker.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (n != null) {
                Text(
                    tr("Dictionary installed: $n rows", "Kamus terpasang: $n baris"),
                    style = MaterialTheme.typography.bodyMedium
                )
                InkButton(
                    text = tr("Re-import dictionary", "Impor ulang kamus"),
                    onClick = { picker.launch(null) },
                    modifier = Modifier.fillMaxWidth(),
                    style = InkStyle.SECONDARY
                )
            }
        }
    }
}
