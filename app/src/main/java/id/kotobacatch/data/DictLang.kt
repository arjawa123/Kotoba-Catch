package id.kotobacatch.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.kotobacatch.i18n.Lang

/**
 * Bahasa kamus yang aktif: arti yang ditampilkan dan dicari. Kodenya "id" atau "en".
 * Kedua kamus boleh terpasang bersamaan; hanya baris bahasa aktif yang dipakai.
 */
object DictLang {
    const val ID = "id"
    const val EN = "en"

    private var sp: SharedPreferences? = null

    var active: String by mutableStateOf(ID)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences("dict_prefs", Context.MODE_PRIVATE)
        sp = prefs
        active = prefs.getString("active", null) ?: defaultLang()
    }

    fun set(lang: String) {
        sp?.edit()?.putString("active", lang)?.apply()
        active = lang
    }

    /** Pertama kali dibuka: ikut bahasa antarmuka (Indonesia jika UI Indonesia, selain itu English). */
    private fun defaultLang(): String = if (Lang.isIndonesian) ID else EN
}
