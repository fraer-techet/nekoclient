package io.nekoclient.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.nekoclient.app.model.*

// Pure Monochrome Black & White Architectural Palette
val NekoObsidian = Color(0xFF09090B)
val NekoCarbon = Color(0xFF111114)
val NekoGraphite = Color(0xFF18181D)
val NekoSlate = Color(0xFF23232A)
val NekoOutlineDark = Color(0xFF2E2E36)
val NekoSilver = Color(0xFFA1A1AA)
val NekoPureWhite = Color(0xFFFAFAFA)

val NekoPaper = Color(0xFFF7F7F9)
val NekoCloud = Color(0xFFFFFFFF)
val NekoMist = Color(0xFFECECF0)
val NekoOutlineLight = Color(0xFFD4D4DC)
val NekoInkMuted = Color(0xFF52525B)
val NekoInk = Color(0xFF09090B)

private val MonochromeDarkColorScheme = darkColorScheme(
    primary = NekoPureWhite,
    onPrimary = NekoObsidian,
    primaryContainer = NekoSlate,
    onPrimaryContainer = NekoPureWhite,
    secondary = NekoSilver,
    onSecondary = NekoObsidian,
    secondaryContainer = NekoGraphite,
    onSecondaryContainer = NekoPureWhite,
    tertiary = Color(0xFFD4D4D8),
    onTertiary = NekoObsidian,
    background = NekoObsidian,
    onBackground = NekoPureWhite,
    surface = NekoCarbon,
    onSurface = NekoPureWhite,
    surfaceVariant = NekoGraphite,
    onSurfaceVariant = NekoSilver,
    outline = NekoOutlineDark,
    outlineVariant = Color(0xFF1F1F26),
    error = Color(0xFFE4E4E7),
    onError = NekoObsidian,
    errorContainer = Color(0xFF2C2C32),
    onErrorContainer = NekoPureWhite
)

private val MonochromeLightColorScheme = lightColorScheme(
    primary = NekoInk,
    onPrimary = NekoCloud,
    primaryContainer = NekoMist,
    onPrimaryContainer = NekoInk,
    secondary = NekoInkMuted,
    onSecondary = NekoCloud,
    secondaryContainer = NekoMist,
    onSecondaryContainer = NekoInk,
    tertiary = Color(0xFF3F3F46),
    onTertiary = NekoCloud,
    background = NekoPaper,
    onBackground = NekoInk,
    surface = NekoCloud,
    onSurface = NekoInk,
    surfaceVariant = NekoMist,
    onSurfaceVariant = NekoInkMuted,
    outline = NekoOutlineLight,
    outlineVariant = Color(0xFFE4E4EA),
    error = Color(0xFF27272A),
    onError = NekoCloud,
    errorContainer = Color(0xFFE4E4E7),
    onErrorContainer = NekoInk
)

val NekoTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

data class NekoVisualConfig(
    val designSystem: DesignSystem = DesignSystem.LIQUID_GLASS,
    val isDark: Boolean = true,
    val effectIntensity: EffectIntensity = EffectIntensity.HIGH,
    val animationsEnabled: Boolean = true,
    val seasonalWinterEnabled: Boolean = true,
    val snowIntensity: SnowIntensity = SnowIntensity.NORMAL
)

val LocalVisualConfig = staticCompositionLocalOf { NekoVisualConfig() }

@Composable
fun NekoClientTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val colorScheme = when {
        settings.designSystem == DesignSystem.MATERIAL_YOU &&
            settings.dynamicColorEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> MonochromeDarkColorScheme
        else -> MonochromeLightColorScheme
    }

    val visualConfig = NekoVisualConfig(
        designSystem = settings.designSystem,
        isDark = isDark,
        effectIntensity = settings.effectIntensity,
        animationsEnabled = settings.animationsEnabled,
        seasonalWinterEnabled = settings.seasonalWinterEnabled,
        snowIntensity = if (settings.seasonalWinterEnabled) settings.snowIntensity else SnowIntensity.OFF
    )

    CompositionLocalProvider(
        LocalVisualConfig provides visualConfig,
        LocalNekoStrings provides resolveStrings(settings.language)
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NekoTypography,
            content = content
        )
    }
}
