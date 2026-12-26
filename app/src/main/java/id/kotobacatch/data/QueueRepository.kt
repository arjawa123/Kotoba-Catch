package id.kotobacatch.data

import android.content.ContentValues
import android.database.sqlite.SQLiteConstraintException
import java.security.MessageDigest

class QueueRepository(private val helper: KotobaDatabase) {

    /** Mengembalikan true jika ditambahkan, false jika sudah ada di queue (duplikat aktif). */
    fun add(term: String, reading: String, meaning: String, context: String, source: String): Boolean {
        val cv = ContentValues().apply {
            put("term", term)
            put("reading", reading)
            put("meaning", meaning)
            put("context", context)
            put("source", source)
            put("status", "STAGED")
            put("dedupe_hash", dedupeHash(term, reading))
            put("created_at", System.currentTimeMillis())
        }
        return try {
            helper.writableDatabase.insertOrThrow("queue_item", null, cv)
            true
        } catch (e: SQLiteConstraintException) {
            false
        }
    }

    fun list(): List<QueueItem> {
        val out = mutableListOf<QueueItem>()
        helper.readableDatabase.rawQuery(
            "SELECT id, term, reading, meaning, context, source, status, created_at " +
                "FROM queue_item ORDER BY created_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                out.add(
                    QueueItem(
                        id = c.getLong(0),
                        term = c.getString(1),
                        reading = c.getString(2),
                        meaning = c.getString(3),
                        context = c.getString(4),
                        source = c.getString(5),
                        status = c.getString(6),
                        createdAt = c.getLong(7)
                    )
                )
            }
        }
        return out
    }

    fun updateMeaning(id: Long, meaning: String) {
        val cv = ContentValues().apply { put("meaning", meaning) }
        helper.writableDatabase.update("queue_item", cv, "id = ?", arrayOf(id.toString()))
    }

    fun setStatus(ids: List<Long>, status: String) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                db.update("queue_item", ContentValues().apply { put("status", status) }, "id = ?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** Menghapus semua item queue. */
    fun clearAll() {
        helper.writableDatabase.delete("queue_item", null, null)
    }

    fun delete(id: Long) {
        helper.writableDatabase.delete("queue_item", "id = ?", arrayOf(id.toString()))
    }

    companion object {
        /** sha256(kanji normalisasi | bacaan hiragana). */
        fun dedupeHash(term: String, reading: String): String {
            val key = JaText.normalize(term) + "|" + JaText.toHiragana(JaText.normalize(reading))
            return MessageDigest.getInstance("SHA-256")
                .digest(key.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
    }
}
