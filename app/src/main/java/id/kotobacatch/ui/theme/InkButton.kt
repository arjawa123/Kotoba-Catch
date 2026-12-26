package id.kotobacatch.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Gaya tombol. Semua tombol di aplikasi memakai satu komponen ini supaya seragam. */
enum class InkStyle {
    /** Aksi utama: terisi tinta. Satu per layar. */
    PRIMARY,

    /** Aksi pendukung: kotak berbingkai tinta. */
    SECONDARY,

    /** Aksi ringan tanpa bingkai, misalnya Batal atau Pilih semua. */
    GHOST,

    /** Aksi merusak: kotak berbingkai merah cap, dipakai untuk Hapus dan Kosongkan. */
    DANGER,
}

/** Tombol kotak tajam dengan tinggi minimum dan padding yang sama di semua layar. */
@Composable
fun InkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: InkStyle = InkStyle.PRIMARY,
) {
    val scheme = MaterialTheme.colorScheme
    val (fill, content, edge) = when (style) {
        InkStyle.PRIMARY -> Triple(scheme.primary, scheme.onPrimary, scheme.primary)
        InkStyle.SECONDARY -> Triple(scheme.surface, scheme.onSurface, scheme.outline)
        InkStyle.GHOST -> Triple(Color.Transparent, scheme.onSurface, Color.Transparent)
        InkStyle.DANGER -> Triple(scheme.surface, scheme.secondary, scheme.secondary)
    }
    Box(
        modifier
            .defaultMinSize(minHeight = 44.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .background(fill)
            .border(1.dp, edge)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = content,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Tombol ikon kotak 44dp untuk aksi pembantu (edit, tutup, hapus, kosongkan).
 * Dipakai supaya CTA utama yang berupa teks lebih menonjol. [label] dipakai sebagai deskripsi aksesibilitas.
 */
@Composable
fun InkIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: InkStyle = InkStyle.GHOST,
) {
    val scheme = MaterialTheme.colorScheme
    val (fill, content, edge) = when (style) {
        InkStyle.PRIMARY -> Triple(scheme.primary, scheme.onPrimary, scheme.primary)
        InkStyle.SECONDARY -> Triple(scheme.surface, scheme.onSurface, scheme.outline)
        InkStyle.GHOST -> Triple(Color.Transparent, scheme.onSurface, Color.Transparent)
        InkStyle.DANGER -> Triple(scheme.surface, scheme.secondary, scheme.secondary)
    }
    Box(
        modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.35f)
            .background(fill)
            .border(1.dp, edge)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = content,
            modifier = Modifier.size(20.dp)
        )
    }
}
