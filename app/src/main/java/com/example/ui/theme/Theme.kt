package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext

enum class AppThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): AppThemeMode {
            return entries.find { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
        }
    }
}

private val DarkColorScheme = darkColorScheme(
    primary = GoldDarkPrimary,
    onPrimary = Color(0xFF1A1408),
    primaryContainer = Color(0xFF382B14),
    onPrimaryContainer = CreamText,
    secondary = CrimsonDarkAccent,
    onSecondary = CreamText,
    secondaryContainer = Color(0xFF47111C),
    onSecondaryContainer = Color(0xFFFFD9DF),
    tertiary = SaffronDarkGlow,
    onTertiary = CreamText,
    background = ObsidianBackground,
    onBackground = CreamText,
    surface = ObsidianSurface,
    onSurface = CreamText,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = SandTaupeText,
    outline = GoldDarkPrimary,
    outlineVariant = Color(0xFF45361B),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

private val LightColorScheme = lightColorScheme(
    primary = CrimsonLightAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF6E7BE),
    onPrimaryContainer = EspressoText,
    secondary = GoldLightPrimary,
    onSecondary = EspressoText,
    secondaryContainer = Color(0xFFFBE9ED),
    onSecondaryContainer = CrimsonDarkAccent,
    tertiary = SaffronLightHighlight,
    onTertiary = EspressoText,
    background = IvoryBackground,
    onBackground = EspressoText,
    surface = IvorySurface,
    onSurface = EspressoText,
    surfaceVariant = IvorySurfaceVariant,
    onSurfaceVariant = WarmTaupeText,
    outline = GoldLightPrimary,
    outlineVariant = GoldHairlineLight,
    error = Color(0xFFB91C1C),
    onError = Color.White,
)

@Composable
@ReadOnlyComposable
fun isAppDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
@ReadOnlyComposable
fun adaptiveDeliveryColor(): Color = if (isAppDarkTheme()) DeliveryCopperDark else DeliveryCopper

@Composable
@ReadOnlyComposable
fun adaptiveReturnColor(): Color = if (isAppDarkTheme()) ReturnGreenDark else EmeraldLightAccent

@Composable
@ReadOnlyComposable
fun adaptiveHoldColor(): Color = if (isAppDarkTheme()) GoldDarkPrimary else SaffronLightHighlight

@Composable
@ReadOnlyComposable
fun adaptivePurpleColor(): Color = if (isAppDarkTheme()) SettlementPurpleDark else SettlementPurple

@Composable
@ReadOnlyComposable
fun adaptiveGoldColor(): Color = if (isAppDarkTheme()) GoldDarkPrimary else GoldLightPrimary

@Composable
@ReadOnlyComposable
fun adaptiveCrimsonColor(): Color = if (isAppDarkTheme()) CrimsonDarkTheme else CrimsonLightAccent

@Composable
@ReadOnlyComposable
fun adaptiveCardBorderColor(): Color = if (isAppDarkTheme()) GoldDarkPrimary.copy(alpha = 0.55f) else GoldLightPrimary.copy(alpha = 0.65f)

@Composable
fun SilverErpTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
