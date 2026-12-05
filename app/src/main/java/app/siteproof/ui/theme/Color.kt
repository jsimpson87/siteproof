package app.siteproof.ui.theme

import androidx.compose.ui.graphics.Color

// Siteproof v2 palette ("premium" direction, approved 2026-12-05).
// Every text/background pair used together is checked against WCAG AA
// (4.5:1 text, 3:1 large text and UI). See ARCHITECTURE.md "Design system".

// Light: warm stone surfaces, copper actions.
internal val Stone = Color(0xFFF5F3EF)           // background
internal val StoneLow = Color(0xFFFAF8F5)
internal val StoneContainer = Color(0xFFEFECE7)  // chips, inline fills, dividers
internal val StoneHigh = Color(0xFFE9E5DF)        // segmented controls, preview stage
internal val StoneHighest = Color(0xFFE4E0D9)
internal val Ink = Color(0xFF16181B)              // 16.0:1 on Stone
internal val InkSecondary = Color(0xFF57534D)     // 6.9:1 on Stone
internal val InkMeta = Color(0xFF6B665F)          // 5.1:1 on Stone, 5.7:1 on white
internal val OutlineStone = Color(0xFF8A847C)
internal val Copper = Color(0xFFB4470F)           // 5.5:1 with white text
internal val CopperContainer = Color(0xFFFFDBC9)
internal val CopperOnContainer = Color(0xFF3A1300)
internal val Mint = Color(0xFFDCF2E5)             // success container
internal val MintText = Color(0xFF14472F)         // 9.1:1 on Mint
internal val SuccessGreen = Color(0xFF2F6B4F)
internal val ErrorRed = Color(0xFFB3261E)

// Graphite hero panels (both themes) and amber accents on graphite.
internal val Graphite = Color(0xFF171B20)
internal val GraphiteRaised = Color(0xFF232931)
internal val OnGraphite = Color(0xFFF3F1ED)       // 15.3:1 on Graphite
internal val OnGraphiteMuted = Color(0xFF9EA6AF)  // 7.0:1 on Graphite, 6.0:1 on raised
internal val Amber = Color(0xFFFFA46B)            // 8.9:1 on Graphite
internal val OnAmber = Color(0xFF2A1203)          // 9.1:1 on Amber

// Dark theme surfaces.
internal val Night = Color(0xFF0F1215)
internal val NightCard = Color(0xFF1A1E23)
internal val NightRaised = Color(0xFF262B32)
internal val NightHighest = Color(0xFF30363E)
internal val InkDark = Color(0xFFECEAE6)          // 15.6:1 on Night
internal val InkDarkSecondary = Color(0xFFA3A9B0) // 7.1:1 on NightCard
internal val OutlineNight = Color(0xFF8D949C)
internal val OutlineVariantNight = Color(0xFF3A4048)
internal val MintDark = Color(0xFF99D5B4)
internal val ErrorDark = Color(0xFFF2B8B5)
internal val OnErrorDark = Color(0xFF601410)
