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

    val colors: SonoraColors
        @Composable @ReadOnlyComposable
        get() = LocalSonoraColors.current

    val widgets: SonoraWidgets
        @Composable @ReadOnlyComposable
        get() = LocalSonoraWidgets.current

    val pages: SonoraPages
        @Composable @ReadOnlyComposable
        get() = LocalSonoraPages.current

    val extensions: UiExtensionRegistry
        @Composable @ReadOnlyComposable
        get() = LocalUiExtensions.current
}

/**
 * Provides the Sonora tokens, the app's widgets and the UI extension registry. The Material theme
 * around it keeps the color scheme, typography and motion; [colors] carries the app palette's own.
 */
@Composable
fun SonoraTheme(
    extensions: UiExtensionRegistry,
    spacing: SonoraSpacing = SonoraSpacing(),
    elevation: SonoraElevation = SonoraElevation(),
    shapes: SonoraShapes = SonoraShapes(),
    colors: SonoraColors = SonoraColors(),
    widgets: SonoraWidgets = MaterialWidgets,
    pages: SonoraPages = PlainPages,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(
    LocalSonoraColors provides colors,
    LocalSonoraWidgets provides widgets,
    LocalSonoraPages provides pages,
    LocalSonoraSpacing provides spacing,
    LocalSonoraElevation provides elevation,
    LocalSonoraShapes provides shapes,
    LocalUiExtensions provides extensions,
    content = content,
)
