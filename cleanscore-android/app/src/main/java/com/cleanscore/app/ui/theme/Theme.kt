package com.cleanscore.app.ui.theme

import android.app.Activity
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.cleanscore.app.data.AppSettings

/** Extra semantic colors Material 3 doesn't model directly. */
@Immutable
data class CleanColors(
    val border: Color,
    val leader: Color,
    val onLeader: Color,
    val muted: Color,
    val isDark: Boolean,
    val positive: Color,
    val negative: Color,
)

val LocalCleanColors = staticCompositionLocalOf {
    CleanColors(
        border = Themes.Obsidian.border, leader = Themes.Obsidian.accent, onLeader = Themes.Obsidian.onAccent,
        muted = Themes.Obsidian.textMuted, isDark = true, positive = Color(0xFF34D399), negative = Color(0xFFF87171),
    )
}

object CleanTheme {
    val colors: CleanColors @Composable get() = LocalCleanColors.current
}

private fun ThemeSpec.toColorScheme(): ColorScheme {
    val surfaceHigh = text.copy(alpha = 0.06f).compositeOver(surface)
    val surfaceHighest = text.copy(alpha = 0.10f).compositeOver(surface)
    val container = accent.copy(alpha = if (isDark) 0.22f else 0.14f).compositeOver(surface)
    return if (isDark) {
        darkColorScheme(
            primary = accent, onPrimary = onAccent,
            primaryContainer = container, onPrimaryContainer = text,
            secondary = accent, onSecondary = onAccent,
            secondaryContainer = surfaceHighest, onSecondaryContainer = text,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = text,
            surface = background, onSurface = text,
            surfaceVariant = surface, onSurfaceVariant = textMuted,
            surfaceContainerLowest = background, surfaceContainerLow = surface,
            surfaceContainer = surface, surfaceContainerHigh = surfaceHigh, surfaceContainerHighest = surfaceHighest,
            surfaceBright = surfaceHigh, surfaceDim = background,
            outline = border, outlineVariant = border,
            error = Color(0xFFF87171), onError = Color(0xFF2B0505),
            inverseSurface = text, inverseOnSurface = background, inversePrimary = accent,
        )
    } else {
        lightColorScheme(
            primary = accent, onPrimary = onAccent,
            primaryContainer = container, onPrimaryContainer = text,
            secondary = accent, onSecondary = onAccent,
            secondaryContainer = surfaceHighest, onSecondaryContainer = text,
            tertiary = accent, onTertiary = onAccent,
            background = background, onBackground = text,
            surface = background, onSurface = text,
            surfaceVariant = surface, onSurfaceVariant = textMuted,
            surfaceContainerLowest = surface, surfaceContainerLow = surface,
            surfaceContainer = surface, surfaceContainerHigh = surfaceHigh, surfaceContainerHighest = surfaceHighest,
            surfaceBright = surface, surfaceDim = background,
            outline = border, outlineVariant = border,
            error = Color(0xFFB42318), onError = Color.White,
            inverseSurface = text, inverseOnSurface = background, inversePrimary = accent,
        )
    }
}

private val AppTypography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black, fontFeatureSettings = "tnum"),
        displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelLarge = base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Tabular-figure style for all scores so rolling digits never jitter horizontally. */
fun scoreStyle(size: Int, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontSize = size.sp, fontWeight = weight, fontFeatureSettings = "tnum")

@Composable
fun CleanScoreTheme(settings: AppSettings, isPro: Boolean, content: @Composable () -> Unit) {
    val requested = Themes.byId(settings.themeId)
    // Never leave a non-Pro user stuck on a Pro theme (e.g. after a refund): fall back silently.
    val spec = if (requested.isPro && !isPro) Themes.Obsidian else requested
    val systemDark = isSystemInDarkTheme()
    val context = LocalContext.current

    val useDynamic = settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val scheme: ColorScheme
    val clean: CleanColors
    if (useDynamic) {
        scheme = if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        clean = CleanColors(
            border = scheme.outlineVariant,
            leader = scheme.tertiary,
            onLeader = scheme.onTertiary,
            muted = scheme.onSurfaceVariant,
            isDark = systemDark,
            positive = if (systemDark) Color(0xFF34D399) else Color(0xFF047857),
            negative = if (systemDark) Color(0xFFF87171) else Color(0xFFB42318),
        )
    } else {
        scheme = spec.toColorScheme()
        clean = CleanColors(
            border = spec.border,
            leader = spec.accent,
            onLeader = spec.onAccent,
            muted = spec.textMuted,
            isDark = spec.isDark,
            positive = if (spec.isDark) Color(0xFF34D399) else Color(0xFF047857),
            negative = if (spec.isDark) Color(0xFFF87171) else Color(0xFFB42318),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val lightBars = scheme.background.luminance() > 0.5f
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
    }

    CompositionLocalProvider(LocalCleanColors provides clean) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
