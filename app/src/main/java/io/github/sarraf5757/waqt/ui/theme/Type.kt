// Typography helpers layered on the default Material 3 type scale

package io.github.sarraf5757.waqt.ui.theme

import androidx.compose.ui.text.TextStyle

/** Tabular (monospaced-width) digits so clock times line up without a monospace font */
private val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")

/** Returns `style` with tabular digits enabled */
fun tabular(style: TextStyle): TextStyle {
    return style.merge(TabularNumbers)
}
