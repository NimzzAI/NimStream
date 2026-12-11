package com.nimzz.nimstream.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Two accents that sit outside the Material roles because each carries one meaning only:
 * ember is the daily streak, gold marks the app owner. Nothing else in the app uses them.
 */
object NimExtra {
    val Ember = Color(0xFFFF8A3D)
    val EmberDeep = Color(0xFFFF5A1F)
    val EmberGlow = Color(0xFFFFC46B)

    val Gold = Color(0xFFF2CF7A)
    val GoldDeep = Color(0xFFB8860B)
    val GoldLight = Color(0xFFFFF1C2)

    val EmberBrush: Brush get() = Brush.linearGradient(listOf(EmberDeep, Ember, EmberGlow))
    val GoldBrush: Brush get() = Brush.linearGradient(listOf(GoldDeep, Gold, GoldLight, Gold, GoldDeep))
}
