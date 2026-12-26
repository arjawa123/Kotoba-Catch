package id.kotobacatch.data

import id.kotobacatch.i18n.tr

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONArray

/**
 * Mengimpor format Yomitan (term_bank_*.json) dari folder yang dipilih user.
 *
 * Susunan satu baris term_bank:
 * [0] expression, [1] reading, [2] definition tags, [3] rule ids,
 * [4] score, [5] glosses (array), [6] sequence, [7] term tags
 */
object JMdictImporter {

    const val SEP = "\u001F" // pemisah gloss di kolom glosses

    /** onProgress menerima 0..1. Nilai 1 berarti tinggal membuat indeks. */
    fun import(
        context: Context,
        helper: KotobaDatabase,
        treeUri: Uri,
        onProgress: (Float) -> Unit = {}
    ): Int {
        val root = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalArgumentException(tr("Folder can't be opened", "Folder tidak bisa dibuka"))

        val files = root.listFiles()
            .filter { f -> f.name?.matches(Regex("term_bank_\\d+\\.json")) == true }
            .sortedBy { f ->
                f.name?.removePrefix("term_bank_")?.removeSuffix(".json")?.toIntOrNull() ?: 0
            }
        require(files.isNotEmpty()) { tr("No term_bank_*.json files in this folder", "Tidak ada file term_bank_*.json di folder ini") }

        val db = helper.writableDatabase
        val stmt = db.compileStatement(
            "INSERT INTO dict_entry " +
                "(sequence, term, reading, def_tags, rule_ids, popularity, glosses, term_tags) " +
                "VALUES (?, ?, ?, ?, ?, ?, ?, ?)"
        )

        var total = 0
        db.beginTransaction()
        try {
            db.delete("dict_entry", null, null) // impor ulang menggantikan data lama

            for ((fileIndex, file) in files.withIndex()) {
                onProgress(fileIndex.toFloat() / files.size)
                val text = context.contentResolver.openInputStream(file.uri)
                    ?.bufferedReader()?.use { it.readText() } ?: continue
                val rows = JSONArray(text)

                for (r in 0 until rows.length()) {
                    if (r % 500 == 0) {
                        onProgress((fileIndex + r.toFloat() / rows.length()) / files.size)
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
