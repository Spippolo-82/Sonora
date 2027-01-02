package io.ymusic.ui.auto

import io.sonora.core.marks.downloadedEpisodes
import io.sonora.core.marks.favoriteList
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.PlaylistReadCapability
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.SearchResults
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchFocus
import io.ymusic.ui.playFromSearch
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.smartPlaylistNames
import io.ymusic.ui.smartPlaylistSongs
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

/**
 * Play what a voice request asks for from the sources the Android Auto settings switch on, in their order: the
 * first that holds a match plays it. A source only matches when every word of [query] is in what it found, so a
 * loose server or YouTube hit never shadows a better source further down. "My favorites" plays the songs with a heart
 * before any source is asked, "my favorite albums" and "my favorite artists" the songs of those. False when nothing matched.
 */
suspend fun PlaybackCoordinator.playFromVoice(query: String, focus: SearchFocus): Boolean {
    val wanted = words(query)
    if (wanted.isEmpty()) return false
    val log = graph.logger?.fork("voice-sources")
    val sources = AutoSources(graph)
    if ((focus == SearchFocus.Any || focus == SearchFocus.Playlist) && namesFavorites(wanted) && playFavorites(log)) return true
    favoritesNamed(wanted)?.let { if (playFavoritesOf(it, log)) return true }
    if ((focus == SearchFocus.Any || focus == SearchFocus.Playlist) && playOwnPlaylist(log) { same(wanted, it) }) return true
    for (source in AutoConfig.voiceSources(graph.settings).filter { it.on && sources.offers(it.item) }.map { it.item }) {
        val played = try {
            when (source) {
                VoiceSource.Server -> playFromServer(sources, wanted, focus, log)
                VoiceSource.Device -> playFromDevice(wanted, focus, log)
                VoiceSource.Podcasts -> playFromPodcasts(wanted, focus)
                VoiceSource.YtMusic -> playFromSearch(query, focus)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork(source.key)?.log(Logger.Level.WARN, "a voice source failed, trying the next one", e)
            false
        }
        if (played) return true
    }
    return playFromAny(sources.others(), wanted, focus, log)
}

/** Whether one of [sources], asked in order, had what was asked for. */
private suspend fun PlaybackCoordinator.playFromAny(sources: List<MusicSourceExtension>, wanted: List<String>, focus: SearchFocus, log: Logger?): Boolean =
    sources.any { source ->
        try {
            playFromSource(source, wanted, focus)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork(source.sourceType)?.log(Logger.Level.WARN, "a voice source failed, trying the next one", e)
            false
        }
    }

/** The songs with a heart of every source, shuffled; false when there are none or they cannot be read. */
private suspend fun PlaybackCoordinator.playFavorites(log: Logger?): Boolean {
    val favorites = try {
        favoriteList(graph, QUEUE_MAX)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the favorites asked for by voice could not be read, asking the sources", e)
        return false
    }
    playItems(favorites.items.shuffled(), from = favorites.name)
    return favorites.items.isNotEmpty()
}

/** Whether [wanted] is a request for the favorites ("i miei preferiti", "my favorite songs") and not a title with the word in it. */
private fun namesFavorites(wanted: List<String>): Boolean =
    wanted.any { it in FAVORITES } && wanted.all { it in FAVORITES || it in FAVORITES_AROUND } && wanted.singleOrNull() !in TITLES

/** What [source] finds, by what it declares: an artist's songs, an album, songs, then a playlist. */
private suspend fun PlaybackCoordinator.playFromSource(source: MusicSourceExtension, wanted: List<String>, focus: SearchFocus): Boolean {
    val catalog = source.capability<LibraryBrowsableCapability>()
    if (focus != SearchFocus.Playlist) {
        val types = setOf(MediaEntityType.Track, MediaEntityType.Album, MediaEntityType.Artist)
        val found = source.capability<SearchableCapability>()?.search(wanted.joinToString(" "), types, QUEUE_MAX) ?: SearchResults()
        val artist = found.artists.firstOrNull { same(wanted, it.name) }
            ?: found.artists.firstOrNull { covers(wanted, it.name) }.takeIf { focus == SearchFocus.Artist }
        if (catalog != null && artist != null && focus in setOf(SearchFocus.Any, SearchFocus.Artist)) {
            val songs = catalog.artistAlbums(artist.uri).take(ARTIST_ALBUMS).flatMap { catalog.albumTracks(it.uri) }
            if (playTracks(songs.shuffled().take(QUEUE_MAX))) return true
        }
        val album = found.albums.firstOrNull { same(wanted, it.title) }
            ?: found.albums.firstOrNull { a -> covers(wanted, a.title, a.artists.firstOrNull()?.name) }.takeIf { focus == SearchFocus.Album }
        if (catalog != null && album != null && focus in setOf(SearchFocus.Any, SearchFocus.Album) && playTracks(catalog.albumTracks(album.uri))) return true
        if (focus == SearchFocus.Any || focus == SearchFocus.Song) {
            val songs = found.tracks.filter { t -> covers(wanted, t.title, t.artists.firstOrNull()?.name, t.album?.title) }
            if (playTracks(songs)) return true
        }
    }
    if (focus != SearchFocus.Any && focus != SearchFocus.Playlist) return false
    val reader = source.capability<PlaylistReadCapability>() ?: return false
    val playlists = reader.playlists()
    val playlist = playlists.firstOrNull { same(wanted, it.name) } ?: playlists.firstOrNull { covers(wanted, it.name) } ?: return false
    return playTracks(reader.playlistTracks(playlist.uri))
}

/** The active server, then the others that are on. */
private suspend fun PlaybackCoordinator.playFromServer(sources: AutoSources, wanted: List<String>, focus: SearchFocus, log: Logger?): Boolean {
    val played = try {
        sources.server()?.let { playFromServer(graph.servers.create(it), wanted, focus) } == true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the active server failed, asking the others", e)
        false
    }
    return played || playFromAny(sources.otherServers(), wanted, focus, log)
}

private suspend fun PlaybackCoordinator.playFromServer(server: MusicServer, wanted: List<String>, focus: SearchFocus): Boolean {
    if (focus == SearchFocus.Playlist) return playServerPlaylist(server, wanted)
    val found = server.search(wanted.joinToString(" "))
    val artist = found.artists.firstOrNull { same(wanted, it.name) }
        ?: found.artists.firstOrNull { covers(wanted, it.name) }.takeIf { focus == SearchFocus.Artist }
    if (artist != null && focus in setOf(SearchFocus.Any, SearchFocus.Artist)) {
        val songs = server.artistAlbums(artist.id).take(ARTIST_ALBUMS).flatMap { server.albumSongs(it.id) }
        return playServerSongs(server, songs.shuffled().take(QUEUE_MAX), 0)
    }
    val album = found.albums.firstOrNull { same(wanted, it.name) }
        ?: found.albums.firstOrNull { covers(wanted, it.name, it.artist) }.takeIf { focus == SearchFocus.Album }
    if (album != null && focus in setOf(SearchFocus.Any, SearchFocus.Album)) {
        return playServerSongs(server, server.albumSongs(album.id), 0)
    }
    if (focus == SearchFocus.Any || focus == SearchFocus.Song) {
        val songs = found.songs.filter { covers(wanted, it.title, it.artist, it.album) }
        if (songs.isNotEmpty()) return playServerSongs(server, songs.take(QUEUE_MAX), 0)
    }
    return focus == SearchFocus.Any && playServerPlaylist(server, wanted)
}

private suspend fun PlaybackCoordinator.playServerPlaylist(server: MusicServer, wanted: List<String>): Boolean {
    val playlists = server.playlists()
    val playlist = playlists.firstOrNull { same(wanted, it.name) } ?: playlists.firstOrNull { covers(wanted, it.name) } ?: return false
    return playServerSongs(server, server.playlistSongs(playlist.id), 0)
}

private suspend fun PlaybackCoordinator.playServerSongs(server: MusicServer, songs: List<ServerSong>, index: Int): Boolean {
    if (songs.isEmpty()) return false
    val (items, start) = ServerOffline.queue(server, songs, index, graph.downloads)
    if (items.isEmpty()) return false
    playServer(items, start)
    return true
}

private suspend fun PlaybackCoordinator.playFromDevice(wanted: List<String>, focus: SearchFocus, log: Logger?): Boolean {
    val store = graph.mediaStore ?: return false
    val library = store.allItems()
    if (focus == SearchFocus.Playlist) return playOwnPlaylist(log) { covers(wanted, it) }
    if (focus == SearchFocus.Any || focus == SearchFocus.Artist) {
        val byArtist = library.filter { same(wanted, it.artist) }
            .ifEmpty { if (focus == SearchFocus.Artist) library.filter { covers(wanted, it.artist) } else emptyList() }
        if (playDevice(byArtist.shuffled().take(QUEUE_MAX))) return true
    }
    if (focus == SearchFocus.Any || focus == SearchFocus.Album) {
        val byAlbum = library.filter { same(wanted, it.album) }
            .ifEmpty { if (focus == SearchFocus.Album) library.filter { covers(wanted, it.album, it.artist) } else emptyList() }
        if (playDevice(byAlbum.sortedWith(compareBy({ it.album }, { it.trackNumber ?: Int.MAX_VALUE })))) return true
    }
    if (focus == SearchFocus.Any || focus == SearchFocus.Song) {
        if (playDevice(library.filter { covers(wanted, it.title, it.artist, it.album) }.take(QUEUE_MAX))) return true
    }
    return false
}

/** Plays the first of the playlists kept in the app (the device's, smart, mixed) whose name [named] picks; false when it has no song or cannot be read. */
private suspend fun PlaybackCoordinator.playOwnPlaylist(log: Logger?, named: (String) -> Boolean): Boolean = try {
    val device = graph.mediaStore?.playlists()?.firstOrNull { named(it.name) }
    val smart = smartPlaylistNames(graph).firstOrNull { named(it.second) }
    val mixed = graph.mixedPlaylists?.playlists()?.firstOrNull { named(it.name) }
    when {
        device != null -> playDevice(graph.mediaStore?.playlistItemDetails(device.id).orEmpty().map { it.mediaItem })
        else -> {
            val songs = smart?.let { smartPlaylistSongs(graph, it.first) } ?: mixed?.let { graph.mixedPlaylists?.load(it.id) }
            songs?.let { playMixed(it, 0) }
            songs?.items?.isNotEmpty() == true
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, "a playlist asked for by voice could not be read, asking the sources", e)
    false
}

private fun PlaybackCoordinator.playDevice(songs: List<MediaStoreItem>): Boolean {
    if (songs.isEmpty()) return false
    playLocal(songs, 0)
    return true
}

private suspend fun PlaybackCoordinator.playFromPodcasts(wanted: List<String>, focus: SearchFocus): Boolean {
    if (focus != SearchFocus.Any && focus != SearchFocus.Playlist) return false
    val podcasts = podcasts ?: return false
    val subscriptions = podcasts.subscriptionsNow()
    val podcast = subscriptions.firstOrNull { same(wanted, it.title) }
        ?: subscriptions.firstOrNull { covers(wanted, it.title, it.author) }
        ?: return playDownloadedEpisode(podcasts, wanted)
    val queue = try {
        podcasts.fetch(podcast.feedUrl).let { feed -> feed.episodes.take(QUEUE_MAX).map { feed.podcast to it } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val downloaded = graph.downloadedEpisodes().filter { it.first.title == podcast.title }.ifEmpty { throw e }
        graph.logger?.fork("voice-sources")?.log(Logger.Level.WARN, "the feed of the podcast \"${podcast.title}\" could not be read, playing its downloaded episodes", e)
        downloaded
    }
    if (queue.isEmpty()) return false
    podcasts.play(queue, 0)
    return true
}

private suspend fun PlaybackCoordinator.playDownloadedEpisode(podcasts: PodcastFeature, wanted: List<String>): Boolean {
    val episodes = graph.downloadedEpisodes()
    val index = episodes.indexOfFirst { (_, episode) -> same(wanted, episode.title) }.takeIf { it >= 0 }
        ?: episodes.indexOfFirst { (podcast, episode) -> covers(wanted, episode.title, podcast.title) && !covers(wanted, podcast.title) }
    if (index < 0) return false
    podcasts.play(episodes, index)
    return true
}

private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String?): List<String> = text.orEmpty().lowercase().split(SEPARATORS).filter { it.isNotEmpty() }

private fun same(wanted: List<String>, text: String?): Boolean = words(text) == wanted

private fun covers(wanted: List<String>, vararg texts: String?): Boolean {
    val have = texts.flatMap { words(it) }.toSet()
    return wanted.all { it in have }
}

internal val FAVORITES = setOf("preferiti", "preferite", "preferita", "favorites", "favourites", "favorite", "favourite", "liked")
/** Said alone, a name as likely as a request. */
private val TITLES = setOf("favorite", "favourite", "preferita")
internal val FAVORITES_AROUND =
    setOf("i", "tutti", "tutte", "tutta", "all", "di", "of", "le", "la", "miei", "mie", "mia", "brani", "canzoni", "canzone", "musica", "video", "playlist", "my", "the", "songs", "tracks", "music", "videos")
private const val ARTIST_ALBUMS = 8
internal const val QUEUE_MAX = 50
