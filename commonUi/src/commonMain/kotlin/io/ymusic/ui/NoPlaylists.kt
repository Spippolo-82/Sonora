package io.ymusic.ui

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.playlists.MixedPlaylists
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSongStats
import io.sonora.core.spi.playlists.SourcePlaylistList
import io.sonora.core.spi.playlists.SourcePlaylists
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

/** Where the shell installed no playlists feature: no mixed or smart playlists, and none can be made. */
internal object NoPlaylists : PlaylistsFeature {
    override val mixed: MixedPlaylists? = null

    override val smart: SmartPlaylists = object : SmartPlaylists {
        override val playlists: Flow<List<SmartPlaylist>> = flowOf(emptyList())

        override fun all(): List<SmartPlaylist> = emptyList()

        override suspend fun save(playlist: SmartPlaylist) = unsupported()

        override suspend fun delete(id: Long) = Unit

        override fun <T : SmartSong> pick(playlist: SmartPlaylist, candidates: List<T>, stats: SmartSongStats, now: Long): List<T> = emptyList()
    }

    override val sources: SourcePlaylists = object : SourcePlaylists {
        override suspend fun playlists() = SourcePlaylistList(emptyList(), null)

        override suspend fun tracks(playlist: MediaUri): List<CanonicalTrack> = emptyList()

        override suspend fun create(sourceType: String, instanceId: String, name: String, tracks: List<MediaUri>): CanonicalPlaylist = unsupported()

        override suspend fun addTracks(playlist: CanonicalPlaylist, tracks: List<MediaUri>) = unsupported()

        override suspend fun rename(playlist: CanonicalPlaylist, name: String) = unsupported()

        override suspend fun delete(playlist: CanonicalPlaylist) = unsupported()
    }

    override fun addToMixed(load: suspend () -> List<JsonObject>) = Unit

    private fun unsupported(): Nothing = error("playlists: no playlists feature installed")
}
