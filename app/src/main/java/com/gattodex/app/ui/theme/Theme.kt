package com.gattodex.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gattodex.app.R

/** "Midnight Cat" palette: near-black fur, amber + emerald cat-eye accents. */
object G {
    val Bg = Color(0xFF0A0A0C)
    val Surface = Color(0xFF111114)
    val Card = Color(0xFF17171B)
    val CardHi = Color(0xFF1F1F25)
    val Accent = Color(0xFFFFB547)      // amber cat eye
    val OnAccent = Color(0xFF1C1305)
    val AccentDeep = Color(0xFF261C0C)  // amber glow on dark
    val Gold = Color(0xFFFFD27A)        // favorites / name generator
    val Mint = Color(0xFF6FE0B4)        // emerald cat eye
    val Violet = Color(0xFFB9A3FF)
    val Text = Color(0xFFF3EFE8)        // warm white
    val Muted = Color(0xFF8E8A84)       // warm gray
    val Outline = Color(0xFF26262D)
}

private val scheme = darkColorScheme(
    primary = G.Accent,
    onPrimary = G.OnAccent,
    primaryContainer = G.AccentDeep,
    onPrimaryContainer = G.Gold,
    secondary = G.Mint,
    onSecondary = Color(0xFF04251A),
    secondaryContainer = Color(0xFF10291F),
    onSecondaryContainer = G.Mint,
    tertiary = G.Violet,
    background = G.Bg,
    onBackground = G.Text,
    surface = G.Surface,
    onSurface = G.Text,
    surfaceVariant = G.Card,
    onSurfaceVariant = G.Muted,
    surfaceContainerLowest = G.Bg,
    surfaceContainerLow = G.Surface,
    surfaceContainer = G.Card,
    surfaceContainerHigh = G.CardHi,
    surfaceContainerHighest = Color(0xFF292930),
    outline = G.Outline,
    outlineVariant = G.Outline,
    error = Color(0xFFFF6B6B),
)

/** Outfit (variable font, bundled at build time). Falls back to the system sans if absent. */
@OptIn(ExperimentalTextApi::class)
private val Outfit: FontFamily = runCatching {
    fun w(weight: Int) = Font(
        R.font.outfit,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
    )
    FontFamily(w(300), w(400), w(500), w(600), w(700), w(800), w(900))
}.getOrDefault(FontFamily.SansSerif)

private fun TextStyle.o(weight: FontWeight? = null, spacing: Float? = null) = copy(
    fontFamily = Outfit,
    fontWeight = weight ?: fontWeight,
    letterSpacing = spacing?.sp ?: letterSpacing,
)

private val base = Typography()
private val typography = Typography(
    displayLarge = base.displayLarge.o(FontWeight.Bold),
    displayMedium = base.displayMedium.o(FontWeight.Bold),
    displaySmall = base.displaySmall.o(FontWeight.Bold),
    headlineLarge = base.headlineLarge.o(FontWeight.ExtraBold, -0.6f),
    headlineMedium = base.headlineMedium.o(FontWeight.ExtraBold, -0.6f),
    headlineSmall = base.headlineSmall.o(FontWeight.Bold, -0.3f),
    titleLarge = base.titleLarge.o(FontWeight.SemiBold, -0.2f),
    titleMedium = base.titleMedium.o(FontWeight.SemiBold),
    titleSmall = base.titleSmall.o(FontWeight.Medium),
    bodyLarge = base.bodyLarge.o(),
    bodyMedium = base.bodyMedium.o(),
    bodySmall = base.bodySmall.o(),
    labelLarge = base.labelLarge.o(FontWeight.Medium),
    labelMedium = base.labelMedium.o(FontWeight.Medium),
    labelSmall = TextStyle(fontFamily = Outfit, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp),
)

@Composable
fun GattoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
