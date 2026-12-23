package com.necrosed.autophagic.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.necrosed.autophagic.core.FileCategory

// ═══════════════════════════════════════════════════════════════
// SEMANTIC DATA COLORS — treemap / charts
//
// These mean something (video, image, archive...) so they must NOT
// follow the wallpaper. Dynamic color only touches the M3 chrome;
// this palette is provided separately via LocalAutophagicColors.
// ═══════════════════════════════════════════════════════════════

@Immutable
data class AutophagicColors(
    val video: Color,
    val image: Color,
    val audio: Color,
    val apk: Color,
    val archive: Color,
    val document: Color,
    val codeData: Color,
    val other: Color,
    val folder: Color,
    // Age ramp (recent -> old) for the Age color mode
    val ageRecent: Color,
    val ageMid: Color,
    val ageOld: Color,
    // Treemap tile chrome
    val tileGap: Color,
    val tileLabel: Color,
) {
    fun forCategory(c: FileCategory): Color = when (c) {
        FileCategory.VIDEO     -> video
        FileCategory.IMAGE     -> image
        FileCategory.AUDIO     -> audio
        FileCategory.APK       -> apk
        FileCategory.ARCHIVE   -> archive
        FileCategory.DOCUMENT  -> document
        FileCategory.CODE_DATA -> codeData
        FileCategory.OTHER     -> other
        FileCategory.FOLDER    -> folder
    }
}

// Muted, distinguishable hues at similar luminance so labels stay legible.
val DefaultAutophagicColors = AutophagicColors(
    video    = Color(0xFF8F7BD1),   // violet
    image    = Color(0xFF5FA39B),   // teal
    audio    = Color(0xFFC48A9F),   // rose
    apk      = Color(0xFFA3B36A),   // moss
    archive  = Color(0xFFC49A5C),   // amber
    document = Color(0xFF6E92C9),   // steel blue
    codeData = Color(0xFF7FB0C4),   // cyan
    other    = Color(0xFF6B6978),   // neutral
    folder   = Color(0xFF2A2938),
    ageRecent = Color(0xFFC3B6E8),
    ageMid    = Color(0xFF7C6FA8),
    ageOld    = Color(0xFF3A3552),
    tileGap   = AutoVoid,
    tileLabel = Color(0xFF0E0D13),
)

val LocalAutophagicColors = staticCompositionLocalOf { DefaultAutophagicColors }
