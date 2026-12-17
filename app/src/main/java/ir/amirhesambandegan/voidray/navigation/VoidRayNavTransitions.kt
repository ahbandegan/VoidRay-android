package ir.amirhesambandegan.voidray.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import ir.amirhesambandegan.voidray.ui.theme.VoidRayMotion

/**
 * StarRay Dark System — Crisp, understated Navigation 3 screen transitions:
 * - Between top-level tabs (`Home` <-> `Profiles` <-> `Settings`):
 *   subtle directional horizontal glide (6% enter / 4% exit) + emphasized fade + gentle scale settle.
 * - For child screen push / pop / predictive back:
 *   smooth lateral container slide (12%) with StarRay motion curves (220ms enter, 150ms exit).
 */
object VoidRayNavTransitions {

    fun forwardTransition(
        scope: AnimatedContentTransitionScope<Scene<NavKey>>,
    ): ContentTransform {
        val fromTab = TopLevelTab.fromRouteKey(scope.initialState.entries.lastOrNull()?.contentKey)
        val toTab = TopLevelTab.fromRouteKey(scope.targetState.entries.lastOrNull()?.contentKey)

        if (fromTab != null && toTab != null) {
            return tabSwitchTransition(movingForward = toTab.order >= fromTab.order)
        }

        // Standard child screen push
        val enter = fadeIn(animationSpec = VoidRayMotion.surfaceEnterSpec()) +
            slideInHorizontally(animationSpec = VoidRayMotion.slideEnterSpec()) { fullWidth ->
                (fullWidth * 0.12f).toInt()
            }
        val exit = fadeOut(animationSpec = VoidRayMotion.surfaceExitSpec()) +
            slideOutHorizontally(animationSpec = VoidRayMotion.slideExitSpec()) { fullWidth ->
                -(fullWidth * 0.04f).toInt()
            } +
            scaleOut(
                targetScale = 0.975f,
                animationSpec = VoidRayMotion.surfaceExitSpec(),
            )
        return enter togetherWith exit
    }

    fun popTransition(
        scope: AnimatedContentTransitionScope<Scene<NavKey>>,
    ): ContentTransform {
        val fromTab = TopLevelTab.fromRouteKey(scope.initialState.entries.lastOrNull()?.contentKey)
        val toTab = TopLevelTab.fromRouteKey(scope.targetState.entries.lastOrNull()?.contentKey)

        if (fromTab != null && toTab != null) {
            return tabSwitchTransition(movingForward = toTab.order >= fromTab.order)
        }

        // Standard child screen pop / predictive back
        val enter = fadeIn(animationSpec = VoidRayMotion.surfaceEnterSpec()) +
            slideInHorizontally(animationSpec = VoidRayMotion.slideEnterSpec()) { fullWidth ->
                -(fullWidth * 0.06f).toInt()
            } +
            scaleIn(
                initialScale = 0.98f,
                animationSpec = VoidRayMotion.surfaceEnterSpec(),
            )
        val exit = fadeOut(animationSpec = VoidRayMotion.surfaceExitSpec()) +
            slideOutHorizontally(animationSpec = VoidRayMotion.slideExitSpec()) { fullWidth ->
                (fullWidth * 0.12f).toInt()
            }
        return enter togetherWith exit
    }

    private fun tabSwitchTransition(movingForward: Boolean): ContentTransform {
        val direction = if (movingForward) 1 else -1

        val enter = fadeIn(animationSpec = VoidRayMotion.surfaceEnterSpec()) +
            slideInHorizontally(animationSpec = VoidRayMotion.slideEnterSpec()) { fullWidth ->
                (fullWidth * 0.06f * direction).toInt()
            } +
            scaleIn(
                initialScale = 0.988f,
                animationSpec = VoidRayMotion.surfaceEnterSpec(),
            )

        val exit = fadeOut(animationSpec = VoidRayMotion.surfaceExitSpec()) +
            slideOutHorizontally(animationSpec = VoidRayMotion.slideExitSpec()) { fullWidth ->
                -(fullWidth * 0.04f * direction).toInt()
            }

        return (enter togetherWith exit).apply {
            targetContentZIndex = 1f
        }
    }
}
