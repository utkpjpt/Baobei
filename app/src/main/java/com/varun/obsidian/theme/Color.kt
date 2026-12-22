package com.varun.obsidian.theme

import androidx.compose.ui.graphics.Color

// ── Brand ─────────────────────────────────────────────────────────────────────
val MoltenOrange    = Color(0xFFAEA69B)
val MoltenOrangeAlt = Color(0xFFC2BAAE) // slightly lighter
val AccentLight     = Color(0xFFF0EBE1) // very light
val AccentDark      = Color(0xFF8A8275) // darker shade

// ── Surface Tokens (Dark - Same-Hue Warm Obsidian) ────────────────────────────
val Surface0 = Color(0xFF0B0A09)  // Deepest warm obsidian canvas
val Surface1 = Color(0xFF141311)  // Cards, bottom nav bar
val Surface2 = Color(0xFF1D1B18)  // Elevated cards, search row bg
val Surface3 = Color(0xFF272420)  // Highest-elevation surfaces (drawers, sheets)

// ── Surface Tokens (Light - Same-Hue Warm Stone, WCAG AA Verified) ────────────
val SurfaceLight0 = Color(0xFFF7F5F1)
val SurfaceLight1 = Color(0xFFFFFFFF)
val SurfaceLight2 = Color(0xFFEEEBE5)
val SurfaceLight3 = Color(0xFFE3DFD7)

// ── Text / Content ────────────────────────────────────────────────────────────
val TextPrimaryDark    = Color(0xFFFAF9F7)
val TextSecondaryDark  = Color(0xFFBDB7AE)
val TextMutedDark      = Color(0xFF8C857B)
val TextDisabledDark   = Color(0xFF4F4B45)

val TextPrimaryLight   = Color(0xFF161412)
val TextSecondaryLight = Color(0xFF4F4A43)
val TextMutedLight     = Color(0xFF756E65)
val TextDisabledLight  = Color(0xFFC4BFB6)

// ── Borders / Dividers ────────────────────────────────────────────────────────
val BorderDark    = Color(0xFF23211E)
val BorderDarkAlt = Color(0xFF312E29)
val DividerLight  = Color(0xFFE1DDD5)

// ── Semantic ──────────────────────────────────────────────────────────────────
val SuccessGreen  = Color(0xFF2ECC71)
val ErrorRed      = Color(0xFFFF4D4F)
val LiveIndicator = Color(0xFFFF3B30)
val BackgroundDark      = Surface0
val BackgroundLight     = SurfaceLight0
val BackgroundElevatedDark = Surface3
val BackgroundSecondaryLight = SurfaceLight1

// ── Category Gradient Palette ─────────────────────────────────────────────────
val GradientAStart = Color(0xFF7B5CFA)
val GradientAEnd   = Color(0xFF4A3FE0)
val GradientBStart = Color(0xFFB14FE0)
val GradientBEnd   = Color(0xFF6A3FD8)
val GradientCStart = Color(0xFFFF7A59)
val GradientCEnd   = Color(0xFFFF3D68)
val GradientDStart = Color(0xFF11998E)
val GradientDEnd   = Color(0xFF38EF7D)
val GradientEStart = Color(0xFFFF416C)
val GradientEEnd   = Color(0xFFFF4B2B)
val GradientFStart = Color(0xFF1CB5E0)
val GradientFEnd   = Color(0xFF000046)

// ── Player Dynamic Background ─────────────────────────────────────────────────
val PlayerGradientTop    = Color(0xFF121212)
val PlayerGradientBottom = Surface0

// ── Elevation Shadow Colors ────────────────────────────────────────────────────
val ShadowBlack = Color(0xFF000000)
val ShadowBrand = MoltenOrange
