package id.kotobacatch.ui.result

import id.kotobacatch.i18n.tr

import android.content.Context
import id.kotobacatch.data.AnkiNote
import id.kotobacatch.data.AnkiRepository
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.data.QueueRepository
import id.kotobacatch.segmentation.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Arti bernomor, dipakai di queue dan Anki. */
fun numbered(senses: List<String>): String =
    senses.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")

/** Batch Add to Queue. Mengembalikan ringkasan untuk ditampilkan. */
suspend fun queueWords(db: KotobaDatabase, tokens: List<Token>): String = withContext(Dispatchers.IO) {
    val dict = DictRepository(db)
    val queue = QueueRepository(db)
    var added = 0
    var duplicate = 0
    var missing = 0
    for (t in tokens) {
        val w = dict.lookup(t.lemma ?: t.surface).firstOrNull()
        if (w == null) {
            missing++
            continue
        }
        if (queue.add(w.term, w.reading, numbered(w.senses), t.context, "Capture")) {
            added++
        } else {
            duplicate++
        }
    }
    tr("Queue: $added added, $duplicate already there, $missing not in dictionary.", "Queue: $added ditambah, $duplicate sudah ada, $missing tidak ada di kamus.")
}

/** Batch Add to Anki dengan dedupe. Mengembalikan ringkasan untuk ditampilkan. */
suspend fun sendWordsToAnki(context: Context, db: KotobaDatabase, tokens: List<Token>): String =
    withContext(Dispatchers.IO) {
        val dict = DictRepository(db)
        val notes = tokens.mapNotNull { t ->
            dict.lookup(t.lemma ?: t.surface).firstOrNull()?.let { w ->
                AnkiNote(w.term, w.reading, numbered(w.senses), t.context, "Capture")
            }
        }
        if (notes.isEmpty()) {
            tr("No words were found in the dictionary.", "Tidak ada kata yang ditemukan di kamus.")
        } else {
            runCatching {
                val r = AnkiRepository(context).sendUnique(db, notes)
                val reason = r.failed.values.firstOrNull()?.let { " ($it)" }.orEmpty()
                tr("Anki: ${r.okIndices.size} sent, ${r.skipped.size} already in Anki, ${r.failed.size} failed$reason", "Anki: ${r.okIndices.size} terkirim, ${r.skipped.size} sudah ada di Anki, ${r.failed.size} gagal$reason")
            }.getOrElse { tr("Anki failed: ${it.message}", "Gagal Anki: ${it.message}") }
        }
    }

/** Satu kata dari hasil kamus ke Anki, dengan dedupe. */
suspend fun sendOneToAnki(
    context: Context,
    db: KotobaDatabase,
    term: String,
    reading: String,
    meaning: String,
    sentence: String
): String = withContext(Dispatchers.IO) {
    val anki = AnkiRepository(context)
    if (!anki.isInstalled()) {
        tr("AnkiDroid is not installed.", "AnkiDroid belum terpasang.")
    } else if (!anki.hasPermission()) {
        tr("Allow AnkiDroid access in the Settings tab first.", "Izinkan akses AnkiDroid di tab Setting dulu.")
    } else {
        runCatching {
            val r = anki.sendUnique(db, listOf(AnkiNote(term, reading, meaning, sentence, "Kamus")))
            when {
                r.skipped.isNotEmpty() -> tr("Already in Anki: $term", "Sudah ada di Anki: $term")
                r.okIndices.isNotEmpty() -> "Dikirim ke Anki: $term"
                else -> tr("Anki failed: ${r.failed.values.firstOrNull()}", "Gagal Anki: ${r.failed.values.firstOrNull()}")
            }
        }.getOrElse { tr("Anki failed: ${it.message}", "Gagal Anki: ${it.message}") }
    }
}
