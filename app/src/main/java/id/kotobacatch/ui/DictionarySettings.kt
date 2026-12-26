package id.kotobacatch.ui

import id.kotobacatch.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import id.kotobacatch.data.DictDownloader
import id.kotobacatch.data.DictImport
import id.kotobacatch.data.DictLang
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bagian kamus di tab Setting dan di onboarding: pilih bahasa arti, unduh, atau impor dari folder. */
@Composable
fun DictionarySettings(db: KotobaDatabase) {
    val context = LocalContext.current
    val state by DictImport.state.collectAsState()
    val progress = state.progress
    val running = progress != null
    val active = DictLang.active
    var idCount by remember { mutableStateOf<Long?>(null) }
    var enCount by remember { mutableStateOf<Long?>(null) }
    var pickLang by remember { mutableStateOf(DictLang.ID) }

    // Tidak menghitung saat impor berjalan karena database sedang dikunci transaksi
    LaunchedEffect(running) {
        if (!running) {
            val repo = DictRepository(db)
            idCount = withContext(Dispatchers.IO) { repo.countFor(DictLang.ID) }
            enCount = withContext(Dispatchers.IO) { repo.countFor(DictLang.EN) }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) DictImport.startFolder(context, db, uri, pickLang)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("辞", tr("Dictionary", "Kamus"))

        if (progress != null) {
            Text(
                if (progress >= 1f) tr("Building search index...", "Membuat indeks pencarian...")
                else "${state.label} ${(progress * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium
            )
            if (progress >= 1f) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            }
        } else {
            Text(
                tr("Meanings language", "Bahasa arti"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkOption(
                    label = "Indonesia",
                    selected = active == DictLang.ID,
                    onClick = { DictLang.set(DictLang.ID) },
                    modifier = Modifier.weight(1f)
                )
                InkOption(
                    label = "English",
                    selected = active == DictLang.EN,
                    onClick = { DictLang.set(DictLang.EN) },
                    modifier = Modifier.weight(1f)
                )
            }

            DictRow(
                title = "Indonesia (JMdict)",
                count = idCount,
                onDownload = { DictImport.startDownload(context, db, DictDownloader.INDONESIAN) },
                onPick = { pickLang = DictLang.ID; picker.launch(null) }
            )
            DictRow(
                title = "English (JMdict)",
                count = enCount,
                onDownload = { DictImport.startDownload(context, db, DictDownloader.ENGLISH) },
                onPick = { pickLang = DictLang.EN; picker.launch(null) }
            )
        }
    }
}

/** Satu kamus: status terpasang, tombol unduh, dan tombol pilih folder manual. */
@Composable
private fun DictRow(
    title: String,
    count: Long?,
    onDownload: () -> Unit,
    onPick: () -> Unit
) {
    val installed = (count ?: 0L) > 0L
    InkCard(padding = 12.dp) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            when {
                count == null -> ""
                installed -> tr("Installed: $count rows", "Terpasang: $count baris")
                else -> tr("Not installed", "Belum terpasang")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkButton(
                text = if (installed) tr("Download again", "Unduh ulang") else tr("Download", "Unduh"),
                onClick = onDownload,
                style = if (installed) InkStyle.SECONDARY else InkStyle.PRIMARY,
                modifier = Modifier.weight(1f)
            )
            InkButton(
                text = tr("Pick folder", "Pilih folder"),
                onClick = onPick,
                style = InkStyle.GHOST,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
