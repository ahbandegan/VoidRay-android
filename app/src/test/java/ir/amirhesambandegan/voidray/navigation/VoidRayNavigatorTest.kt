package ir.amirhesambandegan.voidray.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoidRayNavigatorTest {

    @Test
    fun `switching between Home, Profiles, and Settings keeps single Home root and avoids duplicates`() {
        val backStack = NavBackStack<NavKey>(VoidRayRoute.Home)
        val navigator = VoidRayNavigator(backStack)

        assertEquals(TopLevelTab.HOME, navigator.currentTab)
        assertTrue(navigator.isTopLevelDestination)
        assertEquals(1, backStack.size)

        // Home -> Profiles
        navigator.selectTab(TopLevelTab.PROFILES)
        assertEquals(VoidRayRoute.Profiles, navigator.currentDestination)
        assertEquals(TopLevelTab.PROFILES, navigator.currentTab)
        assertEquals(listOf(VoidRayRoute.Home, VoidRayRoute.Profiles), backStack.toList())

        // Re-selecting Profiles is a no-op
        navigator.selectTab(TopLevelTab.PROFILES)
        assertEquals(2, backStack.size)

        // Profiles -> Settings replaces top tab cleanly (no deep tab buildup)
        navigator.selectTab(TopLevelTab.SETTINGS)
        assertEquals(VoidRayRoute.Settings, navigator.currentDestination)
        assertEquals(TopLevelTab.SETTINGS, navigator.currentTab)
        assertEquals(listOf(VoidRayRoute.Home, VoidRayRoute.Settings), backStack.toList())

        // Back from Settings returns to Home
        assertTrue(navigator.navigateBack())
        assertEquals(VoidRayRoute.Home, navigator.currentDestination)
        assertEquals(1, backStack.size)

        // Back from Home returns false (allows Activity finish)
        assertFalse(navigator.navigateBack())
    }

    @Test
    fun `TopLevelTab maps route keys and order cleanly`() {
        assertEquals(0, TopLevelTab.HOME.order)
        assertEquals(1, TopLevelTab.PROFILES.order)
        assertEquals(2, TopLevelTab.SETTINGS.order)
        assertEquals(TopLevelTab.PROFILES, TopLevelTab.fromRouteKey(VoidRayRoute.Profiles.KEY))
        assertEquals(TopLevelTab.SETTINGS, TopLevelTab.fromRoute(VoidRayRoute.Settings))
    }

    @Test
    fun `navigating to Statistics pushes child destination and hides bottom bar until popped`() {
        val backStack = NavBackStack<NavKey>(VoidRayRoute.Home)
        val navigator = VoidRayNavigator(backStack)

        navigator.navigateTo(VoidRayRoute.Statistics)
        assertEquals(VoidRayRoute.Statistics, navigator.currentDestination)
        assertFalse(navigator.isTopLevelDestination)
        assertEquals(TopLevelTab.HOME, navigator.currentTab)

        assertTrue(navigator.navigateBack())
        assertEquals(VoidRayRoute.Home, navigator.currentDestination)
        assertTrue(navigator.isTopLevelDestination)
    }
}
