package id.kotobacatch.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat

/** Satu catatan yang siap dikirim ke Anki. */
data class AnkiNote(
    val term: String,
    val reading: String,
    val meaning: String,
    val sentence: String,
    val source: String
)

/** Sumber data untuk satu field Anki. */
object AnkiField {
    const val KANJI = "KANJI"
    const val BACAAN = "BACAAN"
    const val ARTI = "ARTI"
    const val KALIMAT = "KALIMAT"
    const val SUMBER = "SUMBER"
    const val KOSONG = "KOSONG"
    val ALL = listOf(KANJI, BACAAN, ARTI, KALIMAT, SUMBER, KOSONG)

    fun value(key: String, note: AnkiNote): String = when (key) {
        KANJI -> note.term
        BACAAN -> note.reading
        ARTI -> note.meaning
        KALIMAT -> note.sentence
        SUMBER -> note.source
        else -> ""
    }

    /** Tebakan sumber dari nama field, dipakai bila user belum mengatur mapping. */
    fun guess(fieldName: String): String {
        val n = fieldName.lowercase()
        return when {
            "reading" in n || "bacaan" in n -> BACAAN
            "back" in n || "meaning" in n || "arti" in n -> ARTI
            "context" in n || "sentence" in n || "kalimat" in n -> KALIMAT
            "source" in n || "sumber" in n -> SUMBER
            else -> KANJI
        }
    }
}

/**
 * Integrasi AnkiDroid lewat ContentProvider (com.ichi2.anki.flashcards).
 * Deck dan note type diambil dari AnkiSettings.
 *
 * Catatan: belum diverifikasi di perangkat. Bagian yang paling perlu dicek ada di assignDeck().
 */
class AnkiRepository(private val context: Context) {

    data class Model(val id: Long, val name: String, val fields: List<String>)

    /** [ids] berisi id note per indeks yang berhasil, bila provider mengembalikannya. */
    data class BatchResult(val ok: List<Int>, val failed: Map<Int, String>, val ids: Map<Int, Long> = emptyMap())

    private class Target(
        val deckId: Long,
        val modelId: Long,
        val fieldNames: List<String>,
        val mapping: Map<String, String>
    )

    private val resolver: ContentResolver
        get() = context.contentResolver

    private val settings = AnkiSettings(context)

