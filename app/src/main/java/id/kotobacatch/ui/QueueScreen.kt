package id.kotobacatch.ui

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.kotobacatch.data.AnkiNote
import id.kotobacatch.data.AnkiRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.data.QueueItem
import id.kotobacatch.data.QueueRepository
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkIconButton
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel
import id.kotobacatch.ui.theme.rememberToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Kunci internal filter "semua sumber". Hanya untuk logika, tidak pernah ditampilkan. */
private const val ALL_KEY = "__all__"

@Composable
fun QueueScreen(db: KotobaDatabase, active: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { QueueRepository(db) }

    var all by remember { mutableStateOf<List<QueueItem>>(emptyList()) }
    var reload by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf(ALL_KEY) }
    var message by rememberToast()
    var pendingClear by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<QueueItem?>(null) }

    var loaded by remember { mutableStateOf(false) }

    // Tab tetap hidup saat disembunyikan, jadi data dibaca ulang tiap kali tab dibuka
    LaunchedEffect(reload, active) {
        if (active) {
            all = withContext(Dispatchers.IO) { repo.list() }
            loaded = true
            if (all.none { it.source == filter }) filter = ALL_KEY
        }
    }

    val sources = listOf(ALL_KEY) + all.map { it.source }.filter { it.isNotBlank() }.distinct()
    val rows = if (filter == ALL_KEY) all else all.filter { it.source == filter }
    val staged = rows.filter { it.status == "STAGED" }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val snapshot = all
                message = withContext(Dispatchers.IO) {
                    runCatching {
                        writeCsv(context, uri, snapshot)
                        tr("CSV saved (${snapshot.size} rows).", "CSV tersimpan (${snapshot.size} baris).")
                    }.getOrElse { tr("Export failed: ${it.message}", "Gagal ekspor: ${it.message}") }
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Urutan dari atas: filter, lalu aksi untuk daftar yang sedang terlihat
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            sources.forEach { s ->
                InkOption(
                    label = if (s == ALL_KEY) tr("All", "Semua") else s,
                    selected = s == filter,
                    onClick = { filter = s }
                )
            }
        }

        InkButton(
            text = tr("Send ${staged.size} to Anki", "Kirim ${staged.size} ke Anki"),
            onClick = {
                scope.launch {
                    message = withContext(Dispatchers.IO) { sendQueueToAnki(context, db, repo, staged) }
                    reload++
                }
            },
            enabled = staged.isNotEmpty(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkButton(
                text = tr("Export CSV", "Ekspor CSV"),
                onClick = { csvLauncher.launch("kotoba-queue.csv") },
                enabled = all.isNotEmpty(),
                style = InkStyle.SECONDARY,
                modifier = Modifier.weight(1f)
            )
            InkButton(
                text = tr("Clear", "Kosongkan"),
                onClick = { pendingClear = true },
                enabled = all.isNotEmpty(),
                style = InkStyle.DANGER,
                modifier = Modifier.weight(1f)
            )
        }

        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                // Jangan tampilkan "kosong" sebelum database selesai dibaca
                if (loaded) EmptyQueue()
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(rows, key = { it.id }) { item ->
                    QueueRow(
                        item = item,
                        onSave = { text ->
                            scope.launch {
                                withContext(Dispatchers.IO) { repo.updateMeaning(item.id, text) }
                                message = tr("Meaning of \"${item.term}\" saved.", "Arti \"${item.term}\" disimpan.")
                                reload++
                            }
                        },
                        onAddAnki = {
                            scope.launch {
                                message = withContext(Dispatchers.IO) { sendQueueToAnki(context, db, repo, listOf(item)) }
                                reload++
                            }
                        },
                        onDelete = { pendingDelete = item }
                    )
                }
            }
        }
    }

    if (pendingClear) {
        AlertDialog(
            onDismissRequest = { pendingClear = false },
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(2.dp),
            tonalElevation = 0.dp,
            title = { Text(tr("Clear queue?", "Kosongkan queue?")) },
            text = {
                Text(
                    tr(
                        "${all.size} items will be deleted. This can't be undone.",
                        "${all.size} item akan dihapus. Tindakan ini tidak bisa dibatalkan."
                    )
                )
            },
            confirmButton = {
                InkButton(
                    text = tr("Yes, clear", "Ya, kosongkan"),
                    onClick = {
                        pendingClear = false
                        scope.launch {
                            withContext(Dispatchers.IO) { repo.clearAll() }
                            message = tr("Queue cleared.", "Queue dikosongkan.")
                            reload++
                        }
                    },
                    style = InkStyle.DANGER
                )
            },
            dismissButton = {
                InkButton(
                    text = tr("Cancel", "Batal"),
                    onClick = { pendingClear = false },
                    style = InkStyle.GHOST
                )
            }
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = MaterialTheme.colorScheme.background,
            shape = RoundedCornerShape(2.dp),
            tonalElevation = 0.dp,
            title = { Text(tr("Delete \"${item.term}\"?", "Hapus \"${item.term}\"?")) },
            text = { Text(tr("This item will be removed from the queue.", "Item ini akan dihapus dari queue.")) },
            confirmButton = {
                InkButton(
                    text = tr("Delete", "Hapus"),
                    onClick = {
                        pendingDelete = null
                        scope.launch {
                            withContext(Dispatchers.IO) { repo.delete(item.id) }
                            message = tr("\"${item.term}\" deleted.", "\"${item.term}\" dihapus.")
                            reload++
                        }
                    },
                    style = InkStyle.DANGER
                )
            },
            dismissButton = {
                InkButton(
                    text = tr("Cancel", "Batal"),
                    onClick = { pendingDelete = null },
                    style = InkStyle.GHOST
                )
            }
        )
    }
}

