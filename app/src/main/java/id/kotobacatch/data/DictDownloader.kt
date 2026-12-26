package id.kotobacatch.data

import android.content.Context
import id.kotobacatch.i18n.tr
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Mengunduh kamus dari GitHub Release lalu mengekstrak file term_bank_*.json. */
object DictDownloader {
    private const val RELEASE_BASE = "https://github.com/arjawa123/Kotoba-Catch/releases/download/v0.1.0/"
    private val TERM_BANK = Regex("term_bank_\\d+\\.json")

    class Source(val lang: String, val fileName: String)

    val INDONESIAN = Source(DictLang.ID, "jmdict_id.zip")
    val ENGLISH = Source(DictLang.EN, "jmdict_english.zip")

    /** Unduh ke cache aplikasi. onProgress menerima nilai 0..1. */
    fun download(context: Context, source: Source, onProgress: (Float) -> Unit): File {
        val target = File(context.cacheDir, source.fileName)
        val conn = URL(RELEASE_BASE + source.fileName).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            conn.connect()
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException(
                    tr("Download failed (HTTP ${conn.responseCode})", "Unduh gagal (HTTP ${conn.responseCode})")
                )
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        return target
    }

    /** Ekstrak term_bank_*.json dari zip ke folder tujuan, tanpa struktur folder di dalam zip. */
    fun extractTermBanks(zip: File, dest: File): List<File> {
        dest.mkdirs()
        val out = mutableListOf<File>()
        ZipInputStream(zip.inputStream().buffered()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/')
                if (!entry.isDirectory && TERM_BANK.matches(name)) {
                    val file = File(dest, name)
                    file.outputStream().use { zis.copyTo(it) }
                    out += file
                }
                entry = zis.nextEntry
            }
        }
        require(out.isNotEmpty()) { tr("No term_bank files in the download", "Tidak ada term_bank di file unduhan") }
        return out
    }
}
