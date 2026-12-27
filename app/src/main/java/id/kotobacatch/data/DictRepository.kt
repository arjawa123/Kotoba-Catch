package id.kotobacatch.data

class DictRepository(private val helper: KotobaDatabase) {

    /** Jumlah baris kamus untuk bahasa tertentu. */
    fun countFor(lang: String): Long =
        helper.readableDatabase.rawQuery(
            "SELECT COUNT(*) FROM dict_entry WHERE lang = ?",
            arrayOf(lang)
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else 0L }

    /** Jumlah baris kamus untuk bahasa yang sedang aktif. */
    fun count(): Long = countFor(DictLang.active)

    /**
     * Cek cepat apakah teks ada sebagai kanji atau kana di kamus (untuk segmentasi).
     * Dipanggil untuk setiap substring, jadi setiap cek harus memakai indeks (lang, term) atau (lang, reading).
     * Jangan digabung dengan OR di satu query: planner SQLite lalu memindai seluruh bahasa aktif.
     */
    fun hasEntry(text: String): Boolean {
        val lang = DictLang.active
        val hira = JaText.toHiragana(text)
        return existsFor("SELECT 1 FROM dict_entry WHERE lang = ? AND term = ? LIMIT 1", lang, text) ||
            existsFor("SELECT 1 FROM dict_entry WHERE lang = ? AND reading = ? LIMIT 1", lang, hira)
    }

    private fun existsFor(sql: String, lang: String, value: String): Boolean =
        helper.readableDatabase.rawQuery(sql, arrayOf(lang, value)).use { it.moveToFirst() }

    /**
     * Pencarian yang menerima tiga bentuk:
     * - kanji atau kana (mis. 行く, いく)
     * - romaji (mis. iku, konnichiha), dikonversi ke hiragana
     * - arti dalam bahasa kamus aktif (mis. pergi, go)
     *
     * Baris dengan sequence yang sama digabung menjadi satu kata, dan semua artinya dikumpulkan.
     */
    fun lookup(query: String, limit: Int = 40): List<DictWord> {
        val q = JaText.normalize(query)
        if (q.isEmpty()) return emptyList()

        // Urutan baris menentukan urutan hasil (grup pertama muncul paling atas)
        val rows = mutableListOf<DictEntry>()
        val digits = q.all { it.isDigit() }
        val latin = q.any { it.isLetter() && it.code < 128 }
        if (digits) {
            // Nomor indeks entri kamus, dicari langsung
            val number = q.toLongOrNull()
            if (number != null) rows += searchSequence(number)
        } else if (latin) {
            // Huruf latin: arti didahulukan, lalu romaji sebagai kana
            rows += searchGloss(q, limit * 10)
            val kana = RomajiConverter.toHiragana(q)
            if (kana.isNotEmpty() && kana != q) rows += searchRows(kana, limit * 10)
            rows += searchRows(q, limit * 10)
        } else {
            rows += searchRows(q, limit * 10)
        }

        val bySeq = LinkedHashMap<Long, MutableList<DictEntry>>()
        for (row in rows) {
            bySeq.getOrPut(row.sequence) { mutableListOf() }.add(row)
        }
        return bySeq.values.take(limit).map { group ->
            val first = group.first()
            DictWord(
                sequence = first.sequence,
                term = first.term,
                reading = first.reading,
                tags = group.map { it.tags }.filter { it.isNotBlank() }.distinct().joinToString(" "),
                popularity = group.maxOf { it.popularity },
                senses = group.flatMap { it.glosses }.map { it.trim() }
                    .filter { it.isNotEmpty() }.distinct()
            )
        }
    }

    private fun searchRows(query: String, limit: Int): List<DictEntry> {
        val q = JaText.normalize(query)
        if (q.isEmpty()) return emptyList()
        val hira = JaText.toHiragana(q)
        val exact = listOf(q, hira)

        val sql = """
            SELECT id, sequence, term, reading, def_tags, popularity, glosses
            FROM dict_entry
            WHERE lang = ? AND (term IN (?,?) OR reading IN (?,?) OR term LIKE ? OR reading LIKE ?)
            ORDER BY CASE WHEN term IN (?,?) OR reading IN (?,?) THEN 0 ELSE 1 END,
                     popularity DESC
            LIMIT ?
        """.trimIndent()

        val args = listOf(DictLang.active) + exact + exact + listOf("$q%", "$hira%") +
            exact + exact + listOf(limit.toString())
        return readRows(sql, args.toTypedArray())
    }

    /**
     * Pencarian arti lewat indeks FTS4. Cocok per kata, kata terakhir boleh berupa awalan
     * (mis. "makan" menemukan "makanan", tetapi "pergi" tidak menemukan "bepergian").
     */
    private fun searchGloss(query: String, limit: Int): List<DictEntry> {
        // Hanya huruf dan angka yang diteruskan, supaya sintaks MATCH tidak bisa rusak.
        val words = query.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        val match = "\"" + words.joinToString(" ") + "*\""
        val sql = """
            SELECT id, sequence, term, reading, def_tags, popularity, glosses
            FROM dict_entry
            WHERE lang = ? AND id IN (SELECT docid FROM dict_gloss_fts WHERE dict_gloss_fts MATCH ?)
            ORDER BY popularity DESC
            LIMIT ?
        """.trimIndent()
        return readRows(sql, arrayOf(DictLang.active, match, limit.toString()))
    }

    /** Nomor indeks (sequence JMdict) persis seperti yang tertulis di kartu kata. */
    private fun searchSequence(sequence: Long): List<DictEntry> {
        val sql = """
            SELECT id, sequence, term, reading, def_tags, popularity, glosses
            FROM dict_entry
            WHERE lang = ? AND sequence = ?
            ORDER BY popularity DESC
        """.trimIndent()
        return readRows(sql, arrayOf(DictLang.active, sequence.toString()))
    }

    private fun readRows(sql: String, args: Array<String>): List<DictEntry> {
        val result = mutableListOf<DictEntry>()
        helper.readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) {
                result.add(
                    DictEntry(
                        id = c.getLong(0),
                        sequence = c.getLong(1),
                        term = c.getString(2),
                        reading = c.getString(3),
                        tags = c.getString(4),
                        popularity = c.getInt(5),
                        glosses = c.getString(6).split(JMdictImporter.SEP)
                    )
                )
            }
        }
        return result
    }
}
