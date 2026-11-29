package com.cleanscore.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** A complete curated table theme. */
data class ThemeSpec(
    val id: String,
    val name: String,
    val isPro: Boolean,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val border: Color,
    val text: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
)

object Themes {
    val Obsidian = ThemeSpec(
        id = "obsidian", name = "Tactile Obsidian", isPro = false, isDark = true,
        background = Color(0xFF121417), surface = Color(0xFF1C2026), border = Color(0xFF2C323B),
        text = Color(0xFFF3F4F6), textMuted = Color(0xFF9AA3AF),
        accent = Color(0xFFF5A623), onAccent = Color(0xFF1A1205),
    )
    val Alabaster = ThemeSpec(
        id = "alabaster", name = "Warm Alabaster", isPro = false, isDark = false,
        background = Color(0xFFF6F5F0), surface = Color(0xFFFFFFFF), border = Color(0xFFE2E0D8),
        text = Color(0xFF181A1F), textMuted = Color(0xFF5F6168),
        accent = Color(0xFF1B7F5C), onAccent = Color(0xFFFFFFFF),
    )
    val CasinoFelt = ThemeSpec(
        id = "felt", name = "Casino Felt", isPro = true, isDark = true,
        background = Color(0xFF0F291E), surface = Color(0xFF173B2C), border = Color(0xFF24503D),
        text = Color(0xFFF1F5EF), textMuted = Color(0xFFA7BFB2),
        accent = Color(0xFFEAB308), onAccent = Color(0xFF1C1500),
    )
    val MidnightOled = ThemeSpec(
        id = "oled", name = "Midnight OLED", isPro = true, isDark = true,
        background = Color(0xFF000000), surface = Color(0xFF121212), border = Color(0xFF242424),
        text = Color(0xFFF5F5F5), textMuted = Color(0xFF9E9E9E),
        accent = Color(0xFF38BDF8), onAccent = Color(0xFF00131D),
    )
    val Walnut = ThemeSpec(
        id = "walnut", name = "Walnut Wood", isPro = true, isDark = true,
        background = Color(0xFF1E1611), surface = Color(0xFF2B2019), border = Color(0xFF3F3026),
        text = Color(0xFFF5EDE6), textMuted = Color(0xFFBBA899),
        accent = Color(0xFFD97706), onAccent = Color(0xFF1E0F00),
    )
    val Blueprint = ThemeSpec(
        id = "blueprint", name = "Tournament Blueprint", isPro = true, isDark = true,
        background = Color(0xFF0F172A), surface = Color(0xFF1E293B), border = Color(0xFF334155),
        text = Color(0xFFF1F5F9), textMuted = Color(0xFF94A3B8),
        accent = Color(0xFF60A5FA), onAccent = Color(0xFF04172F),
    )

    val all = listOf(Obsidian, Alabaster, CasinoFelt, MidnightOled, Walnut, Blueprint)
    fun byId(id: String) = all.firstOrNull { it.id == id } ?: Obsidian
}

/** Colorblind-considerate player swatches with contrast-checked foreground text. */
data class PlayerSwatch(val name: String, val hex: String) {
    val color: Color = parseHex(hex)
    val onColor: Color = onColorFor(color)
}

object PlayerPalette {
    val swatches = listOf(
        PlayerSwatch("Coral Red", "#FF5A5F"),
        PlayerSwatch("Electric Cobalt", "#3B82F6"),
        PlayerSwatch("Emerald Mint", "#10B981"),
        PlayerSwatch("Marigold", "#F59E0B"),
        PlayerSwatch("Orchid Purple", "#A855F7"),
        PlayerSwatch("Cyan Teal", "#06B6D4"),
        PlayerSwatch("Tangerine", "#F97316"),
        PlayerSwatch("Rose Pink", "#EC4899"),
        PlayerSwatch("Indigo", "#6366F1"),
        PlayerSwatch("Lime", "#84CC16"),
        PlayerSwatch("Crimson", "#E11D48"),
        PlayerSwatch("Sky", "#0EA5E9"),
    )

    fun forIndex(index: Int) = swatches[index.mod(swatches.size)]

    /** Picks the first swatch not already used (wraps once all 12 are taken). */
    fun nextUnused(used: Collection<String>): PlayerSwatch =
        swatches.firstOrNull { s -> used.none { it.equals(s.hex, ignoreCase = true) } } ?: forIndex(used.size)
}

fun parseHex(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Color(0xFF3B82F6))

private fun contrast(a: Color, b: Color): Double {
    val la = a.luminance() + 0.05
    val lb = b.luminance() + 0.05
    return if (la > lb) (la / lb).toDouble() else (lb / la).toDouble()
}

/** Whichever of near-black / white gives the higher WCAG contrast ratio on [background]. */
fun onColorFor(background: Color): Color {
    val dark = Color(0xFF111318)
    val light = Color.White
    return if (contrast(background, dark) >= contrast(background, light)) dark else light
}
