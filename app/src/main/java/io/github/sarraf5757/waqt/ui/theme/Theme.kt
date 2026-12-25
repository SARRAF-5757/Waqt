// Material 3 theme: dynamic color on Android 12+, seed-based Material You style schemes otherwise

package io.github.sarraf5757.waqt.ui.theme

import android.os.Build
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.rememberDynamicColorScheme
import java.io.File

/** Stored theme key meaning "follow the wallpaper" (Material You) */
const val THEME_KEY_DYNAMIC = "dynamic"

/** Key written by older versions of the app; treated the same as THEME_KEY_DYNAMIC */
const val LEGACY_THEME_KEY_DYNAMIC = "Material You"

fun isDynamicThemeKey(key: String): Boolean {
    return key == THEME_KEY_DYNAMIC || key == LEGACY_THEME_KEY_DYNAMIC
}

/** Monochrome for gray seeds (TonalSpot would tint them with the seed's hue), TonalSpot for everything else */
fun paletteStyleFor(seed: Color): PaletteStyle {
    val isGray = seed.red == seed.green && seed.green == seed.blue
    return if (isGray) PaletteStyle.Monochrome else PaletteStyle.TonalSpot
}

/** Bouncy spring for size and shape changes (expressive spatial motion) */
fun <T> spatialSpring(): FiniteAnimationSpec<T> {
    return spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
}

/** Quick non-bouncy curve for color and alpha changes */
fun <T> effectsTween(): FiniteAnimationSpec<T> {
    return tween(durationMillis = 250)
}

/**
 * Applies the color scheme for the stored theme key and, when `fontFile` is set,
 * the user's own font for every text role. The font file is loaded once per path
 * (`remember`) and silently ignored if it cannot be read.
 */
@Composable
fun WaqtTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeKey: String = THEME_KEY_DYNAMIC,
    fontFile: File? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val useDynamic = isDynamicThemeKey(themeKey) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = if (useDynamic) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        val seed = seedColorFor(themeKey)
        rememberDynamicColorScheme(
            seedColor = seed,
            isDark = darkTheme,
            style = paletteStyleFor(seed),
        )
    }

    val fontFamily = remember(fontFile?.absolutePath) {
        if (fontFile == null) null else CustomFont.loadFontFamily(fontFile)
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typographyWithFont(fontFamily),
        content = content,
    )
}
