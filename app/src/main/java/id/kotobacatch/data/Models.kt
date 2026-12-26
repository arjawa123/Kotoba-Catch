package id.kotobacatch.data

/** Satu baris mentah dari term_bank (satu varian tulisan/bacaan). */
data class DictEntry(
    val id: Long,
    val sequence: Long,
    val term: String,
    val reading: String,
    val tags: String,
    val popularity: Int,
    val glosses: List<String>
)

/**
 * Satu kata (ent_seq) dengan semua arti yang sudah digabung, seperti tampilan Yomitan.
 * senses = arti unik, urutan sama dengan urutan di kamus.
 */
data class DictWord(
    val sequence: Long,
    val term: String,
    val reading: String,
    val tags: String,
    val popularity: Int,
    val senses: List<String>
)

data class QueueItem(
    val id: Long,
    val term: String,
    val reading: String,
    val meaning: String,
    val context: String,
    val source: String,
    val status: String,
    val createdAt: Long
)
