package id.kotobacatch.data

/** Hasil deinflection: bentuk kamus dan label bentuk konjugasi (bahasa Indonesia). */
data class Deinflection(val lemma: String, val label: String)

/**
 * Deinflection berbasis aturan untuk konjugasi umum:
 * - verba ichidan dan godan: sopan, negatif, lampau, te, kondisional (ば, たら, なければ),
 *   keinginan (たい), ajakan, perintah, potensial, pasif, dan kausatif
 * - bentuk gabungan: ~ている, ~てしまう, ~ておく, ~てください, yang dipecah ke bentuk te
 * - kata sifat-i termasuk bentuk sopan (~いです) dan negatif sopan
 * - する dan 来る
 *
 * Hasilnya hanya kandidat. Caller wajib mengecek setiap lemma ke kamus,
 * jadi aturan yang agak longgar akan tersaring di sana.
 */
object Deinflector {

    private class GodanRow(
        val u: Char,    // akhiran kamus, mis. く
        val i: Char,    // baris i, untuk bentuk sopan (き)
        val a: Char,    // baris a, untuk negatif, pasif, kausatif (か)
        val e: Char,    // baris e, untuk kondisional, perintah, potensial (け)
        val o: Char,    // baris o, untuk ajakan (こ)
        val te: String, // bentuk te (いて)
        val ta: String  // bentuk lampau (いた)
    )

    private val godan = listOf(
        GodanRow('う', 'い', 'わ', 'え', 'お', "って", "った"),
        GodanRow('く', 'き', 'か', 'け', 'こ', "いて", "いた"),
        GodanRow('ぐ', 'ぎ', 'が', 'げ', 'ご', "いで", "いだ"),
        GodanRow('す', 'し', 'さ', 'せ', 'そ', "して", "した"),
        GodanRow('つ', 'ち', 'た', 'て', 'と', "って", "った"),
        GodanRow('ぬ', 'に', 'な', 'ね', 'の', "んで", "んだ"),
        GodanRow('ぶ', 'び', 'ば', 'べ', 'ぼ', "んで", "んだ"),
        GodanRow('む', 'み', 'ま', 'め', 'も', "んで", "んだ"),
        GodanRow('る', 'り', 'ら', 'れ', 'ろ', "って", "った")
    )

    /** Bentuk gabungan: diganti ke bentuk te lalu dideinflect, labelnya dari aturan ini. */
    private val progressive = listOf(
        "ている" to "progresif",
        "ていた" to "progresif lampau",
        "ています" to "progresif sopan",
        "ていました" to "progresif sopan lampau",
        "ていません" to "progresif sopan negatif",
        "ていない" to "progresif negatif",
        "ていなかった" to "progresif negatif lampau",
        "てる" to "progresif (kasual)",
        "てた" to "progresif lampau (kasual)",
        "てます" to "progresif sopan",
        "てください" to "permintaan sopan",
        "てしまう" to "selesai (tanpa sengaja)",
        "てしまった" to "selesai (tanpa sengaja), lampau",
        "てしまいました" to "selesai (tanpa sengaja), sopan lampau",
        "ておく" to "dilakukan lebih dulu",
        "ておいた" to "dilakukan lebih dulu, lampau",
        "ておいて" to "dilakukan lebih dulu, bentuk te",
        "ておきます" to "dilakukan lebih dulu, sopan"
    )

    /** Ichidan: stem + akhiran, lemma = stem + る. */
    private val ichidan = listOf(
        "ませんでした" to "sopan negatif lampau",
        "ました" to "sopan lampau",
        "ません" to "sopan negatif",
        "ます" to "sopan",
        "ましょう" to "ajakan sopan",
        "なかった" to "negatif lampau",
        "ない" to "negatif",
        "なくて" to "negatif, bentuk te",
        "ないで" to "negatif, bentuk te",
        "なければ" to "negatif kondisional",
        "たい" to "keinginan",
        "たくない" to "keinginan negatif",
        "たかった" to "keinginan lampau",
        "たくて" to "keinginan, bentuk te",
        "た" to "lampau",
        "て" to "bentuk te",
        "たら" to "kondisional lampau",
        "ろ" to "perintah",
        "よう" to "ajakan",
        "れば" to "kondisional",
        "られる" to "pasif/potensial",
        "られない" to "pasif/potensial negatif",
        "られた" to "pasif/potensial lampau",
        "られます" to "pasif/potensial sopan",
        "られません" to "pasif/potensial sopan negatif",
        "られなかった" to "pasif/potensial negatif lampau",
        "れる" to "potensial (ら抜き)",
        "れない" to "potensial negatif (ら抜き)",
        "れた" to "potensial lampau (ら抜き)",
        "れます" to "potensial sopan (ら抜き)",
        "させる" to "kausatif",
        "させない" to "kausatif negatif",
        "させた" to "kausatif lampau",
        "させます" to "kausatif sopan"
    )

