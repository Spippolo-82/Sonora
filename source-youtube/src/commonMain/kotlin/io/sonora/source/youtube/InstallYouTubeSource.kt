package io.sonora.source.youtube

import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Registers YouTube over [engines] in [sources] at once, so the shell's `AppGraph` finds it, then keeps
 * its capabilities in step with [AppSettings.activeSources] for as long as [scope] lives.
 */
fun installYouTubeSource(
    sources: SourceRegistry,
    engines: DynamicEngineManager,
    settings: SettingsStore,
    scope: CoroutineScope,
    logger: Logger? = null,
) {
    val parts = YouTubeParts(engines, logger?.fork("source-youtube"))
    val active = settings.flow(AppSettings.activeSources)
    sources.register(parts.extension(isSwitchedOn(active.value)))
    scope.launch {
        active.map(::isSwitchedOn).distinctUntilChanged().drop(1).collect { on ->
            sources.register(parts.extension(on))
        }
    }
}

/** Blank [AppSettings.activeSources] means every source is on. */
internal fun isSwitchedOn(stored: String): Boolean {
    val keys = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return keys.isEmpty() || YouTubeSource.SOURCE_TYPE in keys
}
