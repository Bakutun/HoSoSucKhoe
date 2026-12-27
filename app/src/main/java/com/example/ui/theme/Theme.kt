package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.AppThemeMode

data class ClinicalColors(
    val isDark: Boolean,
    val bgTop: Color,
    val bgBottom: Color,
    val glassSurfaceTop: Color,
    val glassSurfaceBottom: Color,
    val specularBorderTop: Color,
    val specularBorderBottom: Color,
    val shadowColor: Color,
    val positive: Color,
    val negative: Color,
    val warning: Color,
    val info: Color,
    val cardInnerGlow: Color,
)

val LightClinicalColors = ClinicalColors(
    isDark = false,
    bgTop = PearlBgTop,
    bgBottom = PearlBgBottom,
    glassSurfaceTop = Color(0xFAFFFFFF),
    glassSurfaceBottom = Color(0xEBF3FAF8),
    specularBorderTop = Color(0xFFFFFFFF),
    specularBorderBottom = Color(0xFFBDDBD3),
    shadowColor = Color(0xFF0A4D45),
    positive = ClinicalGreen,
    negative = ClinicalRed,
    warning = ClinicalAmber,
    info = ClinicalBlue,
    cardInnerGlow = Color(0x66FFFFFF),
)

val DarkClinicalColors = ClinicalColors(
    isDark = true,
    bgTop = ObsidianBgTop,
    bgBottom = ObsidianBgBottom,
    glassSurfaceTop = Color(0xEB153431),
    glassSurfaceBottom = Color(0xDF0C211F),
    specularBorderTop = Color(0x4D7BF0DF),
    specularBorderBottom = Color(0x331B4540),
    shadowColor = Color(0xFF000000),
    positive = ClinicalGreenDark,
    negative = ClinicalRedDark,
    warning = ClinicalAmberDark,
    info = ClinicalBlueDark,
    cardInnerGlow = Color(0x18FFFFFF),
)

val LocalClinicalColors = staticCompositionLocalOf { LightClinicalColors }

private val LightColorScheme = lightColorScheme(
    primary = JadePrimary,
    onPrimary = Color.White,
    primaryContainer = JadeContainerLight,
    onPrimaryContainer = JadeDeep,
    secondary = OceanSecondary,
    onSecondary = Color.White,
    secondaryContainer = OceanContainerLight,
    onSecondaryContainer = Color(0xFF0C2E63),
    tertiary = ClinicalCyan,
    background = PearlBgTop,
    onBackground = PearlText,
    surface = PearlSurface,
    onSurface = PearlText,
    surfaceVariant = PearlSurfaceVariant,
    onSurfaceVariant = PearlTextMuted,
    outline = PearlOutline,
    error = ClinicalRed,
    onError = Color.White,
)

private val DarkColorScheme = darkColorScheme(
    primary = JadeBright,
    onPrimary = Color(0xFF042622),
    primaryContainer = JadeContainerDark,
    onPrimaryContainer = Color(0xFFA8F7EB),
    secondary = OceanLight,
    onSecondary = Color(0xFF072146),
    secondaryContainer = OceanContainerDark,
    onSecondaryContainer = Color(0xFFCEE3FF),
    tertiary = Color(0xFF38BDF8),
    background = ObsidianBgTop,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianTextMuted,
    outline = ObsidianOutline,
    error = ClinicalRedDark,
    onError = Color(0xFF450A0A),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HoSoThanTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val clinical = if (isDark) DarkClinicalColors else LightClinicalColors
    val colors = if (isDark) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalClinicalColors provides clinical) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
