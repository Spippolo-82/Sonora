package io.sonora.source.youtube

import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.model.PlaylistCapabilities
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PlaylistWriteCapability
import io.sonora.core.spi.YouTubeSource
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtPlaylistTarget
import io.ymusic.dynamicengine.yt.addToPlaylist
import io.ymusic.dynamicengine.yt.createPlaylist
import kmpcommon.log.Logger

/**
 * The account's playlists. YouTube lets the app create a playlist and add videos to one, but neither
 * rename nor delete it, so a playlist made here offers adding tracks only, and a listed one nothing.
 */
internal class YouTubePlaylists(
    private val engines: DynamicEngineManager,
    private val links: YouTubeLinks,
    private val library: YouTubeAccountLibrary,
    private val logger: Logger?,
) : PlaylistReadCapability,
    PlaylistWriteCapability {

    override suspend fun playlists(): List<CanonicalPlaylist> =
        library.landingItems().filter { it.entityType() == MediaEntityType.Playlist }.map { it.toPlaylist() }

    override suspend fun playlistTracks(playlist: MediaUri): List<CanonicalTrack> {
        if (playlist.entityType != MediaEntityType.Playlist) return emptyList()
        return links.detailPages(playlist, logger?.fork("youtube-playlist")).items()
            .filter { it.kind == YtFeedItem.KIND_VIDEO }
            .map { it.toTrack() }
    }

    override suspend fun createPlaylist(name: String, tracks: List<MediaUri>): CanonicalPlaylist {
        val videoIds = tracks.map(::videoIdOf)
        val id = engines.createPlaylist(name, YtPlaylistTarget.PRIVATE, videoIds, logger?.fork("youtube-playlist-create"))
        return CanonicalPlaylist(
            uri = YouTubeSource.uri(MediaEntityType.Playlist, id),
            name = name,
            trackCount = videoIds.size,
            capabilities = PlaylistCapabilities(canAddTracks = true),
        )
    }

    override suspend fun renamePlaylist(playlist: MediaUri, name: String) =
        throw UnsupportedOperationException("YouTube playlists cannot be renamed from the app")

    override suspend fun deletePlaylist(playlist: MediaUri) =
        throw UnsupportedOperationException("YouTube playlists cannot be deleted from the app")

    override suspend fun addTracks(playlist: MediaUri, tracks: List<MediaUri>) {
        require(YouTubeSource.isYouTube(playlist) && playlist.entityType == MediaEntityType.Playlist) { "not a YouTube playlist" }
        val playlistId = playlist.entityId.removePrefix("VL")
        val log = logger?.fork("youtube-playlist-add")
        tracks.map(::videoIdOf).forEach { engines.addToPlaylist(playlistId, it, log) }
    }

    private fun videoIdOf(track: MediaUri): String {
        require(YouTubeSource.isYouTube(track) && track.entityType == MediaEntityType.Track) { "not a YouTube track" }
        return track.entityId
    }
}