    /** Godan bentuk sopan: stem berakhiran baris i. */
    private val godanPolite = listOf(
        "ませんでした" to "sopan negatif lampau",
        "ました" to "sopan lampau",
        "ません" to "sopan negatif",
        "ます" to "sopan",
        "ましょう" to "ajakan sopan",
        "たくない" to "keinginan negatif",
        "たかった" to "keinginan lampau",
        "たくて" to "keinginan, bentuk te",
        "たい" to "keinginan"
    )

    /** Godan negatif: stem berakhiran baris a. */
    private val godanNeg = listOf(
        "なかった" to "negatif lampau",
        "ない" to "negatif",
        "なくて" to "negatif, bentuk te",
        "ないで" to "negatif, bentuk te",
        "なければ" to "negatif kondisional"
    )

    /** Godan potensial: stem berakhiran baris e (書ける dari 書く). */
    private val godanPotential = listOf(
        "る" to "potensial",
        "ない" to "potensial negatif",
        "た" to "potensial lampau",
        "て" to "potensial, bentuk te",
        "ます" to "potensial sopan",
        "ません" to "potensial sopan negatif",
        "ました" to "potensial sopan lampau",
        "ませんでした" to "potensial sopan negatif lampau"
    )

    /** Godan pasif: stem berakhiran baris a (書かれる dari 書く). */
    private val godanPassive = listOf(
        "れる" to "pasif",
        "れない" to "pasif negatif",
        "れた" to "pasif lampau",
        "れます" to "pasif sopan",
        "れません" to "pasif sopan negatif"
    )

    /** Godan kausatif: stem berakhiran baris a (書かせる dari 書く). */
    private val godanCausative = listOf(
        "せる" to "kausatif",
        "せない" to "kausatif negatif",
        "せた" to "kausatif lampau",
        "せます" to "kausatif sopan",
        "せません" to "kausatif sopan negatif"
    )

    /** Kata sifat-i. Bentuk ~いです diproses terpisah. */
    private val iAdj = listOf(
        "くありませんでした" to "negatif sopan lampau",
        "くありません" to "negatif sopan",
        "くなかった" to "negatif lampau",
        "くないです" to "negatif sopan",
        "くない" to "negatif",
        "かったです" to "lampau sopan",
        "かった" to "lampau",
        "くて" to "bentuk te",
        "くても" to "konsesif (meskipun)",
        "ければ" to "kondisional",
        "かったら" to "kondisional lampau"
    )

    /** する. Awalan dipertahankan, misalnya 勉強します -> 勉強する. */
    private val suru = listOf(
        "しませんでした" to "sopan negatif lampau",
        "しました" to "sopan lampau",
        "しません" to "sopan negatif",
        "します" to "sopan",
        "しましょう" to "ajakan sopan",
        "しよう" to "ajakan",
        "しなかった" to "negatif lampau",
        "しない" to "negatif",
        "しなくて" to "negatif, bentuk te",
        "しないで" to "negatif, bentuk te",
        "しなければ" to "negatif kondisional",
        "した" to "lampau",
        "したら" to "kondisional lampau",
        "して" to "bentuk te",
        "しろ" to "perintah",
        "せよ" to "perintah",
        "される" to "pasif",
        "させる" to "kausatif",
        "させない" to "kausatif negatif",
        "させます" to "kausatif sopan"
    )

    /** 来る dengan kanji atau kana, setelah awalan 来 / き / こ. */
    private val kuru = mapOf(
        "ます" to "sopan",
        "ました" to "sopan lampau",
        "ません" to "sopan negatif",
        "ませんでした" to "sopan negatif lampau",
        "ましょう" to "ajakan sopan",
        "て" to "bentuk te",
        "た" to "lampau",
        "たら" to "kondisional lampau",
        "ない" to "negatif",
        "なかった" to "negatif lampau",
        "なくて" to "negatif, bentuk te",
        "よう" to "ajakan",
        "れば" to "kondisional",
        "られる" to "pasif/potensial"
    )

