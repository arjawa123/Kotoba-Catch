package id.kotobacatch.ui.result

import id.kotobacatch.i18n.tr

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.kotobacatch.data.AnkiNote
import id.kotobacatch.data.AnkiRepository
import id.kotobacatch.data.AnkiSettings
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.DictWord
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.data.QueueRepository
import id.kotobacatch.segmentation.Token
import id.kotobacatch.ui.SpeakButton
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkIconButton
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.rememberToast
import id.kotobacatch.ui.theme.SectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_WORDS = 5

/**
 * Popup kamus ala Yomitan, menempel di dekat kata (anchor dalam piksel layar).
 * Isi (kata, arti) bisa digulir. Tombol Add to Queue dan Add to Anki selalu terlihat di bawah.
 */
@Composable
fun WordPopup(db: KotobaDatabase, token: Token, anchor: Rect, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dict = remember { DictRepository(db) }
    val queue = remember { QueueRepository(db) }
    val anki = remember { AnkiRepository(context) }
    val settings = remember { AnkiSettings(context) }

    var words by remember(token) { mutableStateOf<List<DictWord>>(emptyList()) }
    var loaded by remember(token) { mutableStateOf(false) }
    var chosen by remember(token) { mutableIntStateOf(0) }
    var checked by remember(token) { mutableStateOf<Set<Int>>(emptySet()) }
    var editTerm by remember(token) { mutableStateOf("") }
    var editReading by remember(token) { mutableStateOf("") }
    var message by rememberToast()
    var editing by remember(token) { mutableStateOf(false) }
    val scroll = remember(token) { ScrollState(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        message = if (granted) {
            tr("AnkiDroid permission granted. Tap Add to Anki again.", "Izin AnkiDroid diberikan. Tekan Add to Anki lagi.")
        } else {
            tr("AnkiDroid permission denied.", "Izin AnkiDroid ditolak.")
        }
    }

    fun choose(index: Int) {
        chosen = index
        val w = words.getOrNull(index)
        checked = w?.senses?.indices?.toSet() ?: emptySet()
        editTerm = w?.term.orEmpty()
        editReading = w?.reading.orEmpty()
    }

    LaunchedEffect(token) {
        words = withContext(Dispatchers.IO) { dict.lookup(token.lemma ?: token.surface).take(MAX_WORDS) }
        loaded = true
        choose(0)
    }

    BackHandler(onBack = onDismiss)

    PopupLayout(anchor) {
        if (!loaded) {
            PopupSkeleton(token.surface, onDismiss)
            return@PopupLayout
        }
        val word = words.getOrNull(chosen)
        val selectedSenses = word?.senses?.filterIndexed { i, _ -> i in checked }.orEmpty()
        val meaning = numbered(selectedSenses)
        val term = editTerm.trim()
        val reading = editReading.trim().ifBlank { term }
        val canAdd = selectedSenses.isNotEmpty() && term.isNotBlank()

        Column(
            Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Isi yang bisa digulir
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(scroll),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if (word != null) {
                            Text(
                                word.reading,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                word?.term ?: token.surface,
                                style = MaterialTheme.typography.headlineSmall
                            )
                            SpeakButton(
                                text = word?.reading ?: token.surface,
                                modifier = Modifier.padding(start = 8.dp)
                            )
                        }
                    }
                    if (word != null) {
                        InkIconButton(
                            icon = if (editing) Icons.Filled.Check else Icons.Filled.Edit,
                            label = if (editing) "Selesai mengubah" else "Ubah",
                            onClick = { editing = !editing },
                            style = InkStyle.GHOST
                        )
                    }
                    InkIconButton(icon = Icons.Filled.Close, label = tr("Close", "Tutup"), onClick = onDismiss, style = InkStyle.GHOST)
                }

                token.lemma?.let { lemma ->
                    Text(
                        "${token.surface} → $lemma" + (token.label?.let { " ($it)" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (loaded && words.isEmpty()) {
                    Text(tr("No match in the dictionary.", "Tidak ditemukan di kamus."), style = MaterialTheme.typography.bodyMedium)
                }

                if (words.size > 1) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        words.forEachIndexed { i, w ->
                            InkOption(
                                label = headerOf(w),
                                selected = i == chosen,
                                onClick = { choose(i) }
                            )
                        }
                    }
                }

                if (word != null) {
                    if (editing) {
                        OutlinedTextField(
                            value = editTerm,
                            onValueChange = { editTerm = it },
                            label = { Text(tr("Word / kanji", "Kanji / kata")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editReading,
                            onValueChange = { editReading = it },
                            label = { Text(tr("Reading", "Bacaan")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    SectionLabel("義", tr("Meanings · ${checked.size} of ${word.senses.size}", "Arti · ${checked.size} dari ${word.senses.size}"))

                    // Kosongkan dan Pilih semua ada di atas daftar supaya mudah dijangkau
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InkButton(
                            text = tr("Select all", "Pilih semua"),
                            onClick = { checked = word.senses.indices.toSet() },
                            enabled = checked.size < word.senses.size,
                            style = InkStyle.SECONDARY,
                            modifier = Modifier.weight(1f)
                        )
                        InkButton(
                            text = tr("Clear", "Kosongkan"),
                            onClick = { checked = emptySet() },
                            enabled = checked.isNotEmpty(),
                            style = InkStyle.SECONDARY,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    word.senses.forEachIndexed { i, sense ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = i in checked,
                                onCheckedChange = { v ->
                                    checked = if (v) checked + i else checked - i
                                }
                            )
                            Text(
                                "${i + 1}. $sense",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Bagian tetap di bawah: dua tombol aksi berukuran sama
            if (word != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InkButton(
                        text = "Add to Queue",
                        onClick = {
                            scope.launch {
                                val added = withContext(Dispatchers.IO) {
                                    queue.add(term, reading, meaning, token.context, "Capture")
                                }
                                message = if (added) tr("Added to queue.", "Ditambahkan ke queue.") else tr("Already in queue.", "Sudah ada di queue.")
                            }
                        },
                        enabled = canAdd,
                        modifier = Modifier.weight(1f)
                    )
                    InkButton(
                        text = "Add to Anki",
                        onClick = {
                            if (!anki.isInstalled()) {
                                message = tr("AnkiDroid is not installed.", "AnkiDroid belum terpasang.")
                            } else if (!settings.isConfigured()) {
                                message = tr("Set the deck and note type in the Settings tab first.", "Atur deck dan note type di tab Setting dulu.")
                            } else if (!anki.hasPermission()) {
                                permissionLauncher.launch(AnkiRepository.PERMISSION)
                            } else {
                                scope.launch {
                                    val note = AnkiNote(term, reading, meaning, token.context, "Capture")
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching { anki.sendUnique(db, listOf(note)) }
                                    }
                                    message = result.fold(
                                        onSuccess = { r ->
                                            when {
                                                r.skipped.isNotEmpty() -> tr("Already in Anki.", "Sudah ada di Anki.")
                                                r.okIndices.isNotEmpty() -> "Dikirim ke Anki."
                                                else -> tr("Anki failed: ${r.failed.values.firstOrNull()}", "Gagal Anki: ${r.failed.values.firstOrNull()}")
                                            }
                                        },
                                        onFailure = { e -> tr("Anki failed: ${e.message}", "Gagal Anki: ${e.message}") }
                                    )
                                }
                            }
                        },
                        enabled = canAdd,
                        style = InkStyle.SECONDARY,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/** Kerangka isi popup selama kamus dicari. Ukurannya sama dengan popup yang sudah terisi. */
@Composable
private fun PopupSkeleton(surface: String, onDismiss: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    val color = MaterialTheme.colorScheme.surfaceVariant

    @Composable
    fun bar(fraction: Float, height: Int) {
        Box(
            Modifier
                .fillMaxWidth(fraction)
                .height(height.dp)
                .alpha(alpha)
                .background(color, RoundedCornerShape(2.dp))
        )
    }

    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(surface, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            InkIconButton(icon = Icons.Filled.Close, label = tr("Close", "Tutup"), onClick = onDismiss, style = InkStyle.GHOST)
        }
        bar(0.4f, 14)
        bar(1f, 18)
        bar(0.85f, 18)
        bar(0.65f, 18)
        bar(0.7f, 40)
    }
}

/** Menaruh kotak di bawah kata, atau di atasnya bila ruang bawah tidak cukup. */
@Composable
private fun PopupLayout(anchor: Rect, content: @Composable () -> Unit) {
    Layout(
        modifier = Modifier.fillMaxSize().imePadding(),
        content = {
            // Kotak tajam, datar, berbingkai tinta tebal: tanpa bayangan
            Surface(
                shape = RectangleShape,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.outline),
                content = content
            )
        }
    ) { measurables, constraints ->
        val margin = 8.dp.roundToPx()
        val width = minOf(360.dp.roundToPx(), constraints.maxWidth - 2 * margin)
        val below = constraints.maxHeight - anchor.bottom.toInt() - 2 * margin
        val above = anchor.top.toInt() - 2 * margin
        val wanted = minOf(380.dp.roundToPx(), constraints.maxHeight - 2 * margin)
        val height = minOf(wanted, maxOf(below, above, 200.dp.roundToPx()))
            .coerceAtLeast(0)
        // Tinggi tetap: popup tidak membesar saat isi kamus selesai dimuat
        val box = measurables.first().measure(Constraints(width, width, height, height))

        val x = (anchor.center.x.toInt() - box.width / 2)
            .coerceIn(margin, maxOf(margin, constraints.maxWidth - box.width - margin))
        val preferred = when {
            box.height <= below -> anchor.bottom.toInt() + margin
            box.height <= above -> anchor.top.toInt() - margin - box.height
            below >= above -> anchor.bottom.toInt() + margin
            else -> anchor.top.toInt() - margin - box.height
        }
        val y = preferred.coerceIn(margin, maxOf(margin, constraints.maxHeight - box.height - margin))

        layout(constraints.maxWidth, constraints.maxHeight) { box.place(x, y) }
    }
}

private fun headerOf(w: DictWord): String =
    if (w.reading != w.term) "${w.term}  【${w.reading}】" else w.term
