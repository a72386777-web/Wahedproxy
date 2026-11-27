package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ZeXaNDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = ZeXaNBlack,
    primaryContainer = ZeXaNSurfaceElevated,
    onPrimaryContainer = CyberCyan,
    secondary = NeonPurple,
    onSecondary = TextPrimary,
    secondaryContainer = ColorTokens.PurpleContainer,
    onSecondaryContainer = NeonPurpleBright,
    tertiary = ElectricBlue,
    onTertiary = TextPrimary,
    background = ZeXaNBlack,
    onBackground = TextPrimary,
    surface = ZeXaNDeepNavy,
    onSurface = TextPrimary,
    surfaceVariant = ZeXaNSurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ZeXaNBlack,
    surfaceContainerLow = ZeXaNDeepNavy,
    surfaceContainer = ZeXaNSurface,
    surfaceContainerHigh = ZeXaNSurfaceElevated,
    surfaceContainerHighest = ColorTokens.SurfaceHighest,
    outline = ZeXaNBorderSubtle,
    outlineVariant = ColorTokens.OutlineMuted,
    error = StatusError,
    onError = TextPrimary
)

private object ColorTokens {
    val PurpleContainer = androidx.compose.ui.graphics.Color(0xFF2B144D)
    val SurfaceHighest = androidx.compose.ui.graphics.Color(0xFF1E293B)
    val OutlineMuted = androidx.compose.ui.graphics.Color(0x3364748B)
}

val ZeXaNShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ZeXaNTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZeXaNDarkColorScheme,
        typography = ZeXaNTypography,
        shapes = ZeXaNShapes,
        content = content
    )
}
