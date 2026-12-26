package id.kotobacatch.data

import id.kotobacatch.i18n.tr

import android.content.Context
import android.net.Uri
import id.kotobacatch.ui.theme.InkToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Status impor. progress = null berarti tidak ada impor yang berjalan. label menjelaskan tahapnya. */
data class ImportState(val progress: Float? = null, val message: String = "", val label: String = "")

/** Impor dan unduhan berjalan di scope sendiri, jadi tidak batal saat user pindah tab. */
object DictImport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ImportState())
    val state: StateFlow<ImportState> = _state.asStateFlow()

    /** Impor dari folder yang dipilih user, untuk bahasa tertentu. */
    fun startFolder(context: Context, db: KotobaDatabase, treeUri: Uri, lang: String) {
        launch(context) { app, report ->
            JMdictImporter.import(app, db, treeUri, lang) {
                report(tr("Importing dictionary...", "Mengimpor kamus..."), it)
            }
        }
    }

    /** Unduh kamus dari GitHub Release, lalu impor. Unduhan 0-30%, impor 30-100%. */
    fun startDownload(context: Context, db: KotobaDatabase, source: DictDownloader.Source) {
        launch(context) { app, report ->
            val zip = DictDownloader.download(app, source) {
                report(tr("Downloading dictionary...", "Mengunduh kamus..."), it * 0.3f)
            }
            val dir = File(app.cacheDir, "dict_${source.lang}")
            dir.deleteRecursively()
            try {
                val files = DictDownloader.extractTermBanks(zip, dir)
                zip.delete()
                JMdictImporter.importFiles(db, source.lang, files) {
                    report(tr("Importing dictionary...", "Mengimpor kamus..."), 0.3f + it * 0.7f)
                }
            } finally {
                dir.deleteRecursively()
                zip.delete()
            }
        }
    }

    private fun launch(
        context: Context,
        block: (Context, (String, Float) -> Unit) -> Int
    ) {
        if (_state.value.progress != null) return
        _state.value = ImportState(0f)
        val app = context.applicationContext
        scope.launch {
            _state.value = try {
                val n = block(app) { label, p -> _state.value = ImportState(p, label = label) }
                ImportState(message = tr("Import done: $n rows", "Impor selesai: $n baris"))
            } catch (e: Exception) {
                ImportState(message = tr("Import failed: ${e.message}", "Gagal impor: ${e.message}"))
            } catch (e: OutOfMemoryError) {
                ImportState(message = tr("Import failed: not enough memory", "Gagal impor: memori tidak cukup"))
            }
            InkToast.show(app, _state.value.message)
        }
    }
}
