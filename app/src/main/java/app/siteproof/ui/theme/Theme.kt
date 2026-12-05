package app.siteproof.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

internal val LightColors: ColorScheme = lightColorScheme(
    primary = Copper,
    onPrimary = Color.White,
    primaryContainer = CopperContainer,
    onPrimaryContainer = CopperOnContainer,
    secondary = Graphite,
    onSecondary = OnGraphite,
    secondaryContainer = StoneHigh,
    onSecondaryContainer = Ink,
    tertiary = SuccessGreen,
    onTertiary = Color.White,
    tertiaryContainer = Mint,
    onTertiaryContainer = MintText,
    background = Stone,
    onBackground = Ink,
    surface = Stone,
    onSurface = Ink,
    surfaceVariant = StoneContainer,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = StoneLow,
    surfaceContainer = StoneContainer,
    surfaceContainerHigh = StoneHigh,
    surfaceContainerHighest = StoneHighest,
    inverseSurface = Graphite,
    inverseOnSurface = OnGraphite,
    inversePrimary = Amber,
    outline = OutlineStone,
    outlineVariant = StoneHighest,
    error = ErrorRed,
    onError = Color.White,
)

internal val DarkColors: ColorScheme = darkColorScheme(
    primary = Amber,
    onPrimary = OnAmber,
    primaryContainer = Color(0xFF7A3000),
    onPrimaryContainer = CopperContainer,
    secondary = InkDark,
    onSecondary = Night,
    secondaryContainer = NightRaised,
    onSecondaryContainer = InkDark,
    tertiary = MintDark,
    onTertiary = Color(0xFF003822),
    tertiaryContainer = Color(0xFF135238),
    onTertiaryContainer = Mint,
    background = Night,
    onBackground = InkDark,
    surface = Night,
    onSurface = InkDark,
    surfaceVariant = NightRaised,
    onSurfaceVariant = InkDarkSecondary,
    surfaceContainerLowest = Color(0xFF0B0D10),
    surfaceContainerLow = NightCard,
    surfaceContainer = NightCard,
    surfaceContainerHigh = NightRaised,
    surfaceContainerHighest = NightHighest,
    inverseSurface = InkDark,
    inverseOnSurface = Night,
    inversePrimary = Copper,
    outline = OutlineNight,
    outlineVariant = OutlineVariantNight,
    error = ErrorDark,
    onError = OnErrorDark,
)

/**
 * Brand colours that Material's scheme has no slot for: the graphite hero
 * panels (job header, "On site now", Pro card, capture dock) and their amber accent.
 */
@Immutable
data class SiteproofExtraColors(
    val hero: Color,
    val heroRaised: Color,
    val onHero: Color,
    val onHeroMuted: Color,
    val heroAccent: Color,
    val onHeroAccent: Color,
    /** Raised card colour (white in light theme). */
    val card: Color,
    val meta: Color,
)

private val LightExtra = SiteproofExtraColors(
    hero = Graphite,
    heroRaised = GraphiteRaised,
    onHero = OnGraphite,
    onHeroMuted = OnGraphiteMuted,
    heroAccent = Amber,
    onHeroAccent = OnAmber,
    card = Color.White,
    meta = InkMeta,
)

private val DarkExtra = SiteproofExtraColors(
    hero = NightCard,
    heroRaised = NightRaised,
    onHero = OnGraphite,
    onHeroMuted = InkDarkSecondary,
    heroAccent = Amber,
    onHeroAccent = OnAmber,
    card = NightCard,
    meta = InkDarkSecondary,
)

val LocalSiteproofColors = staticCompositionLocalOf { LightExtra }

internal val SiteproofShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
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
    CompositionLocalProvider(LocalSiteproofColors provides if (darkTheme) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = SiteproofTypography,
            shapes = SiteproofShapes,
            content = content,
        )
    }
}

/** Accessor: `SiteproofTheme.colors.hero` etc. */
object SiteproofTheme {
    val colors: SiteproofExtraColors
        @Composable get() = LocalSiteproofColors.current
}
