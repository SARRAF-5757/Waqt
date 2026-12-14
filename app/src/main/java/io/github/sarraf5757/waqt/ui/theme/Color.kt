// Accent color options; each option's color is both the swatch and the Material 3 seed

package io.github.sarraf5757.waqt.ui.theme

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import io.github.sarraf5757.waqt.R

val DefaultSeedColor = Color(0xFF007AFF)

/** One selectable accent: label, stored key, and seed color */
data class ThemeColorOption(
    @StringRes val nameRes: Int,
    val key: String,
    val color: Color,
)

val THEME_ACCENT_OPTIONS = listOf(
    ThemeColorOption(R.string.color_gray, "#555555", Color(0xFF555555)),
    ThemeColorOption(R.string.color_purple, "#AF52DE", Color(0xFFAF52DE)),
    ThemeColorOption(R.string.color_blue, "#007AFF", Color(0xFF007AFF)),
    ThemeColorOption(R.string.color_teal, "#5AC8FA", Color(0xFF5AC8FA)),
    ThemeColorOption(R.string.color_green, "#34C759", Color(0xFF34C759)),
    ThemeColorOption(R.string.color_yellow, "#FFCC00", Color(0xFFFFCC00)),
    ThemeColorOption(R.string.color_red, "#FF3B30", Color(0xFFFF3B30)),
)

/** Seed color for a stored theme key; unknown keys fall back to the default blue */
fun seedColorFor(key: String): Color {
    for (option in THEME_ACCENT_OPTIONS) {
        if (option.key.equals(key, ignoreCase = true)) return option.color
    }
    // Not a preset: try to read it as "#RRGGBB"
    return try {
        Color(key.toColorInt())
    } catch (e: IllegalArgumentException) {
        DefaultSeedColor
    }
}
