package id.kotobacatch.data

import id.kotobacatch.i18n.tr

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray
import java.io.File

/**
 * Mengimpor format Yomitan (term_bank_*.json). Sumbernya folder yang dipilih user
 * atau file hasil unduhan. Impor hanya mengganti baris dengan bahasa yang sama.
 *
 * Susunan satu baris term_bank:
 * [0] expression, [1] reading, [2] definition tags, [3] rule ids,
 * [4] score, [5] glosses (array), [6] sequence, [7] term tags
 */
object JMdictImporter {

    const val SEP = "\u001F" // pemisah gloss di kolom glosses
    private val TERM_BANK = Regex("term_bank_\\d+\\.json")

    /** Impor dari folder yang dipilih user lewat SAF. */
    fun import(
        context: Context,
        helper: KotobaDatabase,
        treeUri: Uri,
        lang: String,
        onProgress: (Float) -> Unit = {}
    ): Int {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException(tr("Folder can't be opened", "Folder tidak bisa dibuka"))

        val files = root.listFiles()
            .filter { f -> f.name?.matches(TERM_BANK) == true }
            .sortedBy { f -> sortKey(f.name) }
        require(files.isNotEmpty()) {
            tr("No term_bank_*.json files in this folder", "Tidak ada file term_bank_*.json di folder ini")
        }

        val sources = files.map { f ->
            { context.contentResolver.openInputStream(f.uri)?.bufferedReader()?.use { it.readText() } ?: "[]" }
        }
        return importSources(helper, lang, sources, onProgress)
    }

    /** Impor dari file term_bank yang sudah diekstrak dari unduhan. */
    fun importFiles(
        helper: KotobaDatabase,
        lang: String,
        files: List<File>,
        onProgress: (Float) -> Unit = {}
    ): Int {
        val sources = files.sortedBy { sortKey(it.name) }.map { f -> { f.readText() } }
        return importSources(helper, lang, sources, onProgress)
    }

    private fun sortKey(name: String?): Int =
        name?.removePrefix("term_bank_")?.removeSuffix(".json")?.toIntOrNull() ?: 0

    private fun importSources(
        helper: KotobaDatabase,
        lang: String,
        sources: List<() -> String>,
        onProgress: (Float) -> Unit
    ): Int {
        val db = helper.writableDatabase
        val stmt = db.compileStatement(
            "INSERT INTO dict_entry " +
                "(sequence, term, reading, def_tags, rule_ids, popularity, glosses, term_tags, lang) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"
        )

        var total = 0
        db.beginTransaction()
        try {
            // Impor ulang hanya mengganti kamus bahasa ini, bahasa lain tetap utuh
            db.delete("dict_entry", "lang = ?", arrayOf(lang))

            for ((fileIndex, load) in sources.withIndex()) {
                onProgress(fileIndex.toFloat() / sources.size)
                val rows = JSONArray(load())

                for (r in 0 until rows.length()) {
                    if (r % 500 == 0) {
                        onProgress((fileIndex + r.toFloat() / rows.length()) / sources.size)
                    }
                    val row = rows.getJSONArray(r)
                    val term = row.getString(0)
                    val reading = row.optString(1).ifBlank { term }

                    val glossArr = row.optJSONArray(5) ?: continue
                    val glosses = mutableListOf<String>()
                    for (g in 0 until glossArr.length()) {
                        val s = glossArr.opt(g)
                        // Objek structured-content dilewati di versi starter ini
                        if (s is String) glosses.add(s)
                    }
                    if (glosses.isEmpty()) continue

                    stmt.clearBindings()
                    stmt.bindLong(1, row.optLong(6))
                    stmt.bindString(2, term)
                    stmt.bindString(3, reading)
                    stmt.bindString(4, row.optString(2))
                    stmt.bindString(5, row.optString(3))
                    stmt.bindLong(6, row.optLong(4))
                    stmt.bindString(7, glosses.joinToString(SEP))
                    stmt.bindString(8, row.optString(7))
                    stmt.bindString(9, lang)
                    stmt.executeInsert()
                    total++
                }
            }
            onProgress(1f)
            helper.rebuildGlossIndex(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
            stmt.close()
        }
        return total
    }
}
