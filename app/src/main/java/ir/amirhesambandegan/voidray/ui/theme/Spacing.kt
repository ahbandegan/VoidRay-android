package ir.amirhesambandegan.voidray.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * StarRay Dark System — 4dp/8dp spacing grid.
 */
@Immutable
data class VoidRaySpacing(
    val gutterXs: Dp = 4.dp,
    val gutterSm: Dp = 8.dp,
    val gutterMd: Dp = 12.dp,
    val gutterLg: Dp = 16.dp,
    val gutterXl: Dp = 24.dp,
    val section: Dp = 24.dp,
    val pageMargin: Dp = 16.dp,
)

val LocalVoidRaySpacing = staticCompositionLocalOf { VoidRaySpacing() }
