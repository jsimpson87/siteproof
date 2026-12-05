package app.siteproof.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.siteproof.R

// Bundled fonts (SIL OFL 1.1, licences in assets/licenses), subset to Latin
// plus trade symbols (° ± ½ ′ ″ Ω). Inter Tight for headings, Inter for text.
internal val InterTight = FontFamily(
    Font(R.font.inter_tight_semibold, FontWeight.SemiBold),
    Font(R.font.inter_tight_bold, FontWeight.Bold),
)

internal val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

/** Tabular figures so times, counts and measurements line up. */
private const val TABULAR = "tnum"

private fun heading(size: Int, line: Int, tracking: Double, weight: FontWeight = FontWeight.Bold) = TextStyle(
    fontFamily = InterTight,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    fontFeatureSettings = TABULAR,
)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
    fontFeatureSettings = TABULAR,
)

internal val SiteproofTypography = Typography(
    displaySmall = heading(36, 42, -0.025),
    headlineLarge = heading(34, 40, -0.024),
    headlineMedium = heading(28, 34, -0.018),
    headlineSmall = heading(24, 30, -0.013),
    titleLarge = heading(22, 28, -0.014),
    titleMedium = text(17, 24, FontWeight.SemiBold),
    titleSmall = text(15, 20, FontWeight.SemiBold),
    bodyLarge = text(16, 24),
    bodyMedium = text(15, 21),
    bodySmall = text(13, 18),
    labelLarge = text(15, 20, FontWeight.SemiBold),
    labelMedium = text(13, 18, FontWeight.SemiBold),
    // Section overlines ("TODAY", "BACKUP") use labelSmall in upper case.
    labelSmall = text(12, 16, FontWeight.SemiBold, tracking = 0.066),
)
