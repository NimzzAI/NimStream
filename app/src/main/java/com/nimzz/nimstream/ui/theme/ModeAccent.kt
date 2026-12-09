package com.nimzz.nimstream.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** The four primary roles a mode may override; everything else in the scheme stays as is. */
data class AccentColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
)

private val MangaDark = AccentColors(Color(0xFFF2C45A), Color(0xFF3B2A00), Color(0xFF5A4300), Color(0xFFFFE08B))
private val MangaLight = AccentColors(Color(0xFF7A5A00), Color(0xFFFFFFFF), Color(0xFFFFDF93), Color(0xFF261A00))

/** Anime keeps the base cyan (null); Manga shifts the primary roles to amber. */
fun modeAccent(reading: Boolean, dark: Boolean): AccentColors? =
    if (!reading) null else if (dark) MangaDark else MangaLight

fun ColorScheme.withAccent(accent: AccentColors?): ColorScheme =
    if (accent == null) this else copy(
        primary = accent.primary,
        onPrimary = accent.onPrimary,
        primaryContainer = accent.primaryContainer,
        onPrimaryContainer = accent.onPrimaryContainer,
    )
