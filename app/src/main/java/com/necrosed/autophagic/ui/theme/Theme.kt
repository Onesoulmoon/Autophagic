package com.necrosed.autophagic.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ─── FIXED SCHEME (violet seed, near-black surfaces) ────────────
private val AutoDarkScheme = darkColorScheme(
    primary              = AutoGreen,
    onPrimary            = AutoVoid,
    primaryContainer     = Color(0xFF2B2447),
    onPrimaryContainer   = AutoGreenHi,
    secondary            = AutoAccum,
    onSecondary          = AutoVoid,
    secondaryContainer   = AutoAccumVeil,
    onSecondaryContainer = AutoAccumHi,
    tertiary             = AutoRedundant,
    onTertiary           = AutoVoid,
    tertiaryContainer    = AutoRedVeil,
    onTertiaryContainer  = AutoRedundant,
    error                = AutoCritical,
    onError              = AutoPaper,
    errorContainer       = AutoCritVeil,
    onErrorContainer     = AutoCritHi,
    background           = AutoVoid,
    onBackground         = AutoPaper,
    surface              = AutoSurface,
    onSurface            = AutoPaper,
    surfaceVariant       = AutoSurfaceMid,
    onSurfaceVariant     = AutoIvory,
    surfaceTint          = AutoGreen,
    outline              = AutoLineActive,
    outlineVariant       = AutoLineMid,
    scrim                = Color.Black,
    // Tonal depth instead of shadows
    surfaceContainerLowest  = AutoVoid,
    surfaceContainerLow     = Color(0xFF0E0D13),
    surfaceContainer        = AutoSurface,
    surfaceContainerHigh    = AutoSurfaceMid,
    surfaceContainerHighest = AutoSurfaceHi,
    inverseSurface          = AutoPaper,
    inverseOnSurface        = AutoVoid,
    inversePrimary          = AutoGreenDim,
)

// Optional light scheme (only used if you later add a theme-mode setting).
private val AutoLightScheme = lightColorScheme(
    primary = Color(0xFF5B4F82), onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF), onPrimaryContainer = Color(0xFF1B1433),
    background = Color(0xFFFBF9FD), surface = Color(0xFFFBF9FD),
    error = Color(0xFF9A5C55),
)

// ─── M3 TYPE SCALE (sans for UI; mono roles stay in Type.kt) ────
private val Sans = FontFamily.SansSerif
val AutophagicTypography = Typography(
    headlineSmall  = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge     = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium    = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    titleSmall     = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    bodyLarge      = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal,   fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium     = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal,   fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall      = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal,   fontSize = 11.sp, lineHeight = 16.sp),
    labelLarge     = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.1.sp),
    labelMedium    = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
    labelSmall     = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium,   fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp),
)

/**
 * @param useSystemColors  Wallpaper-derived (Material You) chrome. Off by default so the
 *                         violet identity is the default look. Wire to a DataStore pref later.
 * @param followSystemDark Only matters with useSystemColors / light scheme; the default
 *                         look is always the dark instrument scheme.
 *
 * Data colors (treemap categories) are NEVER dynamic: see LocalAutophagicColors.
 */
@Composable
fun AutophagicTheme(
    useSystemColors: Boolean = false,
    followSystemDark: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = if (followSystemDark) isSystemInDarkTheme() else true
    val context = LocalContext.current

    val scheme: ColorScheme = when {
        useSystemColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> AutoDarkScheme
        else -> AutoLightScheme
    }

    CompositionLocalProvider(LocalAutophagicColors provides DefaultAutophagicColors) {
        MaterialTheme(
            colorScheme = scheme,
            typography  = AutophagicTypography,
            shapes      = AutophagicShapes,
            content     = content,
        )
    }
}

/** Convenience: `AutophagicTheme.data.video` inside composables. */
object AutophagicTheme {
    val data: AutophagicColors
        @Composable get() = LocalAutophagicColors.current
}
