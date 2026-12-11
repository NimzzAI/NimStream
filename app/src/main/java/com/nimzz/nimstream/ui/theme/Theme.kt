package com.nimzz.nimstream.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.remember
import android.app.ActivityManager
import android.content.Context
import com.nimzz.nimstream.ui.components.LocalBlurEnabled
import com.nimzz.nimstream.ui.components.blurEnabled
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nimzz.nimstream.R
import com.nimzz.nimstream.data.local.AppSettings
import com.nimzz.nimstream.data.local.ThemeMode

/**
 * NimStream's design tokens. The palette comes from the logo: one cyan accent on cool charcoal
 * surfaces. Every surface and accent is referenced through its Material role, never hard-coded in
 * screens. Dynamic colour remains an opt-in setting; the fixed scheme is the default.
 */
internal val LightScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF006972),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF9EF0F8),
    onPrimaryContainer = Color(0xFF002023),
    secondary = Color(0xFF4A6366),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCDE7EA),
    onSecondaryContainer = Color(0xFF051F22),
    tertiary = Color(0xFF745B00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDF93),
    onTertiaryContainer = Color(0xFF241A00),
    background = Color(0xFFF6FAFB),
    onBackground = Color(0xFF171C1E),
    surface = Color(0xFFF6FAFB),
    onSurface = Color(0xFF171C1E),
    surfaceVariant = Color(0xFFDBE4E6),
    onSurfaceVariant = Color(0xFF3F484A),
    surfaceTint = Color(0xFF006972),
    inverseSurface = Color(0xFF2C3133),
    inverseOnSurface = Color(0xFFECF1F2),
    inversePrimary = Color(0xFF2AE0EC),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF6F797B),
    outlineVariant = Color(0xFFBFC8CA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFF6FAFB),
    surfaceDim = Color(0xFFD6DBDC),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F5F6),
    surfaceContainer = Color(0xFFEAEFF0),
    surfaceContainerHigh = Color(0xFFE4E9EA),
    surfaceContainerHighest = Color(0xFFDEE3E5),
)

internal val DarkScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFF2AE0EC),
    onPrimary = Color(0xFF00363A),
    primaryContainer = Color(0xFF00474D),
    onPrimaryContainer = Color(0xFF8CF4FA),
    secondary = Color(0xFFA7C9CD),
    onSecondary = Color(0xFF0F3236),
    secondaryContainer = Color(0xFF26393C),
    onSecondaryContainer = Color(0xFFCBE7EA),
    tertiary = Color(0xFFE9C46A),
    onTertiary = Color(0xFF3F2E00),
    tertiaryContainer = Color(0xFF5A4300),
    onTertiaryContainer = Color(0xFFFFE08B),
    background = Color(0xFF14171B),
    onBackground = Color(0xFFE3E8EB),
    surface = Color(0xFF14171B),
    onSurface = Color(0xFFE3E8EB),
    surfaceVariant = Color(0xFF2E343B),
    onSurfaceVariant = Color(0xFFA9B3BA),
    surfaceTint = Color(0xFF2AE0EC),
    inverseSurface = Color(0xFFE3E8EB),
    inverseOnSurface = Color(0xFF22262B),
    inversePrimary = Color(0xFF006972),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF6F7B83),
    outlineVariant = Color(0xFF2F363D),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF323840),
    surfaceDim = Color(0xFF14171B),
    surfaceContainerLowest = Color(0xFF101317),
    surfaceContainerLow = Color(0xFF181C21),
    surfaceContainer = Color(0xFF1D2127),
    surfaceContainerHigh = Color(0xFF252A30),
    surfaceContainerHighest = Color(0xFF2E343B),
)

private fun ColorScheme.toAmoled() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceDim = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0E1114),
    surfaceContainer = Color(0xFF14181C),
    surfaceContainerHigh = Color(0xFF1B2025),
    surfaceContainerHighest = Color(0xFF242A30),
)

/** Plus Jakarta Sans, bundled with the app (OFL): rounder and more open than Roboto, which suits anime and manga covers. */
private val Jakarta = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

/**
 * One family, weight does the hierarchy: display and headlines are ExtraBold with tight tracking, titles and
 * labels SemiBold, body regular. Material 3 Expressive's emphasized type, in the app's own face.
 */
private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
        displayMedium = displayMedium.copy(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
        displaySmall = displaySmall.copy(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em),
        headlineLarge = headlineLarge.copy(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em),
        headlineMedium = headlineMedium.copy(fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em),
        headlineSmall = headlineSmall.copy(fontFamily = Jakarta, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
        titleLarge = titleLarge.copy(fontFamily = Jakarta, fontWeight = FontWeight.Bold),
        titleMedium = titleMedium.copy(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontFamily = Jakarta),
        bodyMedium = bodyMedium.copy(fontFamily = Jakarta),
        bodySmall = bodySmall.copy(fontFamily = Jakarta),
        labelLarge = labelLarge.copy(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(fontFamily = Jakarta, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp),
    )
}

/** Expressive shape scale: pill buttons/chips come from component defaults; 20dp cards, 28dp dialogs. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** Whether the app is currently in dark mode, so content-seeded subtrees (anime colour) can match. */
val LocalNimDark = compositionLocalOf { true }

/**
 * Material 3 Expressive motion, straight from the design system: spatial transitions use its light
 * spring bounce, colour/opacity effects its short easing curves. Supplied app-wide through the
 * theme so every Material component shares the same motion.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NimTheme(settings: AppSettings = AppSettings(), content: @Composable () -> Unit) {
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val context = LocalContext.current
    val base = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkScheme
        else -> LightScheme
    }
    val scheme = if (dark && settings.amoledBlack) base.toAmoled() else base

    val lowRam = remember(context) { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    val blur = blurEnabled(settings.reduceTransparency, lowRam, Build.VERSION.SDK_INT)

    CompositionLocalProvider(LocalNimDark provides dark, LocalBlurEnabled provides blur) {
        // MaterialExpressiveTheme defaults to MotionScheme.expressive(), which gives every
        // component the expressive spring, emphasized type and expressive component metrics.
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
