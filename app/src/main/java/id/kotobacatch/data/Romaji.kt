package id.kotobacatch.data

/** Konversi romaji (Hepburn sederhana) ke hiragana, untuk pencarian kamus. */
object RomajiConverter {

    private val table: Map<String, String> = mapOf(
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "sa" to "さ", "si" to "し", "shi" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "za" to "ざ", "zi" to "じ", "ji" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "ta" to "た", "ti" to "ち", "chi" to "ち", "tu" to "つ", "tsu" to "つ", "te" to "て", "to" to "と",
        "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を",
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
        "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ",
        "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ",
        "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ",
        "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
        "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
        "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
        "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
        "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ"
    )

    /**
     * Contoh: "ikimasu" -> "いきます", "konnichiha" -> "こんにちは", "kitte" -> "きって".
     * Huruf latin yang belum lengkap di ujung (mis. "ik") dibuang supaya pencarian prefix tetap jalan.
     */
    fun toHiragana(input: String): String {
        val s = input.lowercase().filter { !it.isWhitespace() }
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            // Sokuon: konsonan ganda menjadi っ, kecuali vokal dan 'n'
            if (i + 1 < s.length && c == s[i + 1] && c in 'a'..'z' && c !in "aiueon") {
                out.append('っ')
                i++
                continue
            }
            var matched = false
            for (len in 3 downTo 1) {
                if (i + len <= s.length) {
                    val kana = table[s.substring(i, i + len)]
                    if (kana != null) {
                        out.append(kana)
                        i += len
                        matched = true
                        break
                    }
                }
            }
            if (matched) continue
            if (c == 'n') {
                out.append('ん')
                i++
                continue
            }
            out.append(c)
            i++
        }
        return out.toString().trimEnd { it in 'a'..'z' }
    }
}
