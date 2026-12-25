// App logo (the Waqt logo or the legacy one) tinted with the theme's primary color

package io.github.sarraf5757.waqt.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.sarraf5757.waqt.R

/** Share of the box width covered by the legacy PNG's circle; the Waqt logo is drawn at the same size */
private const val LEGACY_CIRCLE_FRACTION = 0.69f

/**
 * Logo centered in the box set by `modifier`. The legacy PNG fills the box and crops its
 * transparent margins when the box is shorter than it is wide; the tight Waqt vector is
 * drawn as large as the legacy circle, so both logos look the same size in the same box.
 */
@Composable
fun WaqtLogo(legacy: Boolean, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.waqt_logo_desc)
    val tint = ColorFilter.tint(MaterialTheme.colorScheme.primary)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (legacy) {
            Image(
                painter = painterResource(R.drawable.logo_legacy),
                contentDescription = description,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                colorFilter = tint,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.logo_waqt),
                contentDescription = description,
                modifier = Modifier.fillMaxWidth(LEGACY_CIRCLE_FRACTION).aspectRatio(1f),
                colorFilter = tint,
            )
        }
    }
}
