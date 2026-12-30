// Single activity hosting the Compose UI and requesting runtime permissions

package io.github.sarraf5757.waqt

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import io.github.sarraf5757.waqt.launcher.AppIcon
import io.github.sarraf5757.waqt.location.LocationHelper
import io.github.sarraf5757.waqt.notifications.NotificationScheduler
import io.github.sarraf5757.waqt.ui.navigation.AppNavigation
import io.github.sarraf5757.waqt.ui.theme.CustomFont
import io.github.sarraf5757.waqt.ui.theme.THEME_KEY_DYNAMIC
import io.github.sarraf5757.waqt.ui.theme.WaqtTheme
import io.github.sarraf5757.waqt.ui.viewmodels.HomeViewModel
import io.github.sarraf5757.waqt.ui.viewmodels.SettingsViewModel
import io.github.sarraf5757.waqt.ui.viewmodels.StreakViewModel

class MainActivity : ComponentActivity() {

    // `by viewModels()` creates each ViewModel lazily on first use and keeps it alive
    // across rotations; this is the standard Android way and has no simpler equivalent.
    private val homeViewModel: HomeViewModel by viewModels()
    private val streakViewModel: StreakViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    /** Once the user answers the permission dialog (result map ignored), pick up location and rebuild alarms */
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        LocationHelper.refreshLocation(this)
        NotificationScheduler.refresh(this)
        homeViewModel.loadHomeState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false

        requestMissingPermissions()

        setContent {
            // collectAsState() turns the StateFlow into Compose state: this block re-runs when prefs change
            val prefs = settingsViewModel.prefs.collectAsState().value
            val themeKey = if (prefs == null) THEME_KEY_DYNAMIC else prefs.themeColor
            val fontFile = if (prefs == null) null else CustomFont.fileFor(this, prefs.fontFile)
            val oneHandMode = if (prefs == null) false else prefs.oneHandMode
            val legacyIcon = if (prefs == null) false else prefs.legacyIcon

            WaqtTheme(themeKey = themeKey, fontFile = fontFile) {
                AppNavigation(
                    homeViewModel = homeViewModel,
                    streakViewModel = streakViewModel,
                    settingsViewModel = settingsViewModel,
                    oneHandMode = oneHandMode,
                    legacyIcon = legacyIcon,
                )
            }
        }
    }

    /** Every time the app comes to the foreground: refresh position, alarms, and today's state */
    override fun onStart() {
        super.onStart()
        AppIcon.openingOtherScreen = false   // back in Waqt, so the next onStop is a real exit
        LocationHelper.refreshLocation(this)
        NotificationScheduler.refresh(this)
        homeViewModel.loadHomeState()
    }

    /** Leaving the app: switch the launcher icon if the setting changed (safe now that no screen is showing) */
    override fun onStop() {
        super.onStop()
        if (AppIcon.openingOtherScreen) return   // a picker or settings page is opening; switch on the real exit
        val prefs = settingsViewModel.prefs.value
        if (prefs != null) {
            AppIcon.apply(this, prefs.legacyIcon)
        }
    }

    /** Asks for location and notification permission in one system dialog if any is missing */
    private fun requestMissingPermissions() {
        val wanted = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = mutableListOf<String>()
        for (permission in wanted) {
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                missing.add(permission)
            }
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
}