/** Kirim item STAGED ke Anki sebagai batch, dengan dedupe. Yang terkirim atau sudah pernah dikirim ditandai SENT. */
private fun sendQueueToAnki(
    context: Context,
    db: KotobaDatabase,
    repo: QueueRepository,
    staged: List<QueueItem>
): String {
    val anki = AnkiRepository(context)
    if (!anki.isInstalled()) return tr("AnkiDroid is not installed.", "AnkiDroid belum terpasang.")
    if (!anki.hasPermission()) {
        return tr("Allow AnkiDroid access in the Settings tab first.", "Izinkan akses AnkiDroid di tab Setting dulu.")
    }
    return runCatching {
        val notes = staged.map { AnkiNote(it.term, it.reading, it.meaning, it.context, it.source) }
        val r = anki.sendUnique(db, notes)
        repo.setStatus((r.okIndices + r.skipped).map { staged[it].id }, "SENT")
        tr(
            "Anki: ${r.okIndices.size} sent, ${r.skipped.size} already sent before, ${r.failed.size} failed.",
            "Anki: ${r.okIndices.size} terkirim, ${r.skipped.size} sudah pernah, ${r.failed.size} gagal."
        )
    }.getOrElse { tr("Anki failed: ${it.message}", "Gagal Anki: ${it.message}") }
}

private fun writeCsv(context: Context, uri: Uri, items: List<QueueItem>) {
    context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { w ->
        w.write("term,reading,meaning,context,source,status\n")
        for (item in items) {
            val line = listOf(item.term, item.reading, item.meaning, item.context, item.source, item.status)
                .joinToString(",") { csvCell(it) }
            w.write(line)
            w.write("\n")
        }
    }
}

private fun csvCell(v: String): String = "\"" + v.replace("\"", "\"\"") + "\""

private val EmptyFaces = listOf("(´・ω・`)", "( ˘ω˘ )zzz", "(=^･ω･^=)", "ヽ(・∀・)ﾉ", "(・_・;)")

@Composable
private fun EmptyQueue() {
    val face = remember { EmptyFaces.random() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            face,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Text(tr("The queue is empty", "Queue masih kosong"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Add words from the Dictionary or Capture tab.", "Tambahkan kata dari tab Kamus atau Capture."),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun QueueRow(
    item: QueueItem,
    onSave: (String) -> Unit,
    onAddAnki: () -> Unit,
    onDelete: () -> Unit
) {
    var meaning by remember(item.id) { mutableStateOf(item.meaning) }

    InkCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(item.term, style = MaterialTheme.typography.titleLarge)
            Text(
                "  【${item.reading}】",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
        val meta = listOfNotNull(
            item.source.takeIf { it.isNotBlank() }?.let { tr("Source: $it", "Sumber: $it") },
            tr("Status: ${item.status}", "Status: ${item.status}")
        ).joinToString("  ·  ")
        Text(
            meta,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = meaning,
            onValueChange = { meaning = it },
            label = { Text(tr("Meaning", "Arti")) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            InkIconButton(
                icon = Icons.Filled.Delete,
                label = tr("Delete", "Hapus"),
                onClick = onDelete,
                style = InkStyle.DANGER
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Simpan hanya muncul bila arti diubah dan belum disimpan
                val dirty = meaning.trim() != item.meaning
                if (dirty) {
                    InkButton(
                        text = tr("Save", "Simpan"),
                        onClick = { onSave(meaning.trim()) },
                        enabled = meaning.isNotBlank(),
                        style = InkStyle.SECONDARY
                    )
                }
                // Selalu aktif: dedupe di pengiriman yang menentukan apakah kartu perlu dibuat lagi
                InkButton(text = tr("Send to Anki", "Kirim ke Anki"), onClick = onAddAnki, style = InkStyle.PRIMARY)
            }
        }
    }
}
