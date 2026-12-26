package id.kotobacatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.i18n.Lang
import id.kotobacatch.i18n.LangMode
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.SectionLabel
import id.kotobacatch.ui.theme.ThemeMode
import id.kotobacatch.ui.theme.ThemePrefs
import id.kotobacatch.ui.theme.ThemeState

/** Tab Setting, diurutkan dari yang paling sering diubah: tampilan, bahasa, kamus, lalu Anki. */
@Composable
fun SettingsScreen(db: KotobaDatabase) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        ThemeSection()
        LanguageSection()
        DictionarySettings(db)
        AnkiSection()
    }
}

@Composable
fun LanguageSection() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("語", tr("Language", "Bahasa"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LangMode.values().forEach { m ->
                InkOption(
                    label = when (m) {
                        LangMode.AUTO -> tr("Auto", "Otomatis")
                        LangMode.EN -> "English"
                        LangMode.ID -> "Indonesia"
                    },
                    selected = m == Lang.mode,
                    onClick = { Lang.set(m) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
fun ThemeSection() {
    val context = LocalContext.current
    val current = ThemeState.mode ?: ThemePrefs(context).mode

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("色", tr("Appearance", "Tampilan"))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.values().forEach { m ->
                InkOption(
                    label = m.title,
                    selected = m == current,
                    onClick = { ThemeState.set(context, m) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Text(
            tr(
                "Changes apply right away. The floating button updates when you restart the capture session.",
                "Perubahan langsung terlihat di seluruh aplikasi. Ikon FAB baru ikut berubah saat sesi capture dimulai ulang."
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        InkCard {
            Text("食べる", style = MaterialTheme.typography.headlineSmall)
            Text(
                "たべる",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(tr("1. to eat", "1. makan"), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
