package id.kotobacatch.segmentation

import android.graphics.Rect
import id.kotobacatch.capture.ocr.OcrPage
import id.kotobacatch.data.DictRepository
import id.kotobacatch.data.Deinflector

/**
 * Satu kata hasil segmentasi yang ada di kamus, lengkap dengan kotak layarnya.
 * Untuk kata terkonjugasi, lemma berisi bentuk kamus (食べた -> 食べる) dan label
 * berisi jenis konjugasinya (lampau).
 */
data class Token(
    val surface: String,
    val box: Rect,
    val context: String,
    val lemma: String? = null,
    val label: String? = null
)

/**
 * Segmentasi longest-match terhadap kamus. Di setiap posisi dicoba potongan terpanjang dulu.
 * Untuk tiap potongan, cek dulu kata persis di kamus, lalu cek kandidat deinflection.
 */
class LongestMatchSegmenter(
    private val dict: DictRepository,
    private val maxLen: Int = 10
) {
    fun segment(page: OcrPage): List<Token> {
        val text = page.text
        val out = mutableListOf<Token>()
        var i = 0
        while (i < text.length) {
            if (!isJapanese(text[i])) {
                i++
                continue
            }
            var len = 0
            var lemma: String? = null
            var label: String? = null
            val maxHere = minOf(maxLen, text.length - i)
            for (l in maxHere downTo 1) {
                if ((i until i + l).any { !isJapanese(text[it]) }) continue
                val sub = text.substring(i, i + l)
                if (dict.hasEntry(sub)) {
                    len = l
                    break
                }
                if (l >= 2) {
                    val hit = Deinflector.candidates(sub).firstOrNull { dict.hasEntry(it.lemma) }
                    if (hit != null) {
                        len = l
                        lemma = hit.lemma
                        label = hit.label
                        break
                    }
                }
            }
            if (len == 0) {
                i++
                continue
            }
            val box = unionBox(page.charBoxes, i, i + len)
            if (box != null) {
                out.add(Token(text.substring(i, i + len), box, lineAt(text, i), lemma, label))
            }
            i += len
        }
        return out
    }

    private fun unionBox(boxes: List<Rect?>, from: Int, to: Int): Rect? {
        var acc: Rect? = null
        for (k in from until to) {
            val b = boxes.getOrNull(k) ?: continue
            val a = acc
            acc = if (a == null) Rect(b) else {
                a.union(b)
                a
            }
        }
        return acc
    }

    private fun lineAt(text: String, pos: Int): String {
        val start = text.lastIndexOf('\n', pos - 1).let { if (it < 0) 0 else it + 1 }
        val end = text.indexOf('\n', pos).let { if (it < 0) text.length else it }
        return text.substring(start, end)
    }

    private fun isJapanese(c: Char): Boolean {
        val code = c.code
        return code in 0x3040..0x30FF ||  // hiragana + katakana
            code in 0x3400..0x4DBF ||     // CJK ext A
            code in 0x4E00..0x9FFF ||     // kanji
            c == '々'
    }
}
