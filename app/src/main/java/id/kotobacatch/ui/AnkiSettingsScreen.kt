package id.kotobacatch.ui

import id.kotobacatch.i18n.tr

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import id.kotobacatch.data.AnkiField
import id.kotobacatch.data.AnkiRepository
import id.kotobacatch.data.AnkiSettings
import id.kotobacatch.ui.theme.InkButton
import id.kotobacatch.ui.theme.InkOption
import id.kotobacatch.ui.theme.InkStyle
import id.kotobacatch.ui.theme.SectionLabel
import id.kotobacatch.ui.theme.rememberToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Bagian Anki di tab Setting, berurutan dari atas: izin, deck, note type, lalu mapping field. */
@Composable
fun AnkiSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { AnkiRepository(context) }
    val settings = remember { AnkiSettings(context) }
    val installed = remember { repo.isInstalled() }

    var hasPerm by remember { mutableStateOf(repo.hasPermission()) }
    var decks by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var models by remember { mutableStateOf<List<AnkiRepository.Model>>(emptyList()) }
    var deckId by remember { mutableLongStateOf(settings.deckId) }
    var modelId by remember { mutableLongStateOf(settings.modelId) }
    var mapping by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var message by rememberToast()

    fun load() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { repo.listDecks() to repo.listModels() }
            }
            result.fold(
                onSuccess = { (d, m) ->
                    decks = d
                    models = m
                    message = if (d.isEmpty() || m.isEmpty()) {
                        tr("AnkiDroid has no deck or note type yet.", "AnkiDroid belum punya deck atau note type.")
                    } else {
                        ""
                    }
                },
                onFailure = { e -> message = tr("Failed to read AnkiDroid: ${e.message}", "Gagal membaca AnkiDroid: ${e.message}") }
            )
        }
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPerm = granted
        if (granted) load()
    }

    LaunchedEffect(hasPerm) {
        if (hasPerm && installed) load()
    }

    LaunchedEffect(modelId, models) {
        mapping = if (modelId >= 0) settings.getMapping(modelId) else emptyMap()
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("暗記", "Anki")
        when {
            !installed -> Text(
                tr("AnkiDroid is not installed.", "AnkiDroid belum terpasang."),
                style = MaterialTheme.typography.bodyMedium
            )
            !hasPerm -> InkButton(
                text = tr("Allow AnkiDroid access", "Izinkan akses AnkiDroid"),
                onClick = { permLauncher.launch(AnkiRepository.PERMISSION) },
                modifier = Modifier.fillMaxWidth()
            )
            else -> InkButton(
                text = tr("Reload deck and note type", "Muat ulang deck dan note type"),
                onClick = { load() },
                modifier = Modifier.fillMaxWidth(),
                style = InkStyle.SECONDARY
            )
        }

        if (decks.isNotEmpty()) {
            SectionLabel("札", "Deck")
            decks.forEach { (id, name) ->
                InkOption(
                    label = name,
                    selected = id == deckId,
                    onClick = {
                        deckId = id
                        settings.deckId = id
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (models.isNotEmpty()) {
            SectionLabel("型", "Note type")
            models.forEach { m ->
                InkOption(
                    label = m.name,
                    selected = m.id == modelId,
                    onClick = {
                        modelId = m.id
                        settings.modelId = m.id
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val model = models.firstOrNull { it.id == modelId }
            if (model != null) {
                SectionLabel("写", "Mapping field")
                Text(
                    tr("Tap a field to change its data source.", "Ketuk field untuk mengganti sumber datanya."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                model.fields.forEach { field ->
                    val src = mapping[field] ?: AnkiField.guess(field)
                    InkButton(
                        text = "$field  →  $src",
                        onClick = {
                            val next = AnkiField.ALL[(AnkiField.ALL.indexOf(src) + 1) % AnkiField.ALL.size]
                            mapping = mapping + (field to next)
                            settings.setMapping(model.id, mapping)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        style = InkStyle.SECONDARY
                    )
                }
            }
        }
    }
}
