package ir.amirhesambandegan.voidray.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import ir.amirhesambandegan.voidray.ui.screens.HomeScreen
import ir.amirhesambandegan.voidray.ui.screens.ProfilesScreen
import ir.amirhesambandegan.voidray.ui.screens.SettingsScreen
import ir.amirhesambandegan.voidray.ui.screens.StatisticsScreen
import ir.amirhesambandegan.voidray.ui.theme.VoidRayMotion

/**
 * Root Navigation 3 scaffold hosting the three top-level screens (`Home`, `Profiles`, `Settings`)
 * and child detail destinations (`Statistics`) with StarRay Dark System directional transitions,
 * state preservation, and ViewModel scoping.
 */
@Composable
fun VoidRayNavHost(
    modifier: Modifier = Modifier,
    navigator: VoidRayNavigator = rememberVoidRayNavigator(),
    homeContent: @Composable (VoidRayNavigator) -> Unit = { nav ->
        HomeScreen(
            onNavigateToProfiles = { nav.selectTab(TopLevelTab.PROFILES) },
            onNavigateToStatistics = { nav.navigateTo(VoidRayRoute.Statistics) },
        )
    },
    profilesContent: @Composable (VoidRayNavigator) -> Unit = {
        ProfilesScreen()
    },
    settingsContent: @Composable (VoidRayNavigator) -> Unit = {
        SettingsScreen()
    },
    statisticsContent: @Composable (VoidRayNavigator) -> Unit = { nav ->
        StatisticsScreen(
            onNavigateBack = { nav.navigateBack() },
        )
    },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            AnimatedVisibility(
                visible = navigator.isTopLevelDestination,
                enter = fadeIn(VoidRayMotion.surfaceEnterSpec()) +
                    slideInVertically(VoidRayMotion.slideEnterSpec()) { it / 2 },
                exit = fadeOut(VoidRayMotion.surfaceExitSpec()) +
                    slideOutVertically(VoidRayMotion.slideExitSpec()) { it / 2 },
            ) {
                VoidRayBottomBar(
                    currentTab = navigator.currentTab,
                    onSelectTab = navigator::selectTab,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            NavDisplay(
                backStack = navigator.backStack,
                onBack = { navigator.navigateBack() },
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                transitionSpec = { VoidRayNavTransitions.forwardTransition(this) },
                popTransitionSpec = { VoidRayNavTransitions.popTransition(this) },
                predictivePopTransitionSpec = { VoidRayNavTransitions.popTransition(this) },
                entryProvider = entryProvider<NavKey> {
                    entry<VoidRayRoute.Home>(clazzContentKey = { it.routeKey }) {
                        homeContent(navigator)
                    }
                    entry<VoidRayRoute.Profiles>(clazzContentKey = { it.routeKey }) {
                        profilesContent(navigator)
                    }
                    entry<VoidRayRoute.Settings>(clazzContentKey = { it.routeKey }) {
                        settingsContent(navigator)
                    }
                    entry<VoidRayRoute.Statistics>(clazzContentKey = { it.routeKey }) {
                        statisticsContent(navigator)
                    }
                },
            )
        }
    }
}
