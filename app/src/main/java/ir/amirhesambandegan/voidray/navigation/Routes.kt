package ir.amirhesambandegan.voidray.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Type-safe Navigation 3 routes for VoidRay.
 * Add new child detail routes here (implementing [VoidRayRoute]) as you build out sub-screens.
 */
@Serializable
sealed interface VoidRayRoute : NavKey {

    val routeKey: String

    @Serializable
    data object Home : VoidRayRoute {
        const val KEY = "home"
        override val routeKey: String = KEY
    }

    @Serializable
    data object Profiles : VoidRayRoute {
        const val KEY = "profiles"
        override val routeKey: String = KEY
    }

    @Serializable
    data object Settings : VoidRayRoute {
        const val KEY = "settings"
        override val routeKey: String = KEY
    }
}

/**
 * Top-level destinations rendered in the persistent bottom navigation bar.
 * Order determines the directional slide transition when switching tabs.
 */
enum class TopLevelTab(
    val order: Int,
    val route: VoidRayRoute,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME(
        order = 0,
        route = VoidRayRoute.Home,
        label = "Home",
        selectedIcon = Icons.Rounded.Home,
        unselectedIcon = Icons.Outlined.Home,
    ),
    PROFILES(
        order = 1,
        route = VoidRayRoute.Profiles,
        label = "Profiles",
        selectedIcon = Icons.Rounded.Layers,
        unselectedIcon = Icons.Outlined.Layers,
    ),
    SETTINGS(
        order = 2,
        route = VoidRayRoute.Settings,
        label = "Settings",
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
    );

    companion object {
        fun fromRoute(route: NavKey?): TopLevelTab? = entries.firstOrNull { it.route == route }

        fun fromRouteKey(key: Any?): TopLevelTab? = entries.firstOrNull { it.route.routeKey == key }
    }
}
