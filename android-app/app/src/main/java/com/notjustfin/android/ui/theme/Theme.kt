package com.notjustfin.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Modern Android 17 / Material 3 Expressive — Expressive Indigo & Electric Cyan palette
val ObsidianBg = Color(0xFF080B14)
val CarbonSurface = Color(0xFF111626)
val CarbonElevated = Color(0xFF1A2238)
val GlassSurface = Color(0xEB111628)
val HairlineBorder = Color(0x299AB0FF)

// Primary Electric Cyan accent (keeps CinemaAmber symbol for app-wide consistency)
val CinemaAmber = Color(0xFF38E1FF)
val CinemaAmberBright = Color(0xFF7AF0FF)
val ElectricCyan = CinemaAmber
val ElectricCyanBright = CinemaAmberBright

// Secondary Expressive Indigo tones & dedicated high-contrast TV focus halo
val ExpressiveIndigo = Color(0xFF6C7CFF)
val ExpressiveIndigoContainer = Color(0xFF212B54)
val ExpressiveIndigoGlow = Color(0xFF172145)
val FocusHaloWhite = Color(0xFFFFFFFF)
val WatchBadgeSkyBlue = Color(0xFF96BDFB)
val WatchBadgeOnSkyBlue = Color(0xFF0A1426)

val TextPrimary = Color(0xFFF4F7FF)
val TextSecondary = Color(0xFFA2AECB)
val TextMuted = Color(0xFF6F7B99)

private val NotJustFinDarkScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianBg,
    primaryContainer = ExpressiveIndigoContainer,
    onPrimaryContainer = TextPrimary,
    secondary = ExpressiveIndigo,
    onSecondary = TextPrimary,
    secondaryContainer = CarbonElevated,
    onSecondaryContainer = TextPrimary,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = CarbonSurface,
    onSurface = TextPrimary,
    surfaceVariant = CarbonElevated,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder
)

private val NotJustFinTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.9).sp
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun NotJustFinTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NotJustFinDarkScheme,
        typography = NotJustFinTypography,
        content = content
    )
}
