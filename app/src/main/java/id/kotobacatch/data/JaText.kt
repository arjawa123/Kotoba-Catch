package id.kotobacatch.data

import java.text.Normalizer

object JaText {

    /** NFKC + trim. Menyamakan bentuk lebar/sempit (mis. ｶﾀｶﾅ menjadi カタカナ). */
    fun normalize(s: String): String =
        Normalizer.normalize(s.trim(), Normalizer.Form.NFKC)

    /** Mengubah katakana menjadi hiragana agar pencarian bacaan konsisten. */
    fun toHiragana(s: String): String = buildString(s.length) {
        for (c in s) {
            append(if (c in '\u30A1'..'\u30F6') c - 0x60 else c)
        }
    }
}
