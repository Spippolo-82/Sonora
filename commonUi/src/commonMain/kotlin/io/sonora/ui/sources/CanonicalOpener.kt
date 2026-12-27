package io.sonora.ui.sources

import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.EntityLinkCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServerCapability
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.search.playServerSongs
import io.sonora.ui.shell.ShellSourceRoutes
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/**
 * Plays and opens what a source answered with only canonical entities, on the app's own screens: the device's
 * Library groups, the server pages (switching the active server first when another one answered), the YouTube
 * pages the source links to and, for any other source, the common pages. A failure is logged and told through [notify].
 */
internal class CanonicalOpener(
    private val graph: AppGraph,
    private val coordinator: PlaybackCoordinator,
    private val scope: CoroutineScope,
    private val servers: List<ServerAccount>,
    private val routesNow: () -> ShellSourceRoutes,
    private val notify: (String) -> Unit,
) {
    private val log = graph.logger?.fork("canonical-opener")
    private val routes get() = routesNow()

    /** Plays [tracks], all of one source, from [index]; a YouTube track plays with its radio. */
    fun play(tracks: List<CanonicalTrack>, index: Int) {
        val track = tracks.getOrNull(index) ?: return
        val uri = track.uri
        when (uri.sourceType) {
            YouTubeSource.SOURCE_TYPE -> coordinator.playNow(track.toVideo())
            LocalSource.SOURCE_TYPE -> attempt(uri) { playLocal(tracks, uri) }
            ServerSource.SOURCE_TYPE -> attempt(uri) { playServer(tracks, uri) }
            else -> attempt(uri) {
                if (!coordinator.playTracks(tracks, index)) throw TechnicalException("E60104", "none of the ${tracks.size} songs found can play now")
            }
        }
    }

    fun open(entity: CanonicalEntity) {
        when (entity) {
            is CanonicalTrack -> play(listOf(entity), 0)
            is CanonicalAlbum, is CanonicalArtist, is CanonicalPlaylist -> when (entity.uri.sourceType) {
                YouTubeSource.SOURCE_TYPE -> openYouTube(entity)
                LocalSource.SOURCE_TYPE -> attempt(entity.uri) { openLocal(entity) }
                ServerSource.SOURCE_TYPE -> attempt(entity.uri) { openServer(entity) }
                else -> routes.openEntity(entity)
            }
        }
    }

    private suspend fun playLocal(tracks: List<CanonicalTrack>, start: MediaUri) {
        val store = graph.mediaStore ?: return
        val ids = tracks.mapNotNull { it.uri.entityId.toLongOrNull() }
        val byId = store.allItems().associateBy { it.id }
        val songs = ids.mapNotNull(byId::get)
        val index = songs.indexOfFirst { it.id.toString() == start.entityId }
        if (index >= 0) coordinator.playLocal(songs, index)
    }

    private suspend fun playServer(tracks: List<CanonicalTrack>, start: MediaUri) {
        val server = serverOf(start) ?: return
        val songs = coroutineScope {
            tracks.filter { it.uri.instanceId == start.instanceId }.map { async { server.song(it.uri.entityId) } }.awaitAll().filterNotNull()
        }
        val index = songs.indexOfFirst { it.id == start.entityId }
        if (index >= 0) playServerSongs(server, songs, index, graph, coordinator)
    }

    private suspend fun openLocal(entity: CanonicalEntity) {
        val id = entity.uri.entityId
        when (entity) {
            is CanonicalPlaylist -> id.toLongOrNull()?.let { routes.openDevicePlaylist(it, entity.name) }
            else -> {
                val store = graph.mediaStore ?: return
                val album = entity is CanonicalAlbum
                val song = store.allItems().firstOrNull { (if (album) it.album else it.artist) == id } ?: return
                routes.goToLocalGroup(if (album) LibraryGroupKind.Album else LibraryGroupKind.Artist, song)
            }
        }
    }

    private suspend fun openServer(entity: CanonicalEntity) {
        val account = serverAccountOf(entity.uri.instanceId, servers) ?: return
        val id = entity.uri.entityId
        val reveal = when (entity) {
            is CanonicalAlbum -> ServerReveal.Album(
                ServerAlbum(id, entity.title, entity.artists.firstOrNull()?.name, entity.artists.firstOrNull()?.uri?.entityId, entity.year, entity.trackCount ?: 0, coverId = null),
            )
            is CanonicalArtist -> ServerReveal.Artist(ServerArtist(id, entity.name, entity.albumCount))
            is CanonicalPlaylist -> ServerReveal.Playlist(ServerPlaylist(id, entity.name, entity.trackCount ?: 0, entity.durationMs))
            else -> return
        }
        if (graph.servers.account()?.id != account.id) graph.servers.setActive(account.id)
        routes.revealServer(reveal)
    }

    private fun openYouTube(entity: CanonicalEntity) {
        val link = graph.core.queries.registered(YouTubeSource.SOURCE_TYPE)
            .firstNotNullOfOrNull { it.capability<EntityLinkCapability>()?.linkFor(entity.uri) } ?: return
        val (kind, title, art) = when (entity) {
            is CanonicalArtist -> Triple(YtFeedItem.KIND_CHANNEL, entity.name, entity.artworkUrl)
            is CanonicalAlbum -> Triple(YtFeedItem.KIND_PLAYLIST, entity.title, entity.artworkUrl)
            is CanonicalPlaylist -> Triple(YtFeedItem.KIND_PLAYLIST, entity.name, entity.artworkUrl)
            else -> return
        }
        routes.openItem(
            YtFeedItem(
                kind = kind,
                id = entity.uri.entityId,
                title = title,
                url = link,
                thumbs = listOfNotNull(art?.let { YtThumb(it) }),
                album = entity.uri.entityType == MediaEntityType.Album,
                channelId = entity.uri.entityId.takeIf { kind == YtFeedItem.KIND_CHANNEL },
            ),
        )
    }

    private fun serverOf(uri: MediaUri): MusicServer? =
        graph.core.queries.registered(ServerSource.SOURCE_TYPE).firstOrNull { it.id == uri.instanceId }?.capability<MusicServerCapability>()?.server
            ?: serverAccountOf(uri.instanceId, servers)?.let(graph.servers::create)

    private fun attempt(uri: MediaUri, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = TechnicalException("E60086", "a found entity failed to open or play", cause = e)
                log?.fork("open", mapOf("uri" to uri.toString()))?.log(Logger.Level.WARN, "a found entity failed to open or play", failure)
                notify(errorText(failure.errorCode() ?: failure.code).load())
            }
        }
    }
}

private fun CanonicalTrack.toVideo(): YtFeedItem = YtFeedItem(
    kind = YtFeedItem.KIND_VIDEO,
    id = uri.entityId,
    title = title,
    channelTitle = artists.firstOrNull()?.name,
    channelId = artists.firstOrNull()?.uri?.entityId,
    subtitleLine1 = artists.joinToString(", ") { it.name }.ifEmpty { null },
    thumbs = listOfNotNull(artworkUrl?.let { YtThumb(it) }),
    durationMs = durationMs,
    live = kind == io.sonora.core.model.TrackKind.Live,
)
