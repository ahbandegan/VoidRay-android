package ir.amirhesambandegan.voidray.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

private val StarRayDarkColorScheme = darkColorScheme(
    primary = StarRayPrimary,
    onPrimary = StarRayOnPrimary,
    primaryContainer = StarRayPrimaryContainer,
    onPrimaryContainer = StarRayOnPrimaryContainer,
    secondary = StarRaySecondary,
    onSecondary = StarRayOnSecondary,
    secondaryContainer = StarRaySecondaryContainer,
    onSecondaryContainer = StarRayOnSecondaryContainer,
    tertiary = StarRaySuccess,
    onTertiary = StarRayOnSuccess,
    tertiaryContainer = StarRaySuccessContainer,
    onTertiaryContainer = StarRayOnSuccessContainer,
    background = StarRayBackground,
    onBackground = StarRayOnBackground,
    surface = StarRaySurface,
    onSurface = StarRayOnSurface,
    surfaceVariant = StarRaySurfaceContainer,
    onSurfaceVariant = StarRayOnSurfaceVariant,
    surfaceContainerLowest = StarRayBackground,
    surfaceContainerLow = StarRaySurface,
    surfaceContainer = StarRaySurfaceContainer,
    surfaceContainerHigh = StarRaySurfaceContainerHigh,
    surfaceContainerHighest = StarRaySurfaceContainerHigh,
    outline = StarRayOutline,
    outlineVariant = StarRayOutlineVariant,
    error = StarRayError,
    onError = StarRayOnError,
    errorContainer = StarRayErrorContainer,
    onErrorContainer = StarRayOnErrorContainer,
)

@Composable
fun VoidRayTheme(
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalVoidRayExtendedColors provides VoidRayExtendedColors(),
        LocalVoidRayMonoTypography provides VoidRayMonoTypography(),
        LocalVoidRaySpacing provides VoidRaySpacing(),
        LocalVoidRayShapes provides VoidRayShapes(),
    ) {
        MaterialTheme(
            colorScheme = StarRayDarkColorScheme,
            typography = VoidRayTypography,
            shapes = VoidRayMaterialShapes,
            content = content,
        )
    }
}

/**
 * Ergonomic accessors for StarRay Dark System design tokens inside any Composable:
 * - `VoidRayTheme.colors` -> success, warning, accentGradient
 * - `VoidRayTheme.mono` -> monoLg, monoMd, monoSm (tabular-nums)
 * - `VoidRayTheme.spacing` -> gutterXs..gutterXl, section, pageMargin
 * - `VoidRayTheme.shapes` -> sm, default, md, lg, xl, pill
 */
object VoidRayTheme {
    val colors: VoidRayExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalVoidRayExtendedColors.current

    val mono: VoidRayMonoTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalVoidRayMonoTypography.current

    val spacing: VoidRaySpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalVoidRaySpacing.current

    val shapes: VoidRayShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalVoidRayShapes.current
}
