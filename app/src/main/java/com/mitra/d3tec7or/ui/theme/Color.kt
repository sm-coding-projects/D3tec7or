package com.mitra.d3tec7or.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * D3tec7or palette — inspired by the dumemearts.com aesthetic:
 * a dark "lab" canvas with vibrant accents and a hazard-tape warning motif.
 *
 * Single source of truth for color. Screens must never hardcode hex values;
 * they read these tokens (severity decides which one).
 */

// --- Canvas / surfaces (dark base) ---
val CanvasBlack       = Color(0xFF0D0D0F) // app background
val SurfaceDark       = Color(0xFF16161A) // cards, sheets
val SurfaceElevated   = Color(0xFF1F1F25) // elevated/pressed surfaces
val OutlineDim        = Color(0xFF2C2C34) // hairlines, dividers

// --- Text ---
val Cream             = Color(0xFFF4F1E8) // primary text (warm off-white)
val TextMuted         = Color(0xFF9A988F) // secondary text
val TextFaint         = Color(0xFF65645E) // hints, disabled

// --- Brand accents (the "vibrant & colorful") ---
val AcidLime          = Color(0xFFC4F542) // primary accent + SAFE
val ElectricViolet    = Color(0xFF7C5CFF) // secondary accent
val CyanGlow          = Color(0xFF38E1D6) // tertiary / info highlights

// --- Severity (drive the risk dial + badges) ---
val SafeLime          = Color(0xFFC4F542) // SAFE
val CautionAmber      = Color(0xFFFFB020) // CAUTION (also the hazard-tape stripe)
val DangerRed         = Color(0xFFFF3B3B) // DANGER
val HazardStripeDark  = Color(0xFF111111) // the dark band in hazard tape

// --- On-color text (for buttons/badges that use accents as background) ---
val OnAccentDark      = Color(0xFF0D0D0F) // dark text on lime/amber fills
val OnDangerLight     = Color(0xFFFFF5F5) // light text on red fills

/**
 * Maps a 0–100 risk score to its severity color.
 * 0–33 SAFE · 34–66 CAUTION · 67–100 DANGER
 */
fun riskColor(score: Int): Color = when {
    score <= 33 -> SafeLime
    score <= 66 -> CautionAmber
    else        -> DangerRed
}
