package id.kotobacatch.ui

import id.kotobacatch.i18n.tr

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import id.kotobacatch.R
import id.kotobacatch.data.DictImport
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.DictWord
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.data.QueueRepository
import id.kotobacatch.data.SearchHistory
import id.kotobacatch.ui.result.numbered
import id.kotobacatch.ui.result.sendOneToAnki
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkIconButton
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel
import id.kotobacatch.ui.theme.rememberToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun DictionaryScreen(db: KotobaDatabase, active: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { DictRepository(db) }
    val queue = remember { QueueRepository(db) }

    var dictCount by remember { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<DictWord>>(emptyList()) }
    var status by rememberToast()
    val historyStore = remember { SearchHistory(context) }
    var history by remember { mutableStateOf(historyStore.list()) }
    val importState by DictImport.state.collectAsState()
    val importing = importState.progress != null
    var historyWords by remember { mutableStateOf<List<DictWord>>(emptyList()) }

    // Hasil teratas tiap riwayat; dimuat ulang juga setelah impor kamus
    LaunchedEffect(history, importing, active) {
        historyWords = withContext(Dispatchers.IO) {
            history.mapNotNull { repo.lookup(it).firstOrNull() }.distinctBy { it.sequence }
        }
    }

    // Kamus bisa diubah dari tab Setting, jadi jumlahnya dicek lagi saat tab dibuka
    LaunchedEffect(importing, active) {
        if (!importing) dictCount = withContext(Dispatchers.IO) { repo.count() }
    }

    LaunchedEffect(query) {
        delay(250)
        results = withContext(Dispatchers.IO) { repo.lookup(query) }
        // Disimpan setelah ketikan diam, agar potongan kata tidak ikut tercatat
        delay(1750)
        if (results.isNotEmpty()) history = historyStore.add(query)
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        SectionLabel("引", tr("Search", "Pencarian"))
        Text(
            when {
                importing -> tr("Dictionary importing...", "Kamus sedang diimpor...")
                dictCount == 0L -> tr("No dictionary yet. Import it in the Settings tab.", "Belum ada kamus. Impor di tab Setting.")
                else -> tr("JMdict dictionary: ${dictCount ?: "..."} rows", "Kamus JMdict: ${dictCount ?: "..."} baris")
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(tr("Words, kana, romaji, or meaning", "Kanji, kana, romaji, atau arti")) },
            singleLine = true,
            // Satu tombol saja: hapus bila ada teks, tempel bila kosong
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Filled.Clear, contentDescription = tr("Clear text", "Hapus teks"))
                    }
                } else {
                    IconButton(onClick = {
                        val pasted = clipboardText(context)
                        if (pasted.isEmpty()) status = tr("Clipboard is empty.", "Clipboard kosong.") else query = pasted
                    }) {
                        Icon(painterResource(R.drawable.ic_paste), contentDescription = "Tempel")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { history = historyStore.add(query) }),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
        )

        if (query.isBlank() && history.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionLabel("履", tr("Recent searches", "Pencarian terakhir"), Modifier.weight(1f))
                InkIconButton(
                    icon = Icons.Filled.Delete,
                    label = tr("Clear history", "Hapus riwayat"),
                    onClick = {
                        historyStore.clear()
                        history = emptyList()
                        status = tr("Search history cleared.", "Riwayat pencarian dihapus.")
                    },
                    style = InkStyle.DANGER
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Kolom kosong menampilkan riwayat sebagai kartu lengkap
            items(if (query.isBlank()) historyWords else results, key = { it.sequence }) { word ->
                WordCard(
                    word = word,
                    onAdd = { selectedSenses ->
                        scope.launch {
                            val added = withContext(Dispatchers.IO) {
                                queue.add(
                                    term = word.term,
                                    reading = word.reading,
                                    meaning = numbered(selectedSenses),
                                    context = "",
                                    source = "Manual"
                                )
                            }
                            status = if (added) {
                                tr("Added to queue: ${word.term} (${selectedSenses.size} meanings)", "Ditambahkan ke queue: ${word.term} (${selectedSenses.size} arti)")
                            } else {
                                tr("Already in queue: ${word.term}", "Sudah ada di queue: ${word.term}")
                            }
                        }
                    },
                    onAddAnki = { selectedSenses ->
                        scope.launch {
                            status = sendOneToAnki(
                                context = context,
                                db = db,
                                term = word.term,
                                reading = word.reading,
                                meaning = numbered(selectedSenses),
                                sentence = ""
                            )
                        }
                    }
                )
            }
        }
    }
}

private fun clipboardText(context: Context): String {
    val cm = context.getSystemService(ClipboardManager::class.java)
    val clip = cm.primaryClip?.takeIf { it.itemCount > 0 } ?: return ""
    return clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
        .replace('\n', ' ').trim()
}

@Composable
private fun WordCard(
    word: DictWord,
    onAdd: (List<String>) -> Unit,
    onAddAnki: (List<String>) -> Unit
) {
    // Semua arti dicentang secara default; user bisa menghapus centang arti yang tidak relevan.
    var checked by remember(word.sequence) { mutableStateOf(word.senses.map { true }) }

    InkCard(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(word.term, style = MaterialTheme.typography.titleLarge)
            SpeakButton(
                text = word.reading,
                modifier = Modifier.padding(start = 8.dp)
            )
            if (word.reading != word.term) {
                Text(
                    "  【${word.reading}】",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
        // Nomor indeks: bisa diketik di kolom pencarian untuk langsung membuka kata ini
        Text(
            "No. ${word.sequence}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (word.tags.isNotBlank()) {
            Text(
                word.tags,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant)
        )

        word.senses.forEachIndexed { i, sense ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = checked.getOrElse(i) { true },
                    onCheckedChange = { value ->
                        checked = checked.toMutableList().also { it[i] = value }
                    }
                )
                Text(
                    "${i + 1}.",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.width(22.dp)
                )
                Text(
                    sense,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val selected = word.senses.filterIndexed { i, _ -> checked.getOrElse(i) { true } }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tr("${selected.size} of ${word.senses.size} meanings", "${selected.size} dari ${word.senses.size} arti"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            InkIconButton(
                icon = Icons.Filled.Clear,
                label = tr("Uncheck all meanings", "Kosongkan centang arti"),
                onClick = { checked = word.senses.map { false } },
                enabled = selected.isNotEmpty(),
                style = InkStyle.SECONDARY
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkButton(
                text = "+ Queue (${selected.size})",
                onClick = { onAdd(selected) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.weight(1f)
            )
            InkButton(
                text = "+ Anki",
                onClick = { onAddAnki(selected) },
                enabled = selected.isNotEmpty(),
                style = InkStyle.SECONDARY,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
