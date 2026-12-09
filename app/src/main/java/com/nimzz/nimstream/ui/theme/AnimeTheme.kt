package com.nimzz.nimstream.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color

/**
 * Detail, player and manga screens keep the app palette so the cyan brand colour stays consistent
 * everywhere. The seed parameter is kept so call sites stay unchanged.
 */
@Composable
fun AnimeTheme(@Suppress("UNUSED_PARAMETER") seed: Color?, content: @Composable () -> Unit) {
    content()
}

/** No poster colour is extracted any more, so no image is decoded; the state stays null. */
@Composable
fun rememberAnimeSeed(@Suppress("UNUSED_PARAMETER") imageUrl: String?): State<Color?> =
    remember { mutableStateOf<Color?>(null) }
