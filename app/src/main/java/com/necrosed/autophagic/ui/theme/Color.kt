package com.necrosed.autophagic.ui.theme

import androidx.compose.ui.graphics.Color

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — COLOR SYSTEM
// PARADIGM: CELLULAR / MICROSCOPIC LABORATORY
//           Dark microscope slide + biochemical instrumentation
//           Living system / metabolic / teal-green
//
// From spec:
//   BACKGROUND   #070A09   near-black with cellular green undertone
//   SURFACE      #111614   dark panel — slide tray
//   TEXT         #D5D9D0   cool off-white — label tape
//   AUTOPHAGIC   #7E9B86   signature cyan-green — living system
//   BIOLOGICAL   #789C91   variant biological teal
//   ACTIVE       #A6B99B   brighter — active biomass
//   ACCUMULATION #A58B60   amber-ochre — accumulated/dormant mass
//   CRITICAL     #9A5C55   muted red — waste/critical
//
// The contrast with NECROWARE:
//   NECROWARE  — dead thing / forensic / olive / cold storage
//   AUTOPHAGIC — living system / cellular / teal / metabolic
// ═══════════════════════════════════════════════════════════════

// ─── FOUNDATION ─────────────────────────────────────────────────
val AutoVoid        = Color(0xFF070A09)
val AutoSurface     = Color(0xFF111614)
val AutoSurfaceMid  = Color(0xFF181C1A)
val AutoSurfaceHi   = Color(0xFF1F2420)

// ─── CELL LABEL TEXT ────────────────────────────────────────────
val AutoPaper       = Color(0xFFD5D9D0)
val AutoIvory       = Color(0xFFADB5A8)
val AutoGray        = Color(0xFF7A8078)
val AutoGrayDim     = Color(0xFF525750)
val AutoGhost       = Color(0xFF323530)

// ─── AUTOPHAGIC GREEN (Signature) ───────────────────────────────
// Desaturated cyan-green. The color of biological staining agents,
// cell membrane visualization, living tissue under UV illumination.
val AutoGreen       = Color(0xFF7E9B86)   // Signature
val AutoGreenHi     = Color(0xFFA6B99B)   // ACTIVE biomass
val AutoGreenDim    = Color(0xFF4A6050)   // Dim accent
val AutoGreenVeil   = Color(0xFF0C1410)   // Active veil bg
val AutoBio         = Color(0xFF789C91)   // Biological variant (STABLE)

// ─── ACCUMULATION (DORMANT / aging mass) ────────────────────────
// Amber-ochre. The color of organic matter sitting too long —
// biological samples past their observation window, yellowing slides.
val AutoAccum       = Color(0xFFA58B60)   // DORMANT / ACCUMULATION
val AutoAccumHi     = Color(0xFFC4A878)   // Bright accumulation
val AutoAccumVeil   = Color(0xFF1A1508)   // Accumulation veil

// ─── REDUNDANT (Duplicate mass) ─────────────────────────────────
// Slightly cooler than accumulation — redundant cells
val AutoRedundant   = Color(0xFF8A9E96)   // REDUNDANT mass
val AutoRedVeil     = Color(0xFF0C1614)   // Redundant veil

// ─── CRITICAL / WASTE ───────────────────────────────────────────
// Muted red. Cellular waste product. Metabolic byproduct.
val AutoCritical    = Color(0xFF9A5C55)   // WASTE / critical
val AutoCritHi      = Color(0xFFBD7570)   // Bright critical
val AutoCritVeil    = Color(0xFF1A0C0A)   // Critical veil

// ─── BORDERS ────────────────────────────────────────────────────
val AutoLine        = Color(0xFF1A201C)
val AutoLineMid     = Color(0xFF252E28)
val AutoLineActive  = Color(0xFF344038)

// ─── MASS CLASS COLOR MAP ───────────────────────────────────────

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
