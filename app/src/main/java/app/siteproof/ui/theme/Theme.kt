package app.siteproof.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val LightColors: ColorScheme = lightColorScheme(
    primary = RustOrange,
    onPrimary = Color.White,
    primaryContainer = RustOrangeContainer,
    onPrimaryContainer = RustOrangeOnContainer,
    secondary = Slate,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = SlateOnContainer,
    tertiary = SiteGreen,
    onTertiary = Color.White,
    tertiaryContainer = SiteGreenContainer,
    onTertiaryContainer = SiteGreenOnContainer,
    background = PaperBackground,
    onBackground = Ink,
    surface = PaperBackground,
    onSurface = Ink,
    surfaceVariant = Color(0xFFECE9E5),
    onSurfaceVariant = InkVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF2EFEB),
    surfaceContainer = Color(0xFFECE9E5),
    surfaceContainerHigh = Color(0xFFE6E3DF),
    surfaceContainerHighest = Color(0xFFE0DDD9),
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = ErrorLight,
    onError = Color.White,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = RustOrangeDark,
    onPrimary = RustOrangeOnDark,
    primaryContainer = RustOrangeContainerDark,
    onPrimaryContainer = RustOrangeContainer,
    secondary = SlateDark,
    onSecondary = SlateOnDark,
    secondaryContainer = Slate,
    onSecondaryContainer = SlateContainer,
    tertiary = SiteGreenDark,
    onTertiary = SiteGreenOnDark,
    tertiaryContainer = SiteGreenContainerDark,
    onTertiaryContainer = SiteGreenContainer,
    background = NightBackground,
    onBackground = InkDark,
    surface = NightBackground,
    onSurface = InkDark,
    surfaceVariant = Color(0xFF1E2124),
    onSurfaceVariant = InkVariantDark,
    surfaceContainerLowest = Color(0xFF0D0F11),
    surfaceContainerLow = Color(0xFF1A1C1F),
    surfaceContainer = Color(0xFF1E2124),
    surfaceContainerHigh = Color(0xFF282B2E),
    surfaceContainerHighest = Color(0xFF333639),
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = ErrorDark,
    onError = OnErrorDark,
)

/**
 * Siteproof theme. Brand colours are used instead of wallpaper-based dynamic
 * colour so reports, screenshots and support material look the same everywhere.
 */
@Composable
fun SiteproofTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SiteproofTypography,
        content = content,
    )
}