    fun candidates(surface: String): List<Deinflection> {
        val out = LinkedHashSet<Deinflection>()
        collect(surface, out)
        return out.toList()
    }

    private fun ends(s: String, suffix: String): Boolean =
        s.length > suffix.length && s.endsWith(suffix)

    /** Bentuk gabungan dulu, lalu aturan dasar untuk string yang sama. */
    private fun collect(s: String, out: MutableSet<Deinflection>) {
        for ((suffix, label) in progressive) {
            if (ends(s, suffix)) {
                val inner = LinkedHashSet<Deinflection>()
                // Bentuk gabungan selalu berakhir di て, jadi cukup satu tingkat
                plain(s.dropLast(suffix.length) + "て", inner)
                for (d in inner) out += Deinflection(d.lemma, label)
            }
        }
        plain(s, out)
    }

    private fun plain(s: String, out: MutableSet<Deinflection>) {
        for ((suffix, label) in ichidan) {
            if (ends(s, suffix)) {
                out += Deinflection(s.dropLast(suffix.length) + "る", label)
            }
        }

        for (row in godan) {
            for ((suffix, label) in godanPolite) {
                if (ends(s, suffix)) {
                    val stem = s.dropLast(suffix.length)
                    if (stem.last() == row.i) out += Deinflection(stem.dropLast(1) + row.u, label)
                }
            }
            for ((suffix, label) in godanNeg) {
                if (ends(s, suffix)) {
                    val stem = s.dropLast(suffix.length)
                    if (stem.last() == row.a) out += Deinflection(stem.dropLast(1) + row.u, label)
                }
            }
            for ((suffix, label) in godanPotential) {
                if (ends(s, suffix)) {
                    val stem = s.dropLast(suffix.length)
                    if (stem.last() == row.e) out += Deinflection(stem.dropLast(1) + row.u, label)
                }
            }
            for ((suffix, label) in godanPassive) {
                if (ends(s, suffix)) {
                    val stem = s.dropLast(suffix.length)
                    if (stem.last() == row.a) out += Deinflection(stem.dropLast(1) + row.u, label)
                }
            }
            for ((suffix, label) in godanCausative) {
                if (ends(s, suffix)) {
                    val stem = s.dropLast(suffix.length)
                    if (stem.last() == row.a) out += Deinflection(stem.dropLast(1) + row.u, label)
                }
            }

            // Ajakan: 書こう -> 書く
            if (ends(s, "う")) {
                val stem = s.dropLast(1)
                if (stem.last() == row.o) out += Deinflection(stem.dropLast(1) + row.u, "ajakan")
            }
            // Perintah: 書け -> 書く
            if (s.length > 1 && s.last() == row.e) {
                out += Deinflection(s.dropLast(1) + row.u, "perintah")
            }
            // Kondisional: 書けば -> 書く
            if (ends(s, "ば")) {
                val stem = s.dropLast(1)
                if (stem.last() == row.e) out += Deinflection(stem.dropLast(1) + row.u, "kondisional")
            }
            // Kondisional lampau: 書いたら -> 書く
            if (ends(s, row.ta + "ら")) {
                out += Deinflection(s.dropLast(row.ta.length + 1) + row.u, "kondisional lampau")
            }

            if (ends(s, row.te)) {
                out += Deinflection(s.dropLast(row.te.length) + row.u, "bentuk te")
            }
            if (ends(s, row.ta)) {
                out += Deinflection(s.dropLast(row.ta.length) + row.u, "lampau")
            }
        }

        // 行く punya bentuk te/lampau sendiri (行って, 行った)
        if (ends(s, "行って") || ends(s, "行った")) {
            val label = if (s.endsWith("行って")) "bentuk te" else "lampau"
            out += Deinflection("行く", label)
        }

        // Kata sifat sopan: おいしいです -> おいしい
        if (ends(s, "いです")) {
            out += Deinflection(s.dropLast(2), "sopan")
        }

        for ((suffix, label) in iAdj) {
            if (ends(s, suffix)) {
                out += Deinflection(s.dropLast(suffix.length) + "い", label)
            }
        }

        for ((suffix, label) in suru) {
            if (s.length >= suffix.length && s.endsWith(suffix)) {
                out += Deinflection(s.dropLast(suffix.length) + "する", label)
            }
        }

        for (prefix in listOf("来", "き", "こ")) {
            if (s.startsWith(prefix) && s.length > prefix.length) {
                kuru[s.substring(prefix.length)]?.let { out += Deinflection("来る", it) }
            }
        }
    }
}
