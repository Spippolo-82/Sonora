package io.sonora.ui.sources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.SourceIconSlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.MusicSourceExtension
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.icon
import io.ymusic.ui.otherSources

/** A source with no pages of its own, shown by the common ones: its menu [key], its name and its icon. */
internal class OtherSource(val key: String, val source: MusicSourceExtension, val icon: ImageVector) {
    val name: String get() = source.displayName
}

private const val OTHER_PREFIX = "source:"

/** The stored menu key of a source with no pages of its own: fixed, never changed. Keys are stored joined by commas. */
internal fun otherSourceKey(sourceType: String, instanceId: String): String = OTHER_PREFIX + "$sourceType/$instanceId".replace("%", "%25").replace(",", "%2C")

internal fun isOtherSourceKey(key: String): Boolean = key.startsWith(OTHER_PREFIX)

@Composable
internal fun rememberOtherSources(graph: AppGraph): List<OtherSource> {
    val active by graph.core.sources.activeSources.collectAsStateWithLifecycle()
    val icons by graph.core.uiExtensions.collectSlots<SourceIconSlot>()
    return remember(active, icons) {
        graph.core.sources.otherSources().map { source ->
            OtherSource(otherSourceKey(source.sourceType, source.id), source, icons.iconOf(source.sourceType))
        }
    }
}

/** The icon the sources of [sourceType] declare. */
internal fun UiExtensionRegistry.sourceIcon(sourceType: String): ImageVector = slots<SourceIconSlot>().iconOf(sourceType)

private fun List<SourceIconSlot>.iconOf(sourceType: String): ImageVector = firstOrNull { it.sourceType == sourceType }?.icon ?: AppSource.Server.icon
