package id.kotobacatch.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Kertas dan tinta: palet tetap (tanpa warna dinamis) supaya tampilannya sama di semua HP.
// Merah (vermilion) hanya dipakai sebagai cap hanko dan penanda aksen.

private val PaperLight = Color(0xFFF3F0E7)
private val CardLight = Color(0xFFFBFAF5)
private val DeepLight = Color(0xFFE6E2D5)
private val InkLight = Color(0xFF161614)
private val SoftLight = Color(0xFF55534C)
private val FaintLight = Color(0xFF9D9A8F)
private val VermilionLight = Color(0xFFB3302A)

private val PaperDark = Color(0xFF121211)
private val CardDark = Color(0xFF1B1B19)
private val DeepDark = Color(0xFF262623)
private val InkDark = Color(0xFFEDEAE0)
private val SoftDark = Color(0xFFA9A69A)
private val FaintDark = Color(0xFF5E5C55)
private val VermilionDark = Color(0xFFE0574A)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = InkLight,
    onPrimary = PaperLight,
    primaryContainer = DeepLight,
    onPrimaryContainer = InkLight,
    secondary = VermilionLight,
    onSecondary = PaperLight,
    secondaryContainer = DeepLight,
    onSecondaryContainer = VermilionLight,
    background = PaperLight,
    onBackground = InkLight,
    surface = CardLight,
    onSurface = InkLight,
    surfaceVariant = DeepLight,
    onSurfaceVariant = SoftLight,
    surfaceContainerLowest = CardLight,
    surfaceContainerLow = CardLight,
    surfaceContainer = CardLight,
    surfaceContainerHigh = DeepLight,
    surfaceContainerHighest = DeepLight,
    outline = InkLight,
    outlineVariant = FaintLight,
    error = VermilionLight,
    onError = PaperLight,
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = InkDark,
    onPrimary = PaperDark,
    primaryContainer = DeepDark,
    onPrimaryContainer = InkDark,
    secondary = VermilionDark,
    onSecondary = PaperDark,
    secondaryContainer = DeepDark,
    onSecondaryContainer = VermilionDark,
    background = PaperDark,
    onBackground = InkDark,
    surface = CardDark,
    onSurface = InkDark,
    surfaceVariant = DeepDark,
    onSurfaceVariant = SoftDark,
    surfaceContainerLowest = CardDark,
    surfaceContainerLow = CardDark,
    surfaceContainer = CardDark,
    surfaceContainerHigh = DeepDark,
    surfaceContainerHighest = DeepDark,
    outline = InkDark,
    outlineVariant = FaintDark,
    error = VermilionDark,
    onError = PaperDark,
)

/** Serif untuk judul dan kanji dekoratif. */
val InkSerif: FontFamily = FontFamily.Serif
private val InkSans: FontFamily = FontFamily.SansSerif
private val InkMono: FontFamily = FontFamily.Monospace

private val KotobaTypography = Typography(
    headlineLarge = TextStyle(fontFamily = InkSerif, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = InkSerif, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = InkSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = InkSans, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = InkSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = InkSans, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = InkSans, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = InkSans, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = InkSans, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontFamily = InkMono, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall = TextStyle(fontFamily = InkMono, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp),
)

// Sudut hampir tegak lurus: tajam, tanpa kesan membulat.
private val InkShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(2.dp),
    medium = RoundedCornerShape(2.dp),
    large = RoundedCornerShape(2.dp),
    extraLarge = RoundedCornerShape(2.dp),
)

@Composable
fun KotobaTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Pilihan dari tab Setting; bila belum diubah di sesi ini, dibaca dari penyimpanan
    val mode = ThemeState.mode ?: ThemePrefs(context).mode
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    MaterialTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        typography = KotobaTypography,
        shapes = InkShapes,
        content = content
    )
}
