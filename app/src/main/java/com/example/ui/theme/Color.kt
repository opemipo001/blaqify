package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Light Theme — Editorial Paper & Ink
val AlabasterBg = Color(0xFFFBF9F5)
val CrispPaperSurface = Color(0xFFFFFFFF)
val WarmSandSurface = Color(0xFFF2EDE4)
val SoftStoneSurface = Color(0xFFE7E0D5)
val DeepInkText = Color(0xFF1A1C1E)
val MutedInkText = Color(0xFF5A5E66)
val SubtleOutline = Color(0xFFD8D0C4)

val EditorialCrimson = Color(0xFFC8372D)
val EditorialCrimsonContainer = Color(0xFFFCE8E6)
val OnEditorialCrimsonContainer = Color(0xFF6B1410)

val SlateTeal = Color(0xFF1D5B6B)
val SlateTealContainer = Color(0xFFDCEFF3)
val OnSlateTealContainer = Color(0xFF0A323C)

val WarmAmber = Color(0xFFB87314)
val WarmAmberContainer = Color(0xFFFAECD6)
val OnWarmAmberContainer = Color(0xFF4F2E00)

// Dark Theme — Architectural Charcoal Studio
val DarkDeskBg = Color(0xFF121316)
val DarkElevatedSurface = Color(0xFF1B1D22)
val DarkCardSurface = Color(0xFF23262D)
val DarkOutline = Color(0xFF353942)
val WarmCreamText = Color(0xFFF4F1EA)
val MutedCreamText = Color(0xFFA9ADB6)

val DarkCrimson = Color(0xFFF26B63)
val DarkCrimsonContainer = Color(0xFF5C1915)
val OnDarkCrimsonContainer = Color(0xFFFFDAD6)

val DarkTeal = Color(0xFF63BED2)
val DarkTealContainer = Color(0xFF103F4B)
val OnDarkTealContainer = Color(0xFFC4EEF8)

val DarkAmber = Color(0xFFEAB35C)
val DarkAmberContainer = Color(0xFF4D3205)
val OnDarkAmberContainer = Color(0xFFFFE0B2)

@Immutable
data class FolioAccentColors(
    val wordBlue: Color,
    val wordBlueContainer: Color,
    val excelGreen: Color,
    val excelGreenContainer: Color,
    val pptCoral: Color,
    val pptCoralContainer: Color,
    val imagePlum: Color,
    val imagePlumContainer: Color,
    val pdfCrimson: Color,
    val pdfCrimsonContainer: Color,
    val signTeal: Color,
    val signTealContainer: Color,
    val verifiedGreen: Color,
    val verifiedGreenContainer: Color,
)

val LightFolioAccents = FolioAccentColors(
    wordBlue = Color(0xFF2457D6),
    wordBlueContainer = Color(0xFFE7EEFF),
    excelGreen = Color(0xFF0E7C4B),
    excelGreenContainer = Color(0xFFE2F5EC),
    pptCoral = Color(0xFFD0541E),
    pptCoralContainer = Color(0xFFFDECE3),
    imagePlum = Color(0xFF6D39D6),
    imagePlumContainer = Color(0xFFEEE7FF),
    pdfCrimson = EditorialCrimson,
    pdfCrimsonContainer = EditorialCrimsonContainer,
    signTeal = SlateTeal,
    signTealContainer = SlateTealContainer,
    verifiedGreen = Color(0xFF137A48),
    verifiedGreenContainer = Color(0xFFDFF4E9),
)

val DarkFolioAccents = FolioAccentColors(
    wordBlue = Color(0xFF82A8FF),
    wordBlueContainer = Color(0xFF172C5E),
    excelGreen = Color(0xFF5AD099),
    excelGreenContainer = Color(0xFF0D3D27),
    pptCoral = Color(0xFFFF986A),
    pptCoralContainer = Color(0xFF56230D),
    imagePlum = Color(0xFFB594FF),
    imagePlumContainer = Color(0xFF331B66),
    pdfCrimson = DarkCrimson,
    pdfCrimsonContainer = DarkCrimsonContainer,
    signTeal = DarkTeal,
    signTealContainer = DarkTealContainer,
    verifiedGreen = Color(0xFF5AD099),
    verifiedGreenContainer = Color(0xFF0E3D26),
)
