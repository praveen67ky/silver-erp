package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CrimsonDarkAccent
import com.example.ui.theme.CrimsonLightAccent
import com.example.ui.theme.EspressoText
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDarkPrimary
import com.example.ui.theme.GoldLightPrimary
import com.example.ui.theme.HeritageCharcoal
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.ObsidianHeaderNav
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SaffronLightHighlight
import com.example.ui.theme.isAppDarkTheme

/**
 * Adds a tactile 3D inner bevel (top-left bright highlight + bottom-right soft shadow)
 * inside rounded card or pill containers.
 */
fun Modifier.tactile3DInnerBevel(
    cornerRadius: Dp = 16.dp,
    isDark: Boolean,
    highlightAlpha: Float = if (isDark) 0.24f else 0.70f,
    shadowAlpha: Float = if (isDark) 0.45f else 0.12f,
    highlightColor: Color = if (isDark) GoldDarkPrimary else Color.White,
): Modifier = this.drawWithContent {
    drawContent()
    val strokePx = 1.2.dp.toPx()
    val inset = strokePx / 2f
    val radiusPx = cornerRadius.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                highlightColor.copy(alpha = highlightAlpha),
                Color.Transparent,
                Color.Black.copy(alpha = shadowAlpha),
            )
        ),
        topLeft = Offset(inset, inset),
        size = size.copy(
            width = (size.width - strokePx).coerceAtLeast(0f),
            height = (size.height - strokePx).coerceAtLeast(0f),
        ),
        cornerRadius = CornerRadius(radiusPx, radiusPx),
        style = Stroke(width = strokePx),
    )
}

@Composable
fun HeritageFab(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Default.Add,
) {
    val isDark = isAppDarkTheme()
    val shape = CircleShape
    val fabBaseColors = if (isDark) {
        listOf(Color(0xFF28221A), ObsidianHeaderNav)
    } else {
        listOf(Color(0xFF2A2A30), HeritageCharcoal)
    }
    val goldAccent = if (isDark) GoldDarkPrimary else GoldLightPrimary

    Box(
        modifier = modifier
            .size(58.dp)
            .shadow(
                elevation = 10.dp,
                shape = shape,
                spotColor = if (isDark) GoldDarkPrimary.copy(alpha = 0.45f) else HeritageCharcoal.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(brush = Brush.verticalGradient(colors = fabBaseColors))
            .border(
                width = 1.8.dp,
                brush = Brush.linearGradient(
                    colors = listOf(GoldChampagne, goldAccent, Color(0xFF96731E), goldAccent)
                ),
                shape = shape,
            )
            .tactile3DInnerBevel(cornerRadius = 29.dp, isDark = true, highlightAlpha = 0.25f)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = GoldChampagne,
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
fun HeritageCrimsonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    cornerRadius: Dp = 12.dp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
) {
    val isDark = isAppDarkTheme()
    val shape = RoundedCornerShape(cornerRadius)
    val gradientColors = if (enabled) {
        if (isDark) {
            listOf(Color(0xFFB8243E), CrimsonDarkAccent)
        } else {
            listOf(Color(0xFFD93553), CrimsonLightAccent, Color(0xFFA01C34))
        }
    } else {
        listOf(Color(0xFF6B5B5E), Color(0xFF4F4345))
    }
    val goldAccent = if (isDark) GoldDarkPrimary else GoldLightPrimary
    val borderBrush = Brush.linearGradient(
        colors = if (enabled) listOf(GoldChampagne, goldAccent) else listOf(Color.Gray.copy(alpha = 0.4f), Color.Gray.copy(alpha = 0.4f))
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = if (enabled) 6.dp else 0.dp,
                shape = shape,
                spotColor = CrimsonDarkAccent.copy(alpha = 0.45f),
            )
            .clip(shape)
            .background(brush = Brush.verticalGradient(colors = gradientColors))
            .border(width = 1.2.dp, brush = borderBrush, shape = shape)
            .tactile3DInnerBevel(cornerRadius = cornerRadius, isDark = false, highlightAlpha = 0.40f, shadowAlpha = 0.25f)
            .clickable(enabled = enabled && !isLoading, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
                Spacer(modifier = Modifier.width(6.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(5.dp))
            }
            Text(
                text = text,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun HeritageGoldPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val isDark = isAppDarkTheme()
    val shape = RoundedCornerShape(10.dp)
    val pillColors = if (isDark) {
        listOf(Color(0xFFE7C15D), GoldDarkPrimary, Color(0xFFB48520))
    } else {
        listOf(Color(0xFFF3DA8B), GoldLightPrimary, Color(0xFFE0922D).copy(alpha = 0.9f))
    }

    Box(
        modifier = modifier
            .shadow(elevation = 3.dp, shape = shape, spotColor = GoldDarkPrimary.copy(alpha = 0.35f))
            .clip(shape)
            .background(brush = Brush.verticalGradient(colors = pillColors))
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(listOf(GoldChampagne, Color(0xFF946E18))),
                shape = shape,
            )
            .tactile3DInnerBevel(cornerRadius = 10.dp, isDark = false, highlightAlpha = 0.55f, shadowAlpha = 0.20f)
            .padding(vertical = 5.dp, horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = EspressoText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun heritageCardContainerBrush(): Brush {
    val isDark = isAppDarkTheme()
    return if (isDark) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF241F19), ObsidianSurface, Color(0xFF171410))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFFFFDF8), IvorySurface, Color(0xFFF5EFE0))
        )
    }
}

@Composable
fun heritageCardBorder(): BorderStroke {
    val isDark = isAppDarkTheme()
    return if (isDark) {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(GoldDarkPrimary.copy(alpha = 0.8f), GoldDarkPrimary.copy(alpha = 0.35f), GoldDarkPrimary.copy(alpha = 0.7f))
            )
        )
    } else {
        BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(GoldLightPrimary.copy(alpha = 0.75f), Color(0xFFE5D29A), GoldLightPrimary.copy(alpha = 0.65f))
            )
        )
    }
}

@Composable
fun HeritageMandalaBackdrop(
    modifier: Modifier = Modifier,
    lineColor: Color = GoldChampagne,
) {
    Canvas(modifier = modifier) {
        val centerRight = Offset(size.width * 0.85f, size.height * 0.25f)
        val centerLeft = Offset(size.width * 0.12f, size.height * 0.85f)
        val stroke = Stroke(width = 1.dp.toPx())
        listOf(32.dp, 54.dp, 78.dp, 106.dp, 136.dp).forEachIndexed { idx, radius ->
            val alpha = (0.10f - (idx * 0.014f)).coerceAtLeast(0.02f)
            drawCircle(
                color = lineColor.copy(alpha = alpha),
                radius = radius.toPx(),
                center = centerRight,
                style = stroke,
            )
            drawCircle(
                color = lineColor.copy(alpha = alpha * 0.7f),
                radius = (radius.value * 0.85f).dp.toPx(),
                center = centerLeft,
                style = stroke,
            )
        }
        drawLine(
            color = SaffronLightHighlight.copy(alpha = 0.08f),
            start = Offset(0f, size.height),
            end = Offset(size.width * 0.65f, 0f),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = GoldLightPrimary.copy(alpha = 0.06f),
            start = Offset(size.width * 0.2f, size.height),
            end = Offset(size.width * 0.85f, 0f),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
