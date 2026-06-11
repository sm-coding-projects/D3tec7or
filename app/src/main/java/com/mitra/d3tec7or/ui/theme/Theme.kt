package com.mitra.d3tec7or.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * D3tec7or is dark-only by design (the "lab" canvas). Dynamic color is
 * intentionally disabled so severity colors stay exact — lime must always
 * mean SAFE, amber CAUTION, red DANGER.
 */
private val LabColorScheme = darkColorScheme(
    primary = AcidLime,
    onPrimary = OnAccentDark,
    secondary = ElectricViolet,
    onSecondary = Cream,
    tertiary = CyanGlow,
    onTertiary = OnAccentDark,
    background = CanvasBlack,
    onBackground = Cream,
    surface = SurfaceDark,
    onSurface = Cream,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextMuted,
    surfaceContainer = SurfaceDark,
    surfaceContainerHigh = SurfaceElevated,
    surfaceContainerHighest = SurfaceElevated,
    surfaceContainerLow = SurfaceDark,
    surfaceContainerLowest = CanvasBlack,
    outline = OutlineDim,
    outlineVariant = OutlineDim,
    error = DangerRed,
    onError = OnDangerLight
)

@Composable
fun D3tec7orTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LabColorScheme,
        typography = Typography,
        content = content
    )
}
