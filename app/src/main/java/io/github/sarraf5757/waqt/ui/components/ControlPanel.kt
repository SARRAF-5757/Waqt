// Raised container that groups a screen's controls so content scrolls behind a visible edge

package io.github.sarraf5757.waqt.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Space between the panel & its neighbours (the navigation bar, the first or last card) */
val CONTROL_PANEL_GAP = 16.dp

/** The panel's shape */
@Composable
fun controlPanelShape(): CornerBasedShape {
    return MaterialTheme.shapes.extraLarge
}

/** The panel's shape with square bottom corners, for clipping content that scrolls under a top-pinned panel */
@Composable
fun controlPanelTopShape(): Shape {
    return controlPanelShape().copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
}

/** The panel's shape with square top corners, for clipping content that scrolls under a bottom-floating panel */
@Composable
fun controlPanelBottomShape(): Shape {
    return controlPanelShape().copy(topStart = CornerSize(0.dp), topEnd = CornerSize(0.dp))
}

/**
 * Rounded surface one tone above the cards, with a soft shadow.
 * `onHeightChanged` reports the measured height so the screen can pad its scrolling content
 */
@Composable
fun ControlPanel(
    modifier: Modifier = Modifier,
    onHeightChanged: (Dp) -> Unit = {},
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size -> onHeightChanged((size.height / density.density).dp) },   // px to dp
        shape = controlPanelShape(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 3.dp,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
