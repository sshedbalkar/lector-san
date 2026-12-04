package app.lector.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * "Now playing" identity: near-black stage, grey cards, bold sans headings and one amber
 * accent (the reading lamp). Dark is the primary look; light mirrors it on white.
 */
private val Amber = Color(0xFFF5B841)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF1C1300),
    primaryContainer = Color(0xFF3D2E0B),
    onPrimaryContainer = Color(0xFFFFE2A6),
    secondaryContainer = Color(0xFF2A2A2A),
    onSecondaryContainer = Color(0xFFFFFFFF),
    background = Color(0xFF121212),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF121212),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2A2A2A),
    onSurfaceVariant = Color(0xFFB3B3B3),
    surfaceContainerLowest = Color(0xFF0A0A0A),
    surfaceContainerLow = Color(0xFF181818),
    surfaceContainer = Color(0xFF1F1F1F),
    surfaceContainerHigh = Color(0xFF282828),
    surfaceContainerHighest = Color(0xFF333333),
    outline = Color(0xFF7A7A7A),
    outlineVariant = Color(0xFF3E3E3E),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF9A6400),            // amber deep enough for text and icons on white
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE2A6),
    onPrimaryContainer = Color(0xFF2E1F00),
    secondaryContainer = Color(0xFFEDEDED),
    onSecondaryContainer = Color(0xFF121212),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF121212),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF121212),
    surfaceVariant = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFF5E5E5E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F7F7),
    surfaceContainer = Color(0xFFF2F2F2),
    surfaceContainerHigh = Color(0xFFEAEAEA),
    surfaceContainerHighest = Color(0xFFE0E0E0),
    outline = Color(0xFF8A8A8A),
    outlineVariant = Color(0xFFD6D6D6),
)

private val Sans = FontFamily.SansSerif
private val Defaults = Typography()

private val LectorTypography = Typography(
    headlineMedium = Defaults.headlineMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = Defaults.headlineSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    titleLarge = Defaults.titleLarge.copy(fontFamily = Sans, fontWeight = FontWeight.Bold),
    titleMedium = Defaults.titleMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Bold),
    titleSmall = Defaults.titleSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Bold),
    // Reader text; ReaderScreen overrides size and leading from the Text size setting.
    bodyLarge = TextStyle(fontFamily = Sans, fontSize = 17.sp, lineHeight = 26.sp, letterSpacing = 0.15.sp),
    bodyMedium = Defaults.bodyMedium.copy(fontFamily = Sans),
    bodySmall = Defaults.bodySmall.copy(fontFamily = Sans),
    labelLarge = Defaults.labelLarge.copy(fontFamily = Sans, fontWeight = FontWeight.Bold),
    labelMedium = Defaults.labelMedium.copy(fontFamily = Sans, fontWeight = FontWeight.Medium),
    labelSmall = Defaults.labelSmall.copy(fontFamily = Sans, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
)

@Composable
fun LectorTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = LectorTypography,
        content = content,
    )
}
