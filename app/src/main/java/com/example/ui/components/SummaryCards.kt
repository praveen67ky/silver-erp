package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.HoldSummary
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.CreamText
import com.example.ui.theme.CrimsonDarkAccent
import com.example.ui.theme.CrimsonLightAccent
import com.example.ui.theme.EmeraldDarkAccent
import com.example.ui.theme.EmeraldLightAccent
import com.example.ui.theme.EspressoText
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.GoldDarkPrimary
import com.example.ui.theme.GoldLightPrimary
import com.example.ui.theme.IvorySurface
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.SaffronDarkGlow
import com.example.ui.theme.SaffronLightHighlight
import com.example.ui.theme.SandTaupeText
import com.example.ui.theme.WarmTaupeText
import com.example.ui.theme.isAppDarkTheme

@Composable
fun SummaryCardsSection(
    summary: HoldSummary,
    modifier: Modifier = Modifier,
    onShopClick: () -> Unit = {},
    onDeliveryClick: () -> Unit = {},
    onReturnClick: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val isDark = isAppDarkTheme()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card 1: Total Delivery (#FCF9F0 / #1E1A15 + Metallic Gold #D4AF37 / #D9A738 + Saffron #E0922D / #C7771E badge)
            SummaryCard(
                title = strings.totalDelivery,
                value = "${summary.totalDelivery} g",
                subtitle = strings.pureSilverIssued,
                icon = Icons.AutoMirrored.Filled.CallMade,
                cardGradient = if (isDark) {
                    listOf(Color(0xFF282219), ObsidianSurface, Color(0xFF17130F))
                } else {
                    listOf(IvorySurface, Color(0xFFF6ECD5))
                },
                borderColor = if (isDark) GoldDarkPrimary else GoldLightPrimary,
                badgeGradient = if (isDark) {
                    listOf(SaffronDarkGlow, Color(0xFF8C4E0E))
                } else {
                    listOf(SaffronLightHighlight, Color(0xFFB56614))
                },
                badgeBorderColor = GoldChampagne.copy(alpha = 0.8f),
                iconTint = Color.White,
                titleColor = if (isDark) SandTaupeText else WarmTaupeText,
                valueColor = if (isDark) CreamText else EspressoText,
                subtitleColor = if (isDark) SandTaupeText else WarmTaupeText,
                isDark = isDark,
                modifier = Modifier.weight(1f),
                onClick = onDeliveryClick
            )

            // Card 2: Total Return (Emerald #1B7A4B Light / #125E3A Dark)
            SummaryCard(
                title = strings.totalReturn,
                value = "${summary.totalReturn} g",
                subtitle = strings.kachaAndFine,
                icon = Icons.AutoMirrored.Filled.CallReceived,
                cardGradient = if (isDark) {
                    listOf(EmeraldDarkAccent.copy(alpha = 0.55f), Color(0xFF0A2418))
                } else {
                    listOf(Color(0xFFECF8F1), Color(0xFFD5EDE0))
                },
                borderColor = if (isDark) Color(0xFF278D5C) else EmeraldLightAccent,
                badgeGradient = if (isDark) {
                    listOf(Color(0xFF1A7D4E), EmeraldDarkAccent)
                } else {
                    listOf(Color(0xFF25935D), EmeraldLightAccent)
                },
                badgeBorderColor = Color(0xFFA7F3D0).copy(alpha = 0.65f),
                iconTint = Color.White,
                titleColor = if (isDark) Color(0xFFAFDFC6) else Color(0xFF165234),
                valueColor = if (isDark) CreamText else EspressoText,
                subtitleColor = if (isDark) Color(0xFF8EC5A8) else Color(0xFF316A4C),
                isDark = isDark,
                modifier = Modifier.weight(1f),
                onClick = onReturnClick
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card 3: Current Hold (Saffron #E0922D / #C7771E + Gold #D4AF37 / #D9A738)
            SummaryCard(
                title = strings.currentHold,
                value = "${summary.currentHold} g",
                subtitle = strings.deliveryMinusReturn,
                icon = Icons.Default.Lock,
                cardGradient = if (isDark) {
                    listOf(SaffronDarkGlow.copy(alpha = 0.68f), Color(0xFF51300B))
                } else {
                    listOf(Color(0xFFF0B347), SaffronLightHighlight)
                },
                borderColor = if (isDark) GoldDarkPrimary else Color(0xFFB56E15),
                badgeGradient = if (isDark) {
                    listOf(GoldDarkPrimary, Color(0xFF9C6C18))
                } else {
                    listOf(Color(0xFFF6D273), GoldLightPrimary)
                },
                badgeBorderColor = GoldChampagne.copy(alpha = 0.85f),
                iconTint = EspressoText,
                titleColor = if (isDark) CreamText.copy(alpha = 0.9f) else EspressoText.copy(alpha = 0.88f),
                valueColor = if (isDark) CreamText else EspressoText,
                subtitleColor = if (isDark) SandTaupeText else EspressoText.copy(alpha = 0.78f),
                isDark = isDark,
                modifier = Modifier.weight(1f)
            )

            // Card 4: Total Shops (Crimson Rose #C82846 Light / Deep Crimson #9E1B32 Dark)
            SummaryCard(
                title = strings.totalShops,
                value = "${summary.totalShops}",
                subtitle = strings.activePartners,
                icon = Icons.Default.Store,
                cardGradient = if (isDark) {
                    listOf(CrimsonDarkAccent.copy(alpha = 0.55f), Color(0xFF280810))
                } else {
                    listOf(Color(0xFFFDEFF2), Color(0xFFF6D7DE))
                },
                borderColor = if (isDark) CrimsonDarkAccent else CrimsonLightAccent,
                badgeGradient = if (isDark) {
                    listOf(CrimsonLightAccent, CrimsonDarkAccent)
                } else {
                    listOf(Color(0xFFDC3654), CrimsonLightAccent)
                },
                badgeBorderColor = GoldChampagne.copy(alpha = 0.75f),
                iconTint = Color.White,
                titleColor = if (isDark) Color(0xFFF4B9C3) else Color(0xFF6B1626),
                valueColor = if (isDark) CreamText else EspressoText,
                subtitleColor = if (isDark) SandTaupeText else Color(0xFF823443),
                isDark = isDark,
                modifier = Modifier.weight(1f),
                onClick = onShopClick
            )
        }
    }
}

@Composable
fun SummaryCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    cardGradient: List<Color>,
    borderColor: Color,
    badgeGradient: List<Color>,
    badgeBorderColor: Color,
    iconTint: Color,
    titleColor: Color,
    valueColor: Color,
    subtitleColor: Color,
    modifier: Modifier = Modifier,
    isDark: Boolean = isAppDarkTheme(),
    onClick: () -> Unit = {}
) {
    val cardShape = RoundedCornerShape(16.dp)
    val badgeShape = RoundedCornerShape(10.dp)

    Card(
        modifier = modifier
            .shadow(
                elevation = if (isDark) 6.dp else 5.dp,
                shape = cardShape,
                spotColor = borderColor.copy(alpha = 0.35f)
            )
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.2.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(brush = Brush.verticalGradient(colors = cardGradient))
                .tactile3DInnerBevel(cornerRadius = 16.dp, isDark = isDark)
                .padding(13.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = titleColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .shadow(elevation = 4.dp, shape = badgeShape)
                            .clip(badgeShape)
                            .background(brush = Brush.verticalGradient(colors = badgeGradient))
                            .border(width = 1.dp, color = badgeBorderColor, shape = badgeShape)
                            .tactile3DInnerBevel(cornerRadius = 10.dp, isDark = false, highlightAlpha = 0.45f, shadowAlpha = 0.22f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = valueColor,
                    fontSize = 19.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(3.dp))

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
