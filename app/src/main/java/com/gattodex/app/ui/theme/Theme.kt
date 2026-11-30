package com.gattodex.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object G {
    val Bg = Color(0xFF0B0C10)
    val Surface = Color(0xFF13141B)
    val Card = Color(0xFF1A1C26)
    val CardHi = Color(0xFF232634)
    val Accent = Color(0xFFFF4D6D)
    val Gold = Color(0xFFFFC857)
    val Mint = Color(0xFF4DE2C3)
    val Violet = Color(0xFFB57BFF)
    val Text = Color(0xFFEDEEF5)
    val Muted = Color(0xFF8D90A6)
    val Outline = Color(0xFF2A2D3D)
}

private val scheme = darkColorScheme(
    primary = G.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3B1420),
    onPrimaryContainer = Color(0xFFFFD9DF),
    secondary = G.Gold,
    onSecondary = Color(0xFF241A00),
    secondaryContainer = Color(0xFF3A2E10),
    onSecondaryContainer = G.Gold,
    tertiary = G.Mint,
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
    surfaceContainerHighest = Color(0xFF2C3042),
    outline = G.Outline,
    outlineVariant = G.Outline,
    error = Color(0xFFFF6B6B),
)

private val base = Typography()
private val typography = base.copy(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp),
)

@Composable
fun GattoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
