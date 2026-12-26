package id.kotobacatch.i18n

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.kotobacatch.data.DictLang
import java.util.Locale

enum class LangMode { AUTO, EN, ID }

/**
 * Bahasa antarmuka. Disimpan sebagai state Compose, jadi layar langsung berubah saat diganti.
 * AUTO mengikuti bahasa HP: Indonesia bila HP berbahasa Indonesia, selain itu Inggris.
 */
object Lang {
    private var sp: SharedPreferences? = null

    var mode: LangMode by mutableStateOf(LangMode.AUTO)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("lang_prefs", Context.MODE_PRIVATE)
        sp = prefs
        mode = LangMode.values().firstOrNull { it.name == prefs.getString("mode", null) }
            ?: LangMode.AUTO
    }

    fun set(value: LangMode) {
        sp?.edit()?.putString("mode", value.name)?.apply()
        mode = value
    }

    val isIndonesian: Boolean
        get() = when (mode) {
            LangMode.ID -> true
            LangMode.EN -> false
            // Kode lama "in" masih dipakai Android untuk bahasa Indonesia
            LangMode.AUTO -> Locale.getDefault().language.let { it == "in" || it == "id" }
        }
}

/** Teks antarmuka dalam bahasa yang sedang dipakai. */
fun tr(en: String, id: String): String = if (Lang.isIndonesian) id else en

class KotobaApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        DictLang.init(this)
    }
}
