package com.necrosed.autophagic.ui.theme

import androidx.compose.ui.graphics.Color

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — COLOR SYSTEM (violet / charcoal instrument)
//
// Token NAMES are unchanged from the previous teal palette so every
// existing screen keeps compiling. Only the VALUES moved:
//   AutoGreen*  -> muted violet family (signature accent)
//   AutoBio     -> blue-violet (STABLE)
// Amber (accumulation), muted red (critical) keep their hues:
// they carry meaning (dormant / waste), not brand.
// ═══════════════════════════════════════════════════════════════

// ─── FOUNDATION (charcoal, faint violet undertone) ──────────────
val AutoVoid        = Color(0xFF08070B)
val AutoSurface     = Color(0xFF121118)
val AutoSurfaceMid  = Color(0xFF18171F)
val AutoSurfaceHi   = Color(0xFF201F29)

// ─── TEXT ───────────────────────────────────────────────────────
val AutoPaper       = Color(0xFFDAD8E0)
val AutoIvory       = Color(0xFFB3B0BD)
val AutoGray        = Color(0xFF9C99A8)
val AutoGrayDim     = Color(0xFF7C7988)
val AutoGhost       = Color(0xFF55536A)

// ─── SIGNATURE VIOLET ───────────────────────────────────────────
val AutoGreen       = Color(0xFF9B8AC4)   // Signature (name kept for compat)
val AutoGreenHi     = Color(0xFFC3B6E8)   // ACTIVE
val AutoGreenDim    = Color(0xFF5B4F82)   // Dim accent
val AutoGreenVeil   = Color(0xFF14101F)   // Active veil bg
val AutoBio         = Color(0xFF8E9BC4)   // STABLE (blue-violet)

// ─── ACCUMULATION (DORMANT) ─────────────────────────────────────
val AutoAccum       = Color(0xFFA58B60)
val AutoAccumHi     = Color(0xFFC4A878)
val AutoAccumVeil   = Color(0xFF1A1508)

// ─── REDUNDANT ──────────────────────────────────────────────────
val AutoRedundant   = Color(0xFF8A9EB0)
val AutoRedVeil     = Color(0xFF0C1218)

// ─── CRITICAL / WASTE ───────────────────────────────────────────
val AutoCritical    = Color(0xFF9A5C55)
val AutoCritHi      = Color(0xFFBD7570)
val AutoCritVeil    = Color(0xFF1A0C0A)

// ─── BORDERS ────────────────────────────────────────────────────
val AutoLine        = Color(0xFF1C1B24)
val AutoLineMid     = Color(0xFF282733)
val AutoLineActive  = Color(0xFF38364A)

// ─── MASS CLASS MAP (unchanged API) ─────────────────────────────
fun massColor(massClass: String): Color = when (massClass) {
    "ACTIVE"    -> AutoGreenHi
    "STABLE"    -> AutoBio
    "DORMANT"   -> AutoAccum
    "REDUNDANT" -> AutoRedundant
    "WASTE"     -> AutoCritical
    else        -> AutoGray
}

fun massVeil(massClass: String): Color = when (massClass) {
    "ACTIVE"    -> AutoGreenVeil
    "STABLE"    -> AutoGreenVeil.copy(alpha = 0.5f)
    "DORMANT"   -> AutoAccumVeil
    "REDUNDANT" -> AutoRedVeil
    "WASTE"     -> AutoCritVeil
    else        -> Color.Transparent
}
