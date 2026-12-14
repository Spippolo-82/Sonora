package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.model.AlbumRef
import io.sonora.core.model.ArtistRef
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.ShareFeature
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val SHARE_COVER_PX = 600

/** Opens the share sheet for a server's songs, albums, artists and playlists, as canonical entities with their covers. */
internal class ServerSharer(
    private val server: MusicServer,
    private val feature: ShareFeature,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    fun song(song: ServerSong) = open(song.coverId) { art ->
        CanonicalTrack(
            uri(MediaEntityType.Track, song.id),
            song.title,
            artists = listOfNotNull(song.artist?.let { ArtistRef(it, song.artistId?.let { id -> uri(MediaEntityType.Artist, id) }) }),
            album = song.album?.let { AlbumRef(it, song.albumId?.let { id -> uri(MediaEntityType.Album, id) }) },
            durationMs = song.durationMs,
            artworkUrl = art,
        )
    }

    fun album(album: ServerAlbum) = open(album.coverId) { art ->
        CanonicalAlbum(
            uri(MediaEntityType.Album, album.id),
            album.name,
            artists = listOfNotNull(album.artist?.let { ArtistRef(it, album.artistId?.let { id -> uri(MediaEntityType.Artist, id) }) }),
            year = album.year,
            trackCount = album.songCount,
            artworkUrl = art,
        )
    }

    fun artist(artist: ServerArtist, picture: String?) = open(artist.coverId.takeIf { picture == null }) { art ->
        CanonicalArtist(uri(MediaEntityType.Artist, artist.id), artist.name, artist.albumCount, picture ?: art)
    }

    fun playlist(playlist: ServerPlaylist) = open(playlist.coverId) { art ->
        CanonicalPlaylist(uri(MediaEntityType.Playlist, playlist.id), playlist.name, trackCount = playlist.songCount, durationMs = playlist.durationMs, artworkUrl = art)
    }

    private fun uri(type: MediaEntityType, id: String) = ServerSource.uri(server.account, type, id)

    private fun open(coverId: String?, entity: (artworkUrl: String?) -> CanonicalEntity) {
        scope.launch { feature.share(entity(coverId?.let { cover(it) })) }
    }

    /** The card goes without a cover when the server cannot give its address. */
    private suspend fun cover(coverId: String): String? = try {
        server.coverUrl(coverId, SHARE_COVER_PX)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "share: no cover address", e)
        null
    }
}

/** Null when no share feature is installed, or the shell can share neither a picture nor this server's links. */
@Composable
internal fun rememberServerSharer(graph: AppGraph, server: MusicServer): ServerSharer? {
    val scope = rememberCoroutineScope()
    val enabled by remember(graph) { graph.settings.flow(AppSettings.shareEnabled) }.collectAsState()
    return remember(graph, server, scope, enabled) {
        val feature = graph.core.features.get<ShareFeature>() ?: return@remember null
        val probe = CanonicalTrack(ServerSource.uri(server.account, MediaEntityType.Track, "probe"), "")
        if (!feature.canShare(probe)) return@remember null
        ServerSharer(server, feature, scope, graph.logger?.fork("server-share"))
    }
}
