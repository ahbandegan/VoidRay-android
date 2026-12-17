package ir.amirhesambandegan.voidray.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// StarRay Dark System — Canonical Color Palette
val StarRayBackground = Color(0xFF090D16)
val StarRayOnBackground = Color(0xFFF8FAFC)

val StarRaySurface = Color(0xFF111827)
val StarRayOnSurface = Color(0xFFF8FAFC)
val StarRaySurfaceContainer = Color(0xFF161F30)
val StarRayOnSurfaceContainer = Color(0xFFF8FAFC)
val StarRaySurfaceContainerHigh = Color(0xFF1E293B)
val StarRayOnSurfaceContainerHigh = Color(0xFFF8FAFC)
val StarRayOnSurfaceVariant = Color(0xFF94A3B8)

val StarRayOutline = Color(0xFF334155)
val StarRayOutlineVariant = Color(0xFF1E293B)

val StarRayPrimary = Color(0xFF06D6F0)
val StarRayOnPrimary = Color(0xFF001F24)
val StarRayPrimaryContainer = Color(0xFF00363E)
val StarRayOnPrimaryContainer = Color(0xFF9FEFFF)

val StarRaySecondary = Color(0xFF2563EB)
val StarRayOnSecondary = Color(0xFFFFFFFF)
val StarRaySecondaryContainer = Color(0xFF002A78)
val StarRayOnSecondaryContainer = Color(0xFFDBE1FF)

val StarRaySuccess = Color(0xFF10B981)
val StarRayOnSuccess = Color(0xFF002113)
val StarRaySuccessContainer = Color(0xFF003824)
val StarRayOnSuccessContainer = Color(0xFF6FFBBE)

val StarRayWarning = Color(0xFFF59E0B)
val StarRayOnWarning = Color(0xFF2A1700)

val StarRayError = Color(0xFFDC2626)
val StarRayOnError = Color(0xFFFFFFFF)
val StarRayErrorContainer = Color(0xFF410004)
val StarRayOnErrorContainer = Color(0xFFFFDAD7)

val StarRayAccentGradient: Brush = Brush.horizontalGradient(
    colors = listOf(StarRayPrimary, StarRaySecondary),
)

/**
 * Extended semantic colors beyond Material 3's default ColorScheme
 * (success, warning, and brand cyan-to-blue gradient).
 */
@Immutable
data class VoidRayExtendedColors(
    val success: Color = StarRaySuccess,
    val onSuccess: Color = StarRayOnSuccess,
    val successContainer: Color = StarRaySuccessContainer,
    val onSuccessContainer: Color = StarRayOnSuccessContainer,
    val warning: Color = StarRayWarning,
    val onWarning: Color = StarRayOnWarning,
    val accentGradient: Brush = StarRayAccentGradient,
)

val LocalVoidRayExtendedColors = staticCompositionLocalOf { VoidRayExtendedColors() }
