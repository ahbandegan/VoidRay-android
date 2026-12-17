package ir.amirhesambandegan.voidray.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack

/**
 * Clean state holder around Navigation 3's [NavBackStack] supporting:
 * - Non-duplicating top-level tab switches (Home / Profiles / Settings)
 * - Predictable Android back behavior (Back from Profiles/Settings -> Home -> Exit)
 * - Future child detail routes via [navigateTo] and [navigateBack]
 */
@Stable
class VoidRayNavigator(
    val backStack: NavBackStack<NavKey>,
) {

    val currentDestination: NavKey
        get() = backStack.lastOrNull() ?: VoidRayRoute.Home

    val currentTab: TopLevelTab
        get() = TopLevelTab.fromRoute(currentDestination)
            ?: backStack.asReversed().firstNotNullOfOrNull { TopLevelTab.fromRoute(it) }
            ?: TopLevelTab.HOME

    val isTopLevelDestination: Boolean
        get() = TopLevelTab.fromRoute(currentDestination) != null

    fun selectTab(tab: TopLevelTab) {
        if (currentDestination == tab.route) return

        if (tab == TopLevelTab.HOME) {
            // Return cleanly to Home root
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
            if (backStack.isEmpty()) {
                backStack.add(VoidRayRoute.Home)
            } else if (backStack.first() != VoidRayRoute.Home) {
                backStack[0] = VoidRayRoute.Home
            }
            return
        }

        // Keep Home as the single root so system Back returns to Home naturally
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
        if (backStack.isEmpty()) {
            backStack.add(VoidRayRoute.Home)
        }
        backStack.add(tab.route)
    }

    /**
     * Push a child screen onto the back stack (for future sub-screens like Split Tunneling or Logs).
     */
    fun navigateTo(route: VoidRayRoute) {
        if (currentDestination == route) return
        backStack.add(route)
    }

    fun navigateBack(): Boolean {
        if (backStack.size <= 1) return false
        backStack.removeLastOrNull()
        return true
    }
}

@Composable
fun rememberVoidRayNavigator(
    startDestination: VoidRayRoute = VoidRayRoute.Home,
): VoidRayNavigator {
    val backStack = rememberNavBackStack(startDestination)
    return remember(backStack) { VoidRayNavigator(backStack) }
}
