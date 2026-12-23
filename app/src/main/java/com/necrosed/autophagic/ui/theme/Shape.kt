package com.necrosed.autophagic.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Small radii: instrument, not toy. Full pills only for nav indicator / buttons.
val AutophagicShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),   // treemap tiles
    small      = RoundedCornerShape(4.dp),   // chips, badges
    medium     = RoundedCornerShape(6.dp),   // cards
    large      = RoundedCornerShape(8.dp),   // sheets, dialogs
    extraLarge = RoundedCornerShape(12.dp),
)
