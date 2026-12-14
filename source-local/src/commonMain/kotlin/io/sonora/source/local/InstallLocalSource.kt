package io.sonora.source.local

import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.SourceRegistry
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Registers [library] in [sources] at once, so the shell's `AppGraph` finds it, then keeps its browsing
 * in step with [AppSettings.activeSources] for as long as [scope] lives.
 */
fun installLocalSource(sources: SourceRegistry, library: LocalLibrary, settings: SettingsStore, scope: CoroutineScope) {
    val active = settings.flow(AppSettings.activeSources)
    sources.register(LocalMusicSourceExtension(library, isSwitchedOn(active.value)))
    scope.launch {
        active.map(::isSwitchedOn).distinctUntilChanged().drop(1).collect { on ->
            sources.register(LocalMusicSourceExtension(library, on))
        }
    }
}

/** Blank [AppSettings.activeSources] means every source is on. */
internal fun isSwitchedOn(stored: String): Boolean {
    val keys = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    return keys.isEmpty() || LocalSource.SOURCE_TYPE in keys
}
