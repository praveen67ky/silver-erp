package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// === LIGHT MODE COLOR CODES ===
val IvoryBackground = Color(0xFFF7F2E4)        // App Background (Warm Ivory Cream)
val IvorySurface = Color(0xFFFCF9F0)           // Card Surface (Soft Parchment Cream)
val IvorySurfaceVariant = Color(0xFFF0E8D4)    // Soft Warm Tint
val IvoryBottomBar = Color(0xFFFAF5E8)         // Light Bottom Bar Surface
val HeritageCharcoal = Color(0xFF1A1A1E)       // Top Header & Floating Action Button (Deep Obsidian Charcoal)
val GoldLightPrimary = Color(0xFFD4AF37)       // Primary Metallic Gold Accent
val SaffronLightHighlight = Color(0xFFE0922D)  // Bright Gold / Saffron Highlight
val CrimsonLightAccent = Color(0xFFC82846)     // Crimson Rose Accent
val EmeraldLightAccent = Color(0xFF1B7A4B)     // Deep Emerald Accent
val EspressoText = Color(0xFF1F1D1A)           // Primary Text (Dark Charcoal)
val WarmTaupeText = Color(0xFF6B655C)          // Muted / Secondary Text

// === DARK MODE COLOR CODES ===
val ObsidianBackground = Color(0xFF12100E)     // App Background (Deep Obsidian)
val ObsidianSurface = Color(0xFF1E1A15)        // Elevated Card Surface (Dark Bronze Charcoal)
val ObsidianSurfaceVariant = Color(0xFF28221B) // Elevated Secondary Bronze Surface
val ObsidianHeaderNav = Color(0xFF161310)      // Top Header & Nav Surface
val ObsidianBottomBar = ObsidianHeaderNav
val GoldDarkPrimary = Color(0xFFD9A738)        // Primary Metallic Gold Accent (Dark)
val SaffronDarkGlow = Color(0xFFC7771E)        // Warm Saffron / Amber Glow
val CrimsonDarkAccent = Color(0xFF9E1B32)      // Deep Crimson Accent
val EmeraldDarkAccent = Color(0xFF125E3A)      // Deep Emerald Accent
val CreamText = Color(0xFFF5EFE2)              // Primary Text (Warm Ivory)
val SandTaupeText = Color(0xFFB5AC9B)          // Muted / Secondary Text

// Supporting Metallic & Bevel Tones
val GoldChampagne = Color(0xFFF0DC9A)
val GoldBright = GoldDarkPrimary
val GoldAntique = GoldLightPrimary
val GoldRich = Color(0xFFB88E24)
val GoldHairlineLight = Color(0xFFE2CA8A)
val GoldHairlineDark = Color(0xFF7D6125)

val CrimsonBright = CrimsonLightAccent
val CrimsonPrimary = CrimsonLightAccent
val CrimsonDeep = CrimsonDarkAccent
val CrimsonDarkTheme = Color(0xFFE55B6A)

val HeritageObsidian = ObsidianBackground
val HeritageEspresso = ObsidianSurface
val HeritageCharcoalDeep = Color(0xFF111115)

// Legacy / Semantic Aliases
val SilverPrimary = HeritageCharcoal
val SilverPrimaryLight = Color(0xFF2C2C32)
val SilverSecondary = CrimsonLightAccent
val SilverTertiary = GoldLightPrimary
val SilverBackground = IvoryBackground
val SilverSurface = IvorySurface

val SilverDarkBackground = ObsidianBackground
val SilverDarkSurface = ObsidianSurface
val SilverDarkSurfaceVariant = ObsidianSurfaceVariant

val DeliveryCopper = SaffronLightHighlight
val DeliveryCopperDark = SaffronDarkGlow
val DeliveryBlue = DeliveryCopper
val DeliveryBlueDark = DeliveryCopperDark

val ReturnGreen = EmeraldLightAccent
val ReturnGreenDark = Color(0xFF34D399)

val HoldAmber = SaffronLightHighlight
val HoldAmberDark = GoldDarkPrimary

val SettlementPurple = CrimsonLightAccent
val SettlementPurpleDark = CrimsonDarkTheme
