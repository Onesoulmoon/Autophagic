package com.necrosed.autophagic.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.necrosed.autophagic.R

// ═══════════════════════════════════════════════════════════════
// AUTOPHAGIC — TYPOGRAPHY
//
// Most monospace of the suite. This is a systems/ecology tool.
// IBM PLEX MONO handles almost everything — mass classes,
// counts, sizes, labels, cycle data.
// SPECTRAL appears once: the DIGITAL BIOMASS heading and
// organism name. The living thing deserves one serif moment.
// ═══════════════════════════════════════════════════════════════

private val GFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage   = "com.google.android.gms",
    certificates      = R.array.com_google_android_gms_fonts_certs
)

val PlexMono = FontFamily(
    Font(GoogleFont("IBM Plex Mono"), GFontProvider, FontWeight.Normal),
    Font(GoogleFont("IBM Plex Mono"), GFontProvider, FontWeight.Medium),
    Font(GoogleFont("IBM Plex Mono"), GFontProvider, FontWeight.SemiBold),
)

val Spectral = FontFamily(
    Font(GoogleFont("Spectral"), GFontProvider, FontWeight.Normal),
    Font(GoogleFont("Spectral"), GFontProvider, FontWeight.Medium),
    Font(GoogleFont("Spectral"), GFontProvider, FontWeight.Normal, FontStyle.Italic),
)

// ─── SCALE ──────────────────────────────────────────────────────

// The single serif moment — DIGITAL BIOMASS / AUTOPHAGIC wordmark
val AutoWordmark = TextStyle(
    fontFamily    = Spectral,
    fontWeight    = FontWeight.Medium,
    fontSize      = 22.sp,
    lineHeight    = 28.sp,
    letterSpacing = 1.sp,
    color         = AutoGreen
)

// Mass class headings — ACTIVE, DORMANT, REDUNDANT
val AutoMassHead = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.SemiBold,
    fontSize      = 10.sp,
    lineHeight    = 14.sp,
    letterSpacing = 3.sp
)

// Section labels
val AutoLabel = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.Normal,
    fontSize      = 9.sp,
    lineHeight    = 12.sp,
    letterSpacing = 2.sp,
    color         = AutoGrayDim
)

// Data values — file sizes, counts, percentages
val AutoData = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.Normal,
    fontSize      = 13.sp,
    lineHeight    = 18.sp,
    letterSpacing = 0.3.sp,
    color         = AutoPaper
)

// Large metric — biomass total
val AutoMetric = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.SemiBold,
    fontSize      = 28.sp,
    lineHeight    = 34.sp,
    letterSpacing = 0.sp,
    color         = AutoGreen
)

// File names, paths
val AutoFileName = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.Normal,
    fontSize      = 11.sp,
    lineHeight    = 16.sp,
    letterSpacing = 0.2.sp,
    color         = AutoPaper
)

// Badges — [REDUNDANT], [DORMANT], [WASTE]
val AutoBadge = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.SemiBold,
    fontSize      = 8.sp,
    lineHeight    = 11.sp,
    letterSpacing = 2.sp
)

// Micro — hashes, timestamps, footnotes
val AutoMicro = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.Normal,
    fontSize      = 9.sp,
    lineHeight    = 13.sp,
    letterSpacing = 0.3.sp,
    color         = AutoGrayDim
)

// Navigation
val AutoNav = TextStyle(
    fontFamily    = PlexMono,
    fontWeight    = FontWeight.Medium,
    fontSize      = 8.sp,
    lineHeight    = 11.sp,
    letterSpacing = 2.sp
)