    fun isInstalled(): Boolean = try {
        context.packageManager.getPackageInfo(PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun listDecks(): List<Pair<Long, String>> {
        val out = mutableListOf<Pair<Long, String>>()
        resolver.query(DECKS, arrayOf("deck_id", "deck_name"), null, null, null)?.use { c ->
            while (c.moveToNext()) out.add(c.getLong(0) to c.getString(1).orEmpty())
        }
        return out
    }

    fun listModels(): List<Model> {
        val out = mutableListOf<Model>()
        resolver.query(MODELS, arrayOf("_id", "name", "field_names"), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                out.add(
                    Model(
                        id = c.getLong(0),
                        name = c.getString(1).orEmpty(),
                        fields = c.getString(2).orEmpty().split(FIELD_SEP)
                    )
                )
            }
        }
        return out
    }

    /** Mengirim satu catatan. Mengembalikan id note, atau null jika provider menolak. */
    fun addNote(note: AnkiNote): Long? = insert(target(), note)

    /** Mengirim banyak catatan dengan satu konfigurasi. Hasil per indeks catatan. */
    fun sendBatch(notes: List<AnkiNote>): BatchResult {
        val t = target()
        val ok = mutableListOf<Int>()
        val failed = mutableMapOf<Int, String>()
        val ids = mutableMapOf<Int, Long>()
        notes.forEachIndexed { i, note ->
            try {
                val id = insert(t, note)
                if (id != null) {
                    ok.add(i)
                    ids[i] = id
                } else {
                    failed[i] = "provider menolak catatan"
                }
            } catch (e: Exception) {
                failed[i] = e.message ?: e.javaClass.simpleName
            }
        }
        return BatchResult(ok, failed, ids)
    }

    /** Hasil kirim dengan dedupe. Indeks mengacu ke daftar catatan asal. */
    data class SendReport(val okIndices: List<Int>, val skipped: List<Int>, val failed: Map<Int, String>)

    /**
     * Kirim dengan dedupe: catatan yang masih ada di Anki, atau duplikat di dalam batch
     * yang sama, dilewati. Catatan yang sudah dihapus di Anki bisa dikirim lagi.
     */
    fun sendUnique(db: KotobaDatabase, notes: List<AnkiNote>): SendReport {
        val store = AnkiSentStore(db)
        val todo = mutableListOf<Int>()
        val skipped = mutableListOf<Int>()
        val seen = mutableSetOf<String>()
        notes.forEachIndexed { i, note ->
            val key = dedupeKey(note)
            // Dilewati hanya bila catatan dari kiriman sebelumnya masih ada di Anki.
            // Catatan yang sudah dihapus di Anki dikirim ulang.
            val stillInAnki = store.sentNoteId(key)?.let { isNoteAlive(it) } ?: false
            if (stillInAnki || key in seen) {
                skipped.add(i)
            } else {
                seen.add(key)
                todo.add(i)
            }
        }
        if (todo.isEmpty()) return SendReport(emptyList(), skipped, emptyMap())

        val batch = sendBatch(todo.map { notes[it] })
        val ok = batch.ok.map { todo[it] }
        store.markSent(batch.ok.map { k -> dedupeKey(notes[todo[k]]) to batch.ids[k] })
        return SendReport(ok, skipped, batch.failed.mapKeys { todo[it.key] })
    }

    /**
     * Cek apakah note masih ada di AnkiDroid. Bila pengecekan gagal, note dianggap tidak ada
     * supaya kata tidak tertahan selamanya (risikonya: kartu dobel bila Anki memang masih punya note itu).
     */
    private fun isNoteAlive(id: Long): Boolean = runCatching {
        resolver.query(ContentUris.withAppendedId(NOTES, id), arrayOf("_id"), null, null, null)
            ?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    private fun dedupeKey(note: AnkiNote): String =
        QueueRepository.dedupeHash(note.term, note.reading)

    private fun target(): Target {

        val deckId = settings.deckId
        require(deckId >= 0) { "Deck Anki belum dipilih di tab Anki" }
        val model = listModels().firstOrNull { it.id == settings.modelId }
            ?: error("Note type Anki belum dipilih di tab Anki")
        return Target(deckId, model.id, model.fields, settings.getMapping(model.id))
    }

    private fun insert(t: Target, note: AnkiNote): Long? {
        val fields = t.fieldNames.map { name ->
            AnkiField.value(t.mapping[name] ?: AnkiField.guess(name), note)
        }
        val values = ContentValues().apply {
            put("mid", t.modelId)
            put("flds", fields.joinToString(FIELD_SEP))
            put("tags", "kotobacatch")
        }
        val noteUri = resolver.insert(NOTES, values) ?: return null
        assignDeck(noteUri, t.deckId)
        return noteUri.lastPathSegment?.toLongOrNull()
    }

    /**
     * Memindahkan kartu note ke deck yang dipilih.
     * Asumsi: query pada noteUri/cards mengembalikan kolom "ord", dan kartu bisa di-update
     * lewat cards/{ord} dengan kolom "deck_id". Jika versi AnkiDroid berbeda, bagian ini
     * yang perlu disesuaikan.
     */
    private fun assignDeck(noteUri: Uri, deckId: Long) {
        val cardsUri = Uri.withAppendedPath(noteUri, "cards")
        val ords = mutableListOf<Int>()
        resolver.query(cardsUri, arrayOf("ord"), null, null, null)?.use { c ->
            while (c.moveToNext()) ords.add(c.getInt(0))
        }
        for (ord in ords) {
            val cv = ContentValues().apply { put("deck_id", deckId) }
            resolver.update(Uri.withAppendedPath(cardsUri, ord.toString()), cv, null, null)
        }
    }

    companion object {
        const val PACKAGE = "com.ichi2.anki"
        const val PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

        private const val AUTHORITY = "com.ichi2.anki.flashcards"
        private const val FIELD_SEP = "\u001f"
        private val NOTES: Uri = Uri.parse("content://$AUTHORITY/notes")
        private val MODELS: Uri = Uri.parse("content://$AUTHORITY/models")
        private val DECKS: Uri = Uri.parse("content://$AUTHORITY/decks")
    }
}
