package id.kotobacatch.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Database lokal. Memakai SQLiteOpenHelper langsung (tanpa Room/KSP)
 * karena annotation processing kadang bermasalah di CodeAssist.
 *
 * Versi 1: dict_entry, queue_item
 * Versi 2: anki_sent (catatan yang sudah pernah dikirim ke Anki, untuk dedupe)
 * Versi 3: dict_gloss_fts (indeks FTS4 untuk pencarian arti)
 * Versi 4: anki_sent.anki_note_id (id note di AnkiDroid, untuk cek catatan yang sudah dihapus)
 * Versi 5: dict_entry.lang (kamus Indonesia dan English bisa terpasang bersamaan)
 * Versi 6: indeks (lang, term) dan (lang, reading) supaya cek kata saat scanning tetap cepat
 */
class KotobaDatabase(context: Context) :
    SQLiteOpenHelper(context, "kotoba.db", null, 6) {

    override fun onCreate(db: SQLiteDatabase) {
        createDictionary(db)
        createQueue(db)
        createAnkiSent(db)
        createGlossIndex(db)
        createLangIndexes(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Kamus lama hanya berisi bahasa Indonesia, jadi semua barisnya diberi lang = 'id'
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE dict_entry ADD COLUMN lang TEXT NOT NULL DEFAULT 'id'")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_dict_lang ON dict_entry(lang)")
        }
        if (oldVersion < 2) createAnkiSent(db)
        // Versi 2-3 sudah punya anki_sent tanpa kolom id; versi di bawah 2 dibuat di atas dengan kolom ini
        if (oldVersion in 2..3) db.execSQL("ALTER TABLE anki_sent ADD COLUMN anki_note_id INTEGER")
        if (oldVersion < 3) {
            createGlossIndex(db)
            rebuildGlossIndex(db) // kamus yang sudah diimpor ikut terindeks
        }
        if (oldVersion < 6) createLangIndexes(db)
    }

    /**
     * Dipakai setiap cek kata saat segmentasi. Tanpa indeks gabungan, SQLite memilih indeks lang
     * saja dan memindai seluruh bahasa aktif untuk setiap cek.
     */
    private fun createLangIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dict_lang_term ON dict_entry(lang, term)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_dict_lang_reading ON dict_entry(lang, reading)")
    }

    /**
     * FTS4 dipakai karena tersedia di semua versi Android, sedangkan FTS5 tidak terjamin.
     * content="dict_entry": indeks saja, teks tidak disalin dua kali.
     */
    private fun createGlossIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE VIRTUAL TABLE dict_gloss_fts USING fts4(" +
                "content=\"dict_entry\", glosses, tokenize=unicode61)"
        )
    }

    /** Wajib dipanggil setiap kali isi dict_entry berubah. */
    fun rebuildGlossIndex(db: SQLiteDatabase) {
        db.execSQL("INSERT INTO dict_gloss_fts(dict_gloss_fts) VALUES('rebuild')")
    }

    private fun createDictionary(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE dict_entry (
                id         INTEGER PRIMARY KEY AUTOINCREMENT,
                sequence   INTEGER NOT NULL,
                term       TEXT NOT NULL COLLATE NOCASE,
                reading    TEXT NOT NULL COLLATE NOCASE,
                def_tags   TEXT NOT NULL DEFAULT '',
                rule_ids   TEXT NOT NULL DEFAULT '',
                popularity INTEGER NOT NULL DEFAULT 0,
                glosses    TEXT NOT NULL,
                term_tags  TEXT NOT NULL DEFAULT '',
                lang       TEXT NOT NULL DEFAULT 'id'
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_dict_term ON dict_entry(term)")
        db.execSQL("CREATE INDEX idx_dict_reading ON dict_entry(reading)")
        db.execSQL("CREATE INDEX idx_dict_seq ON dict_entry(sequence)")
        db.execSQL("CREATE INDEX idx_dict_lang ON dict_entry(lang)")
    }

    private fun createQueue(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE queue_item (
                id          INTEGER PRIMARY KEY AUTOINCREMENT,
                term        TEXT NOT NULL,
                reading     TEXT NOT NULL,
                meaning     TEXT NOT NULL DEFAULT '',
                context     TEXT NOT NULL DEFAULT '',
                source      TEXT NOT NULL DEFAULT '',
                status      TEXT NOT NULL,
                dedupe_hash TEXT NOT NULL,
                created_at  INTEGER NOT NULL
            )
            """.trimIndent()
        )
        // Deduplikasi: hanya item aktif yang dihitung, item yang sudah dikirim boleh ditangkap lagi.
        db.execSQL(
            "CREATE UNIQUE INDEX uq_queue_active ON queue_item(dedupe_hash) " +
                "WHERE status IN ('STAGED','READY','FAILED')"
        )
    }

    private fun createAnkiSent(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS anki_sent (" +
                "dedupe_hash TEXT PRIMARY KEY, " +
                "sent_at INTEGER NOT NULL, " +
                "anki_note_id INTEGER)"
        )
    }
}
