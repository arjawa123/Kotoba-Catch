package id.kotobacatch.data

import android.content.Context

/** Preferensi Anki: deck, note type, dan mapping field per note type. */
class AnkiSettings(context: Context) {

    private val prefs = context.getSharedPreferences("anki_settings", Context.MODE_PRIVATE)

    var deckId: Long
        get() = prefs.getLong(KEY_DECK, -1L)
        set(value) {
            prefs.edit().putLong(KEY_DECK, value).apply()
        }

    var modelId: Long
        get() = prefs.getLong(KEY_MODEL, -1L)
        set(value) {
            prefs.edit().putLong(KEY_MODEL, value).apply()
        }

    fun isConfigured(): Boolean = deckId >= 0 && modelId >= 0

    /** Mapping nama field -> sumber data (lihat AnkiField). Kosong berarti tebakan dari nama field. */
    fun getMapping(modelId: Long): Map<String, String> {
        val raw = prefs.getString("map_$modelId", null) ?: return emptyMap()
        return raw.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()
    }

    fun setMapping(modelId: Long, mapping: Map<String, String>) {
        val raw = mapping.entries.joinToString(";") { "${it.key}=${it.value}" }
        prefs.edit().putString("map_$modelId", raw).apply()
    }

    companion object {
        private const val KEY_DECK = "deck"
        private const val KEY_MODEL = "model"
    }
}
