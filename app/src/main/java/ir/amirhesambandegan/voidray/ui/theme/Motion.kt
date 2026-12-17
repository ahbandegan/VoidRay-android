package ir.amirhesambandegan.voidray.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

/**
 * StarRay Dark System — Motion & Micro-interaction timing tokens.
 * Crisp, understated 150ms–220ms transitions with zero decorative looping animations.
 */
object VoidRayMotion {
    const val STATE_CHANGE_DURATION_MS = 150
    const val SURFACE_ENTER_DURATION_MS = 220
    const val SURFACE_EXIT_DURATION_MS = 150

    // Standard ease-out for toggles, tab indicator, and button presses
    val StateChangeEasing: Easing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

    // Emphasized decelerate: cubic-bezier(0.2, 0, 0, 1)
    val SurfaceEnterEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    // Emphasized accelerate: cubic-bezier(0.3, 0, 1, 1)
    val SurfaceExitEasing: Easing = CubicBezierEasing(0.3f, 0.0f, 1.0f, 1.0f)

    fun <T> stateChangeSpec(): FiniteAnimationSpec<T> = tween(
        durationMillis = STATE_CHANGE_DURATION_MS,
        easing = StateChangeEasing,
    )

    fun <T> surfaceEnterSpec(): FiniteAnimationSpec<T> = tween(
        durationMillis = SURFACE_ENTER_DURATION_MS,
        easing = SurfaceEnterEasing,
    )

    fun <T> surfaceExitSpec(): FiniteAnimationSpec<T> = tween(
        durationMillis = SURFACE_EXIT_DURATION_MS,
        easing = SurfaceExitEasing,
    )

    fun slideEnterSpec(): FiniteAnimationSpec<IntOffset> = surfaceEnterSpec()
    fun slideExitSpec(): FiniteAnimationSpec<IntOffset> = surfaceExitSpec()
}
