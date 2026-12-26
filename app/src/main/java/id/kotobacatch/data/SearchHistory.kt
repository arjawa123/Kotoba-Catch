package id.kotobacatch.data

import android.content.Context

/** Riwayat pencarian kamus, terbaru di depan. */
class SearchHistory(context: Context) {
    private val prefs = context.getSharedPreferences("search_history", Context.MODE_PRIVATE)

    fun list(): List<String> =
        prefs.getString(KEY, "").orEmpty().split('\n').filter { it.isNotEmpty() }

    fun add(query: String): List<String> {
        val q = query.trim().replace('\n', ' ')
        if (q.isEmpty()) return list()
        val next = (listOf(q) + list().filter { it != q }).take(MAX)
        prefs.edit().putString(KEY, next.joinToString("\n")).apply()
        return next
    }

    fun clear() {
        prefs.edit().remove(KEY).apply()
    }

    private companion object {
        const val KEY = "queries"
        const val MAX = 10
    }
}
