package io.sonora.feature.scrobble

import io.sonora.core.design.FeatureExtension
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PlaybackEventStream
import io.sonora.core.spi.ScrobbleFeature
import io.sonora.feature.scrobble.resources.Res
import io.sonora.feature.scrobble.resources.scrobble_extension
import io.sonora.feature.scrobble.resources.scrobble_extension_hint
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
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
    val enabled = settings.flow(AppSettings.scrobbleEnabled)
    ui.register(
        FeatureExtension(SCROBBLE_FEATURE, Res.string.scrobble_extension, Res.string.scrobble_extension_hint, enabled, order = 20) {
            settings.put(AppSettings.scrobbleEnabled, it)
        },
    )
    ui.showWhile(SCROBBLE_FEATURE, enabled, scope)
}
