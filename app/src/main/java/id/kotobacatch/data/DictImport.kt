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

/** Status impor. progress = null berarti tidak ada impor yang berjalan. */
data class ImportState(val progress: Float? = null, val message: String = "")

/** Impor berjalan di scope sendiri, jadi tidak batal saat user pindah tab. */
object DictImport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(ImportState())
    val state: StateFlow<ImportState> = _state.asStateFlow()

    fun start(context: Context, db: KotobaDatabase, treeUri: Uri) {
        if (_state.value.progress != null) return
        _state.value = ImportState(0f)
        val app = context.applicationContext
        scope.launch {
            _state.value = try {
                val n = JMdictImporter.import(app, db, treeUri) { _state.value = ImportState(it) }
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
