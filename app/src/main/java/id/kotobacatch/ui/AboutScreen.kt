package id.kotobacatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.Hanko
import id.kotobacatch.ui.theme.InkCard
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.SectionLabel

private const val EDRDG_LICENCE = "https://www.edrdg.org/edrdg/licence.html"
private const val CC_BY_SA = "https://creativecommons.org/licenses/by-sa/4.0/"

@Composable
fun AboutScreen() {
    val uri = LocalUriHandler.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Hanko("辞", size = 56.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("Kotoba Catch", style = MaterialTheme.typography.titleLarge)
                Text(
                    tr("Capture Japanese vocabulary from your screen.", "Tangkap kosakata Jepang dari layar."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionLabel("権", tr("Dictionary license", "Lisensi kamus"))
        InkCard {
            Text(
                tr(
                    "JMdict dictionary data is the property of the Electronic Dictionary Research " +
                        "and Development Group (EDRDG) and is used under the group's license " +
                        "(Creative Commons Attribution-ShareAlike 4.0). The data is imported in " +
                        "Yomitan format and stored in the app's local database.",
                    "Data kamus JMdict adalah milik Electronic Dictionary Research and " +
                        "Development Group (EDRDG) dan digunakan sesuai lisensi grup tersebut " +
                        "(Creative Commons Attribution-ShareAlike 4.0). Data diimpor dalam format " +
                        "Yomitan dan disimpan di database lokal aplikasi."
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InkOption(
                label = tr("EDRDG license", "Lisensi EDRDG"),
                selected = false,
                onClick = { uri.openUri(EDRDG_LICENCE) },
                modifier = Modifier.weight(1f)
            )
            InkOption(
                label = "CC BY-SA 4.0",
                selected = false,
                onClick = { uri.openUri(CC_BY_SA) },
                modifier = Modifier.weight(1f)
            )
        }

        SectionLabel("識", tr("Text recognition", "Pengenalan teks"))
        InkCard {
            Text(
                tr(
                    "Text is recognized on your device with Google ML Kit. This app does not " +
                        "save screenshots to storage.",
                    "Pengenalan teks memakai Google ML Kit di perangkat. Tangkapan layar " +
                        "tidak disimpan ke penyimpanan oleh aplikasi ini."
                ),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
