package com.necrosed.autophagic.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AutoColorScheme = darkColorScheme(
    primary             = AutoGreen,
    onPrimary           = AutoVoid,
    primaryContainer    = AutoGreenVeil,
    onPrimaryContainer  = AutoGreenHi,
    secondary           = AutoAccum,
    onSecondary         = AutoVoid,
    secondaryContainer  = AutoAccumVeil,
    onSecondaryContainer = AutoAccumHi,
    tertiary            = AutoRedundant,
    onTertiary          = AutoVoid,
    error               = AutoCritical,
    onError             = AutoPaper,
    errorContainer      = AutoCritVeil,
    onErrorContainer    = AutoCritHi,
    background          = AutoVoid,
    onBackground        = AutoPaper,
    surface             = AutoSurface,
    onSurface           = AutoPaper,
    surfaceVariant      = AutoSurfaceMid,
    onSurfaceVariant    = AutoIvory,
    outline             = AutoLineMid,
    outlineVariant      = AutoLine,
    scrim               = AutoVoid
)

@Composable
fun AutophagicTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = AutoColorScheme, content = content)
}
