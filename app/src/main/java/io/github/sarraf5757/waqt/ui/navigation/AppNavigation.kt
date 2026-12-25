// Bottom navigation shell and screen routing

package io.github.sarraf5757.waqt.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.sarraf5757.waqt.R
import io.github.sarraf5757.waqt.ui.screens.AboutScreen
import io.github.sarraf5757.waqt.ui.screens.HomeScreen
import io.github.sarraf5757.waqt.ui.screens.SettingsScreen
import io.github.sarraf5757.waqt.ui.screens.StreakScreen
import io.github.sarraf5757.waqt.ui.viewmodels.HomeViewModel
import io.github.sarraf5757.waqt.ui.viewmodels.SettingsViewModel
import io.github.sarraf5757.waqt.ui.viewmodels.StreakViewModel
import kotlinx.serialization.Serializable

// Each screen is identified by an empty @Serializable object; Navigation uses the type as the route key
@Serializable
object HomeRoute

@Serializable
object HistoryRoute

@Serializable
object SettingsRoute

@Serializable
object AboutRoute

/** One bottom-bar tab: its route, label, and filled/outlined icons */
data class BottomNavItem(
    val route: Any,
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

val navItems = listOf(
    BottomNavItem(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavItem(HistoryRoute, R.string.nav_history, Icons.Filled.DateRange, Icons.Outlined.DateRange),
    BottomNavItem(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

/**
 * Scaffold with the short navigation bar and fade-through transitions between tabs.
 * `oneHandMode` is forwarded to Home and History so they can move their controls to the bottom;
 * `legacyIcon` picks the logo shown on Home and About.
 */
@Composable
fun AppNavigation(
    homeViewModel: HomeViewModel,
    streakViewModel: StreakViewModel,
    settingsViewModel: SettingsViewModel,
    oneHandMode: Boolean,
    legacyIcon: Boolean,
) {
    val navController = rememberNavController()
    val haptics = LocalHapticFeedback.current
    val backStackEntry = navController.currentBackStackEntryAsState().value
    val currentDestination = backStackEntry?.destination
    val showBottomBar = currentDestination == null || !currentDestination.hasRoute(AboutRoute::class)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                ShortNavigationBar {
                    for (item in navItems) {
                        val title = stringResource(item.titleRes)
                        val isSelected = currentDestination != null && currentDestination.hasRoute(item.route::class)
                        ShortNavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                if (!isSelected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    navController.navigate(item.route) {
                                        // Keep one instance per tab and restore its scroll position
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(if (isSelected) item.selectedIcon else item.unselectedIcon, contentDescription = title) },
                            label = { Text(title) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn(tween(220, delayMillis = 90)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220, delayMillis = 90)) },
            exitTransition = { fadeOut(tween(90)) },
            popEnterTransition = { fadeIn(tween(220, delayMillis = 90)) + scaleIn(initialScale = 0.96f, animationSpec = tween(220, delayMillis = 90)) },
            popExitTransition = { fadeOut(tween(90)) },
        ) {
            composable<HomeRoute> {
                HomeScreen(viewModel = homeViewModel, contentPadding = innerPadding, oneHandMode = oneHandMode, legacyLogo = legacyIcon)
            }
            composable<HistoryRoute> {
                StreakScreen(viewModel = streakViewModel, contentPadding = innerPadding, oneHandMode = oneHandMode)
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    viewModel = settingsViewModel,
                    contentPadding = innerPadding,
                    onOpenAbout = { navController.navigate(AboutRoute) },
                )
            }
            composable<AboutRoute> {
                AboutScreen(legacyLogo = legacyIcon, onBack = { navController.popBackStack() })
            }
        }
    }
}
