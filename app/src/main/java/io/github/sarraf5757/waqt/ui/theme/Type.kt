// Typography helpers layered on the default Material 3 type scale

package io.github.sarraf5757.waqt.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily

/** Tabular (monospaced-width) digits so clock times line up without a monospace font */
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

/** Returns `style` with tabular digits enabled */
fun tabular(style: TextStyle): TextStyle {
    return style.merge(TabularNumbers)
}

/**
 * The Material 3 type scale with every role switched to `fontFamily`.
 * `null` keeps the system font. Each role is listed explicitly so nothing is missed.
 */
fun typographyWithFont(fontFamily: FontFamily?): Typography {
    val base = Typography()
    if (fontFamily == null) return base
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily),
    )
}
