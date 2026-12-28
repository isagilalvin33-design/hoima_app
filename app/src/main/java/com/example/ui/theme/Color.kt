package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Muniverse Collect Green Palette (mapped from OKLCH tokens)
// Primary / brand green: oklch(0.55 0.15 155)
val BrandGreen = Color(0xFF0F8245)
// Dark green: oklch(0.32 0.09 158)
val DarkGreen = Color(0xFF104027)
// Pale green: oklch(0.96 0.03 155)
val PaleGreen = Color(0xFFE5F6EB)

// Page background: oklch(0.99 0.005 150)
val PageBackground = Color(0xFFF9FCF9)
// Main text: oklch(0.18 0.02 250)
val MainText = Color(0xFF111822)
val TextSecondary = Color(0xFF4B5563)

// Cards, muted surfaces, borders
val SurfaceCard = Color(0xFFFFFFFF)
// Muted surfaces: oklch(0.96 0.005 240)
val MutedSurface = Color(0xFFEEF1F4)
// Borders: oklch(0.92 0.005 240)
val BorderColor = Color(0xFFE1E5EA)

// Semantic Status Colors
// Success: oklch(0.62 0.16 155)
val SuccessGreen = Color(0xFF169E57)
val StatusConfirmedBg = PaleGreen
val StatusConfirmedFg = Color(0xFF0E6B3A)

// Warning: oklch(0.72 0.16 75)
val WarningAmber = Color(0xFFD98A16)
val StatusPendingBg = Color(0xFFFEF3C7)
val StatusPendingFg = Color(0xFF92400E)

// Partial / Info highlight
val StatusPartialBg = Color(0xFFE0F2FE)
val StatusPartialFg = Color(0xFF075985)

// Error / destructive: oklch(0.58 0.22 25)
val ErrorRed = Color(0xFFD92D20)
val StatusOverdueBg = Color(0xFFFEE4E2)
val StatusOverdueFg = Color(0xFFB42318)

val StatusNeutralBg = MutedSurface
val StatusNeutralFg = Color(0xFF475569)

// Dark mode equivalents (deep forest green & crisp slate)
val DarkBackground = Color(0xFF0B1410)
val DarkSurface = Color(0xFF111E17)
val DarkSurfaceVariant = Color(0xFF1A2D22)
val DarkOutline = Color(0xFF284233)
val DarkPrimary = Color(0xFF56C987)
val DarkOnPrimary = Color(0xFF072B17)
val DarkTextPrimary = Color(0xFFF1F5F3)
val DarkTextSecondary = Color(0xFFB2C4B9)

// Dark Semantic Status Colors (accessible contrast on DarkSurface)
val DarkStatusConfirmedBg = Color(0xFF0E3321)
val DarkStatusConfirmedFg = Color(0xFF6CE09C)
val DarkStatusPendingBg = Color(0xFF3A280A)
val DarkStatusPendingFg = Color(0xFFFCD34D)
val DarkStatusPartialBg = Color(0xFF0C2D42)
val DarkStatusPartialFg = Color(0xFF7DD3FC)
val DarkStatusOverdueBg = Color(0xFF3E1414)
val DarkStatusOverdueFg = Color(0xFFFCA5A5)
val DarkStatusNeutralBg = DarkSurfaceVariant
val DarkStatusNeutralFg = DarkTextSecondary

