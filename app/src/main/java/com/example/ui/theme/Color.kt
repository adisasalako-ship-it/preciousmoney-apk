package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// ROYALMONEY Premium Banking & Financial Palette
val RoyalBluePrimary = Color(0xFF192F78)      // PRIMARY COLOUR: Navy Blue (#192F78)
val RoyalNavyDeep = Color(0xFF14245E)         // SECONDARY COLOUR: Deep Navy (#14245E)
val RoyalSapphire = Color(0xFF3155B7)         // ACCENT COLOUR: Royal Blue (#3155B7)
val RoyalBlueAccent = Color(0xFF3155B7)       // ACCENT COLOUR: Royal Blue (#3155B7)
val RoyalBlueDeepAccent = Color(0xFF14245E)   // Deep Navy (#14245E)
val IceBlueHighlight = Color(0xFFDCE4FA)      // Crisp light blue highlight on navy surfaces
val RoyalBlueSoft = Color(0xFFE8ECF8)         // Soft navy tint for active pill / containers
val RoyalBlueContainerDark = Color(0xFF223C8C)

val PureWhite = Color(0xFFFFFFFF)             // CARD COLOUR: Pure White (#FFFFFF)
val LightGreyBg = Color(0xFFF7F8FC)           // BACKGROUND COLOUR: Very Light Grey (#F7F8FC)
val DarkNavyText = Color(0xFF151B2E)          // PRIMARY TEXT: Dark Navy (#151B2E)
val SlateText = Color(0xFF747B8C)             // SECONDARY TEXT: Grey (#747B8C)
val SlateSurfaceVariant = Color(0xFFEEF1F7)   // Subtle light grey inset surface
val HairlineBorder = Color(0xFFE1E4EB)        // BORDER COLOUR: Light Grey (#E1E4EB)

// Dark Mode Banking Surfaces
val MidnightBg = Color(0xFF0E1528)
val MidnightSurface = Color(0xFF151B2E)
val MidnightSurfaceVariant = Color(0xFF1E2947)
val IvoryText = Color(0xFFFFFFFF)
val MutedBlueText = Color(0xFFB8C2D9)

// Financial Status Semantics
val SuccessGreen = Color(0xFF16A34A)          // SUCCESS COLOUR: Green (#16A34A)
val SuccessGreenSoftBg = Color(0xFFE8F7EE)
val WarningAmber = Color(0xFFF59E0B)          // WARNING COLOUR: Amber (#F59E0B)
val WarningAmberText = Color(0xFFB45309)      // High-contrast Amber text for light badges
val WarningAmberSoftBg = Color(0xFFFEF3C7)
val ErrorRed = Color(0xFFDC2626)              // ERROR COLOUR: Red (#DC2626)
val ErrorRedSoftBg = Color(0xFFFEE2E2)

// Semantic Aliases mapped cleanly to Success / Warning / Error
val VerifiedBlue = SuccessGreen
val VerifiedBlueSoftBg = SuccessGreenSoftBg
val PendingBlue = WarningAmberText
val PendingBlueSoftBg = WarningAmberSoftBg
val AlertNavy = ErrorRed
val AlertNavySoftBg = ErrorRedSoftBg
