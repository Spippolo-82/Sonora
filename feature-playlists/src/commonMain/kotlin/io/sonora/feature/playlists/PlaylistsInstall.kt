package io.sonora.feature.playlists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.sonora.core.design.OverlaySlot
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.playlists.MixedPlaylists
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.playlists.SourcePlaylists
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject

internal const val PLAYLISTS_FEATURE = "playlists"

/**
 * Installs mixed and smart playlists for a platform shell, before it builds the app: the [PlaylistsFeature] and
 * the add-to-mixed-playlist picker as an overlay. Mixed playlists need [database]; [localArtUrl] is the artwork
 * address of a device song by its library id.
 */
fun installPlaylists(
    features: FeatureRegistry,
    sources: SourceRegistry,
    ui: UiExtensionRegistry,
    settings: SettingsStore,
    database: PlaylistDatabase?,
    localArtUrl: (mediaId: Long) -> String,
    log: Logger?,
) {
    val service = PlaylistsService(
        mixed = database?.let { MixedPlaylistStore(it, localArtUrl) },
        smart = SmartPlaylistStore(settings),
        sources = SourcePlaylistsService(sources, log),
    )
    features.install<PlaylistsFeature>(service)
    service.mixed?.let { ui.register(AddToMixedOverlay(service, it, log)) }
}

private class PlaylistsService(
    override val mixed: MixedPlaylists?,
    override val smart: SmartPlaylists,
    override val sources: SourcePlaylists,
) : PlaylistsFeature {
    val adding = MutableStateFlow<(suspend () -> List<JsonObject>)?>(null)

    override fun addToMixed(load: suspend () -> List<JsonObject>) {
        if (mixed != null) adding.value = load
    }
}

private class AddToMixedOverlay(
    private val service: PlaylistsService,
    private val store: MixedPlaylists,
    private val log: Logger?,
) : OverlaySlot {
    override val id = "playlists.add-to-mixed"
    override val ownerId = PLAYLISTS_FEATURE

    @Composable
    override fun Content() {
        val load by service.adding.collectAsState()
        load?.let { AddToMixedDialog(store, log, it) { service.adding.value = null } }
    }
}
