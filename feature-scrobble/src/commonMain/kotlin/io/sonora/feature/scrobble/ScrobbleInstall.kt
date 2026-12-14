package io.sonora.feature.scrobble

import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PlaybackEventStream
import io.sonora.core.spi.ScrobbleFeature
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope

internal const val SCROBBLE_FEATURE = "scrobble"

/**
 * Installs scrobbling for the platform shell: the [ScrobbleFeature] the app's screens look up, and its
 * rows on the Sources page. It runs in [scope] for the life of the process.
 */
fun installScrobbling(
    features: FeatureRegistry,
    ui: UiExtensionRegistry,
    events: PlaybackEventStream,
    settings: SettingsStore,
    scope: CoroutineScope,
    log: Logger?,
    artistMbid: suspend (String) -> String?,
) {
    val scrobbling = Scrobbling(settings, events, scope, log, artistMbid)
    features.install<ScrobbleFeature>(scrobbling)
    ui.register(ScrobbleRowsSlot(scrobbling, log))
}
