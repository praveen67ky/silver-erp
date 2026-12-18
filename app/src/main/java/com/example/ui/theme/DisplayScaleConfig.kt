package com.example.ui.theme

import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt

object DisplayScaleConfig {
    const val DEFAULT_FONT_SCALE = 1.0f
    const val MIN_FONT_SCALE = 0.80f
    const val MAX_FONT_SCALE = 1.40f
    const val FONT_SCALE_STEPS = 11 // 0.80..1.40 in 0.05 increments (12 intervals)

    const val DEFAULT_UI_SCALE = 1.0f
    const val MIN_UI_SCALE = 0.85f
    const val MAX_UI_SCALE = 1.20f
    const val UI_SCALE_STEPS = 6 // 0.85..1.20 in 0.05 increments (7 intervals)

    fun clampAndSnapFontScale(value: Float): Float {
        if (value.isNaN() || value.isInfinite()) return DEFAULT_FONT_SCALE
        val clamped = value.coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
        return ((clamped * 20f).roundToInt() / 20f).coerceIn(MIN_FONT_SCALE, MAX_FONT_SCALE)
    }

    fun clampAndSnapUiScale(value: Float): Float {
        if (value.isNaN() || value.isInfinite()) return DEFAULT_UI_SCALE
        val clamped = value.coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
        return ((clamped * 20f).roundToInt() / 20f).coerceIn(MIN_UI_SCALE, MAX_UI_SCALE)
    }

    fun formatPercent(scale: Float): String {
        val pct = (scale * 100f).roundToInt()
        return "$pct%"
    }

    fun isApproximatelyEqual(a: Float, b: Float): Boolean {
        return kotlin.math.abs(a - b) < 0.01f
    }
}

fun computeScaledDensity(
    screenWidthDp: Int,
    baseDensity: Density,
    fontScaleMultiplier: Float = DisplayScaleConfig.DEFAULT_FONT_SCALE,
    uiScaleMultiplier: Float = DisplayScaleConfig.DEFAULT_UI_SCALE
): Density {
    val clampedFont = DisplayScaleConfig.clampAndSnapFontScale(fontScaleMultiplier)
    val clampedUi = DisplayScaleConfig.clampAndSnapUiScale(uiScaleMultiplier)
    val widthScale = if (screenWidthDp > 0) {
        (screenWidthDp / 435f).coerceIn(0.84f, 0.94f)
    } else {
        0.90f
    }
    val cappedBaseFontScale = baseDensity.fontScale.coerceAtMost(1.0f) * 0.94f
    return Density(
        density = baseDensity.density * widthScale * clampedUi,
        fontScale = cappedBaseFontScale * clampedFont
    )
}
