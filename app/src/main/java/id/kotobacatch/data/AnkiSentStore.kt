package id.kotobacatch.data

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase

/**
 * Riwayat kiriman ke Anki: kunci (kanji+bacaan) dan id note di AnkiDroid.
 * Id note dipakai untuk cek apakah catatan itu masih ada; kalau sudah dihapus di Anki,
 * kata tersebut boleh dikirim lagi.
 */
class AnkiSentStore(private val helper: KotobaDatabase) {

    /** Id note dari kiriman terakhir. Null bila belum pernah dikirim, atau riwayat lama tanpa id. */
    fun sentNoteId(key: String): Long? =
        helper.readableDatabase
            .rawQuery("SELECT anki_note_id FROM anki_sent WHERE dedupe_hash = ? LIMIT 1", arrayOf(key))
            .use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null }

    fun markSent(entries: List<Pair<String, Long?>>) {
        if (entries.isEmpty()) return
        val db = helper.writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for ((key, noteId) in entries) {
                db.insertWithOnConflict(
                    "anki_sent",
                    null,
                    ContentValues().apply {
                        put("dedupe_hash", key)
                        put("sent_at", now)
                        put("anki_note_id", noteId)
                    },
                    SQLiteDatabase.CONFLICT_REPLACE
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
