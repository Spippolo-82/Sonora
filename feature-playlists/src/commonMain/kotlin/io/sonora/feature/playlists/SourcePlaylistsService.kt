package io.sonora.feature.playlists

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PlaylistWriteCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.capability
import io.sonora.core.spi.playlists.SourcePlaylistList
import io.sonora.core.spi.playlists.SourcePlaylists
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

/** The sources' own playlists, each call routed to the source instance a playlist's uri names. */
internal class SourcePlaylistsService(private val registry: SourceRegistry, private val log: Logger?) : SourcePlaylists {
    override suspend fun playlists(): SourcePlaylistList {
        val out = mutableListOf<CanonicalPlaylist>()
        var error: Exception? = null
        for (source in registry.sourcesWith<PlaylistReadCapability>()) {
            try {
                out += source.capability<PlaylistReadCapability>()!!.playlists()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.fork("source-playlists", mapOf("source" to source.sourceType))?.log(Logger.Level.WARN, "a source could not list its playlists", e)
                if (error == null) error = e
            }
        }
        return SourcePlaylistList(out, error)
    }

    override suspend fun tracks(playlist: MediaUri): List<CanonicalTrack> = reader(playlist).playlistTracks(playlist)

    override suspend fun create(sourceType: String, instanceId: String, name: String, tracks: List<MediaUri>): CanonicalPlaylist {
        val source = requireNotNull(registry[sourceType, instanceId]) { "no such source" }
        return requireNotNull(source.capability<PlaylistWriteCapability>()) { "source keeps no playlists" }.createPlaylist(name, tracks)
    }

    override suspend fun addTracks(playlist: CanonicalPlaylist, tracks: List<MediaUri>) {
        require(playlist.capabilities.canAddTracks) { "playlist takes no tracks" }
        writer(playlist.uri).addTracks(playlist.uri, tracks)
    }

    override suspend fun rename(playlist: CanonicalPlaylist, name: String) {
        require(playlist.capabilities.canRename) { "playlist cannot be renamed" }
        writer(playlist.uri).renamePlaylist(playlist.uri, name)
    }

    override suspend fun delete(playlist: CanonicalPlaylist) {
        require(playlist.capabilities.canDelete) { "playlist cannot be deleted" }
        writer(playlist.uri).deletePlaylist(playlist.uri)
    }

    private fun reader(uri: MediaUri): PlaylistReadCapability =
        requireNotNull(registry.sourceFor(uri)?.capability<PlaylistReadCapability>()) { "no source reads this playlist" }

    private fun writer(uri: MediaUri): PlaylistWriteCapability =
        requireNotNull(registry.sourceFor(uri)?.capability<PlaylistWriteCapability>()) { "no source writes this playlist" }
}
