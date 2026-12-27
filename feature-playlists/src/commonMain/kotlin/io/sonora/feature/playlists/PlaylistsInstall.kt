package io.sonora.feature.playlists

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.playlists.MixedPlaylists
import io.sonora.core.spi.playlists.PlaylistFiles
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.playlists.SourcePlaylists
import io.sonora.feature.playlists.files.PlaylistFileReader
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger

/**
 * Installs mixed and smart playlists and the sources' own for a platform shell, before it builds the app. Mixed
 * playlists need [database]; [localArtUrl] is the artwork address of a device song by its library id.
 */
fun installPlaylists(
    features: FeatureRegistry,
    sources: SourceRegistry,
    settings: SettingsStore,
    database: PlaylistDatabase?,
    localArtUrl: (mediaId: Long) -> String,
    log: Logger?,
) {
    features.install<PlaylistsFeature>(
        PlaylistsService(
            mixed = database?.let { MixedPlaylistStore(it, localArtUrl) },
            smart = SmartPlaylistStore(settings),
            sources = SourcePlaylistsService(sources, log),
            files = PlaylistFileReader(log?.fork("playlist-files")),
        ),
    )
}

private class PlaylistsService(
    override val mixed: MixedPlaylists?,
    override val smart: SmartPlaylists,
    override val sources: SourcePlaylists,
    override val files: PlaylistFiles,
) : PlaylistsFeature
