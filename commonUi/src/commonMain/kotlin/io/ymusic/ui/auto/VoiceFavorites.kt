package io.ymusic.ui.auto

import io.sonora.core.marks.favoriteAlbumsBeside
import io.sonora.core.marks.favoriteArtistsBeside
import io.sonora.core.marks.markUri
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.server.canonical
import io.ymusic.ui.AppGraph
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_favorite_albums
import io.ymusic.ui.resources.home_favorite_artists
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString

/** Whether [wanted] asks for the favorite albums or artists ("i miei album preferiti", "my favorite artists"); null for neither. */
internal fun favoritesNamed(wanted: List<String>): MediaEntityType? {
    val kinds = wanted.mapNotNullTo(HashSet()) { KIND_WORDS[it] }
    val rest = wanted.filter { it !in KIND_WORDS }
    return kinds.singleOrNull()?.takeIf { rest.any(::isFavorite) && rest.all { isFavorite(it) || it in FAVORITES_AROUND || it in LINKS } }
}

/** Songs of the favorites of [type], every source's together, shuffled; false when there are none. */
internal suspend fun PlaybackCoordinator.playFavoritesOf(type: MediaEntityType, log: Logger?): Boolean {
    val server = AutoSources(graph).server()?.let(graph.servers::create)
    val albums = type == MediaEntityType.Album
    val listed = tried(log, "the server's favorites") { server?.let { if (albums) it.favoriteAlbums() else it.favoriteArtists() } }.orEmpty()
    val beside = tried(log, "the other favorites") { if (albums) favoriteAlbumsBeside(graph, server) else favoriteArtistsBeside(graph, server) }.orEmpty()
    val picked = (listed + beside).shuffled().take(PICKED)
    val tracks = coroutineScope {
        picked.map { entity -> async { tried(log, "a favorite's songs") { songsOf(graph, entity) }.orEmpty() } }.awaitAll().flatten()
    }
    // Source by source, so one out of reach fails alone.
    val items = tracks.distinctBy { it.uri }.shuffled().take(QUEUE_MAX).groupBy { it.uri.sourceType to it.uri.instanceId }.values
        .flatMap { own -> tried(log, "the songs' addresses") { graph.tracks.queue(own).first }.orEmpty() }
    playItems(items.shuffled(), from = getString(if (albums) Res.string.auto_favorite_albums else Res.string.home_favorite_artists))
    return items.isNotEmpty()
}

private suspend fun MusicServer.favoriteAlbums(): List<CanonicalEntity> =
    if (AlbumSort.Starred in albumSorts) albums(AlbumSort.Starred, 0, LISTED).map { it.canonical(account) } else emptyList()

private suspend fun MusicServer.favoriteArtists(): List<CanonicalEntity> = if (starsArtists) starredArtists().map { it.canonical(account) } else emptyList()

private suspend fun songsOf(graph: AppGraph, entity: CanonicalEntity): List<CanonicalTrack> {
    if (entity.uri.sourceType == LocalSource.SOURCE_TYPE) return deviceSongsOf(graph, entity)
    val pages = graph.core.sources.offer<EntityPagesCapability>(entity.uri) ?: return emptyList()
    return when (entity) {
        is CanonicalAlbum -> pages.albumTracks(entity.uri)
        else -> pages.artistAlbums(entity.uri).shuffled().take(ALBUMS_EACH).flatMap { pages.albumTracks(it.uri) }
    }
}

/** By name, as the device's albums and artists keep their hearts: a song need not be on an album. */
private suspend fun deviceSongsOf(graph: AppGraph, entity: CanonicalEntity): List<CanonicalTrack> = withContext(Dispatchers.IO) {
    val uri = entity.markUri()
    val type = entity.uri.entityType
    graph.mediaStore?.allItems().orEmpty()
        .filter { LocalSource.markUri(type, if (type == MediaEntityType.Album) it.album else it.artist) == uri }
        .mapNotNull { it.canonicalTrack() }
}

private suspend fun <T> tried(log: Logger?, what: String, block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, "$what asked for by voice could not be read; left out", e)
    null
}

private fun isFavorite(word: String) = word in FAVORITES || word == "preferito"

private val KIND_WORDS = listOf("album", "albums", "dischi", "disco").associateWith { MediaEntityType.Album } +
    listOf("artista", "artisti", "artist", "artists", "cantanti", "cantante").associateWith { MediaEntityType.Artist }
private val LINKS = setOf("gli", "il", "mio", "dei", "degli", "di", "da", "tutti", "of", "by", "from", "all")
private const val LISTED = 500
private const val PICKED = 12
private const val ALBUMS_EACH = 3
