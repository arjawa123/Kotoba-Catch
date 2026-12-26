package id.kotobacatch.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.Hanko
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkStyle

/** Penanda bahwa panduan awal sudah diselesaikan atau dilewati. */
class OnboardingPrefs(context: Context) {
    private val sp = context.applicationContext
        .getSharedPreferences("onboarding", Context.MODE_PRIVATE)

    var done: Boolean
        get() = sp.getBoolean("done", false)
        set(value) { sp.edit().putBoolean("done", value).apply() }
}

private class Step(val glyph: String, val title: String, val intro: String)

private fun steps() = listOf(
    Step("辞", tr("Welcome", "Selamat datang"), tr(
        "Capture Japanese words from your screen, look them up, and save them to study. First, pick your language and look.",
        "Tangkap kata Jepang dari layar, cari artinya, lalu simpan untuk dihafal. Pilih dulu bahasa dan tampilan yang nyaman."
    )),
    Step("引", tr("Install the dictionary", "Pasang kamus"), tr(
        "Required to recognize words. Download a dictionary below, or pick a folder you already have on your phone. The import keeps running while you continue.",
        "Wajib agar kata bisa dikenali. Unduh kamus di bawah, atau pilih folder kamus yang sudah ada di HP. Impor tetap berjalan sambil kamu lanjut."
    )),
    Step("暗", tr("Connect Anki", "Hubungkan Anki"), tr(
        "Optional. Skip this if you don't use AnkiDroid; you can set it up later in Settings.",
        "Opsional. Lewati bila belum memakai AnkiDroid; bisa diatur nanti di tab Setting."
    )),
    Step("撮", tr("How to capture words", "Cara menangkap kata"), tr(
        "There are three ways. Pick the one that fits what you're reading.",
        "Ada tiga cara. Pilih yang paling pas dengan yang sedang kamu baca."
    )),
)

/** Panduan penggunaan pertama: tampilan, kamus, Anki, lalu cara pakai. */
@Composable
fun OnboardingScreen(db: KotobaDatabase, onDone: () -> Unit) {
    val steps = steps()
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = steps[index]
    val last = index == steps.lastIndex

    BackHandler(enabled = index > 0) { index-- }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.systemBars).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                tr("Step ${index + 1} of ${steps.size}", "Langkah ${index + 1} dari ${steps.size}"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            // key: tiap langkah mulai digulir dari atas
            key(index) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (index == 0) AppIcon(64.dp) else Hanko(step.glyph, size = 64.dp)
                    Text(step.title, style = MaterialTheme.typography.headlineMedium)
                    Text(step.intro, style = MaterialTheme.typography.bodyMedium)
                    when (index) {
                        0 -> {
                            LanguageSection()
                            ThemeSection()
                        }
                        1 -> DictionarySettings(db)
                        2 -> AnkiSection()
                        else -> HowTo()
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InkButton(
                    text = if (index == 0) tr("Skip", "Lewati") else tr("Back", "Kembali"),
                    onClick = { if (index == 0) onDone() else index-- },
                    style = InkStyle.GHOST,
                    modifier = Modifier.weight(1f)
                )
                InkButton(
                    text = if (last) tr("Start", "Mulai") else tr("Next", "Lanjut"),
                    onClick = { if (last) onDone() else index++ },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HowTo() {
    val ways = listOf(
        tr("Floating button", "Tombol melayang") to tr(
            "In the Capture tab, grant permission and start a session. Tap 辞 over another app, then tap an underlined word.",
            "Di tab Capture, beri izin lalu mulai sesi. Tap 辞 di aplikasi lain, lalu tap kata yang bergaris."
        ),
        tr("Share", "Bagikan") to tr(
            "From another app, share text or an image to Kotoba Catch.",
            "Dari aplikasi lain, bagikan teks atau gambar ke Kotoba Catch."
        ),
        "Clipboard" to tr(
            "Copy some text, open the Capture tab, then choose Analyze clipboard text.",
            "Salin teks, buka tab Capture, lalu pilih Analisis teks dari clipboard."
        ),
    )
    ways.forEach { (title, body) ->
        InkCard {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
