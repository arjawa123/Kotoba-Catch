package id.kotobacatch.capture.ocr

import android.graphics.Rect
import com.google.mlkit.vision.text.Text

/**
 * Merapikan hasil ML Kit sebelum segmentasi: membuang baris furigana
 * dan mengurutkan baris di dalam satu blok (kolom tegak dibaca dari kanan).
 */
object OcrLayout {

    /** Furigana dianggap lebih tipis dari rasio ini dibanding baris induknya. */
    private const val FURIGANA_RATIO = 0.65f

    fun arrange(blocks: List<Text.TextBlock>): List<Text.Line> {
        val all = blocks.flatMap { it.lines }
        return blocks.flatMap { block ->
            val lines = block.lines.filterNot { isFurigana(it, all) }
            val vertical = lines.count { isVertical(it) } * 2 > lines.size
            if (vertical) {
                lines.sortedByDescending { it.boundingBox?.centerX() ?: 0 }
            } else {
                lines.sortedBy { it.boundingBox?.top ?: 0 }
            }
        }
    }

    private fun isVertical(line: Text.Line): Boolean {
        val b = line.boundingBox ?: return false
        return line.text.length > 1 && b.height() > b.width() * 3 / 2
    }

    /**
     * Furigana: seluruhnya kana, jauh lebih tipis, dan menempel pada baris berkanji,
     * yaitu di atasnya (teks mendatar) atau di kanannya (teks tegak).
     */
    private fun isFurigana(line: Text.Line, all: List<Text.Line>): Boolean {
        val small = line.boundingBox ?: return false
        if (!line.text.all { isKana(it) || it.isWhitespace() }) return false
        return all.any { other ->
            val base = other.boundingBox
            base != null && other.text.any { isKanji(it) } &&
                (above(small, base) || rightOf(small, base))
        }
    }

    private fun above(small: Rect, base: Rect): Boolean =
        small.height() < base.height() * FURIGANA_RATIO &&
            small.centerY() < base.top + base.height() / 4 &&
            base.top - small.bottom < base.height() / 2 &&
            small.centerX() in base.left..base.right

    private fun rightOf(small: Rect, base: Rect): Boolean =
        base.height() > base.width() &&
            small.width() < base.width() * FURIGANA_RATIO &&
            small.centerX() > base.right - base.width() / 4 &&
            small.left - base.right < base.width() / 2 &&
            small.centerY() in base.top..base.bottom

    private fun isKana(c: Char): Boolean = c.code in 0x3040..0x30FF

    private fun isKanji(c: Char): Boolean = c.code in 0x3400..0x9FFF
}
