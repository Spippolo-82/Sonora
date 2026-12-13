package io.sonora.core.design

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

val LocalSonoraSpacing = staticCompositionLocalOf { SonoraSpacing() }
val LocalSonoraElevation = staticCompositionLocalOf { SonoraElevation() }
val LocalSonoraShapes = staticCompositionLocalOf { SonoraShapes() }
val LocalUiExtensions = staticCompositionLocalOf { UiExtensionRegistry() }

object SonoraTheme {
    val spacing: SonoraSpacing
        @Composable @ReadOnlyComposable
        get() = LocalSonoraSpacing.current

    val elevation: SonoraElevation
        @Composable @ReadOnlyComposable
        get() = LocalSonoraElevation.current

    val shapes: SonoraShapes
        @Composable @ReadOnlyComposable
        get() = LocalSonoraShapes.current

    val extensions: UiExtensionRegistry
        @Composable @ReadOnlyComposable
        get() = LocalUiExtensions.current
}

/**
 * Provides the Sonora tokens and the UI extension registry. Colors, typography and motion stay
 * with the Material theme around it.
 */
@Composable
fun SonoraTheme(
    extensions: UiExtensionRegistry,
    spacing: SonoraSpacing = SonoraSpacing(),
    elevation: SonoraElevation = SonoraElevation(),
    shapes: SonoraShapes = SonoraShapes(),
    content: @Composable () -> Unit,
) = CompositionLocalProvider(
    LocalSonoraSpacing provides spacing,
    LocalSonoraElevation provides elevation,
    LocalSonoraShapes provides shapes,
    LocalUiExtensions provides extensions,
    content = content,
)
