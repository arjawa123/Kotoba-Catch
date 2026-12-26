package id.kotobacatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.i18n.tr
import id.kotobacatch.ui.theme.InkSerif

private class Tab(val glyph: String, val label: String)

private fun tabs() = listOf(
    Tab("引", tr("Search", "Kamus")),
    Tab("積", "Queue"),
    Tab("撮", "Capture"),
    Tab("設", tr("Settings", "Setting")),
    Tab("知", tr("About", "Tentang")),
)

@Composable
fun KotobaApp(db: KotobaDatabase) {
    var tab by remember { mutableIntStateOf(0) }
    // Tab yang pernah dibuka tetap hidup: pindah tab tidak membangun ulang halaman dari nol
    val visited = remember { mutableStateListOf(0) }
    val focus = LocalFocusManager.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppHeader(tabs()[tab]) },
        bottomBar = {
            InkNavBar(selected = tab, onSelect = {
                focus.clearFocus()
                if (it !in visited) visited.add(it)
                tab = it
            })
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            visited.forEach { i ->
                key(i) {
                    TabPage(visible = i == tab) {
                        when (i) {
                            0 -> DictionaryScreen(db, active = i == tab)
                            1 -> QueueScreen(db, active = i == tab)
                            2 -> CaptureScreen()
                            3 -> SettingsScreen(db)
                            else -> AboutScreen()
                        }
                    }
                }
            }
        }
    }
}

/** Halaman tersembunyi tetap diukur tetapi tidak diletakkan: tidak digambar dan tidak menerima sentuhan. */
@Composable
private fun TabPage(visible: Boolean, content: @Composable () -> Unit) {
    Box(
        Modifier.layout { measurable, constraints ->
            val page = measurable.measure(constraints)
            layout(page.width, page.height) {
                if (visible) page.place(0, 0)
            }
        }
    ) {
        content()
    }
}

/** Kepala halaman: cap merah, nama aplikasi, judul tab, dan garis tebal di bawahnya. */
@Composable
private fun AppHeader(tab: Tab) {
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(40.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "KOTOBA CATCH",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(tab.label, style = MaterialTheme.typography.headlineSmall)
            }
            Text(
                tab.glyph,
                color = MaterialTheme.colorScheme.secondary,
                fontFamily = InkSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 32.sp
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}

/** Navigasi bawah berbentuk blok: tab aktif terisi tinta, tanpa indikator pil. */
@Composable
private fun InkNavBar(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.outline)
        )
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
            tabs().forEachIndexed { i, t ->
                NavItem(tab = t, selected = i == selected, onClick = { onSelect(i) })
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(tab: Tab, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val fg = if (selected) scheme.onPrimary else scheme.onSurfaceVariant
    Column(
        Modifier
            .weight(1f)
            .background(if (selected) scheme.primary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            tab.glyph,
            color = fg,
            fontFamily = InkSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp
        )
        Text(
            tab.label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}
