package io.ymusic.ui.auto

import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchFocus
import io.ymusic.ui.isSmartPlaylistId
import io.ymusic.ui.playFromSearch
import io.ymusic.ui.podcast.PodcastDirectory
import io.ymusic.ui.podcast.toPlayable
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.ServerSong
import io.ymusic.ui.smartPlaylistNames
import io.ymusic.ui.smartPlaylistSongs
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException

/**
 * Play what a voice request asks for from the sources the Android Auto settings switch on, in their order: the
 * first that holds a match plays it. A source only matches when every word of [query] is in what it found, so a
 * loose server or YouTube hit never shadows a better source further down. False when nothing matched.
 */
suspend fun PlaybackCoordinator.playFromVoice(query: String, focus: SearchFocus): Boolean {
    val wanted = words(query)
    if (wanted.isEmpty()) return false
    val log = graph.logger?.fork("voice-sources")
    for (source in AutoConfig.voiceSources(graph.settings).filter { it.on }.map { it.item }) {
        val played = try {
            when (source) {
                VoiceSource.Server -> playFromServer(wanted, focus)
                VoiceSource.Device -> playFromDevice(wanted, focus)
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
    return false
}

private suspend fun PlaybackCoordinator.playFromServer(wanted: List<String>, focus: SearchFocus): Boolean {
    val server = autoDj.server.value ?: return false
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

private suspend fun PlaybackCoordinator.playFromDevice(wanted: List<String>, focus: SearchFocus): Boolean {
    val store = graph.mediaStore ?: return false
    val library = store.allItems()
    if (focus == SearchFocus.Playlist || focus == SearchFocus.Any) {
        val playlists = store.playlists().map { it.id to it.name } + smartPlaylistNames(graph.settings)
        val playlist = playlists.firstOrNull { same(wanted, it.second) }
            ?: playlists.firstOrNull { covers(wanted, it.second) }.takeIf { focus == SearchFocus.Playlist }
        if (playlist != null) {
            val id = playlist.first
            val songs = if (isSmartPlaylistId(id)) smartPlaylistSongs(graph, id) else store.playlistItemDetails(id).map { it.mediaItem }
            if (playDevice(songs)) return true
        }
        if (focus == SearchFocus.Playlist) return false
    }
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

private fun PlaybackCoordinator.playDevice(songs: List<MediaStoreItem>): Boolean {
    if (songs.isEmpty()) return false
    playLocal(songs, 0)
    return true
}

private suspend fun PlaybackCoordinator.playFromPodcasts(wanted: List<String>, focus: SearchFocus): Boolean {
    if (focus != SearchFocus.Any && focus != SearchFocus.Playlist) return false
    val subscriptions = podcasts.subscriptionsNow()
    val podcast = subscriptions.firstOrNull { same(wanted, it.title) }
        ?: subscriptions.firstOrNull { covers(wanted, it.title, it.author) }
        ?: return false
    val feed = PodcastDirectory.fetch(podcast.feedUrl)
    val queue = feed.episodes.take(QUEUE_MAX).map { it.toPlayable(feed.podcast) }
    if (queue.isEmpty()) return false
    podcastProgress.track(queue.map { it.uri })
    playServer(queue, 0)
    return true
}

private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

private fun words(text: String?): List<String> = text.orEmpty().lowercase().split(SEPARATORS).filter { it.isNotEmpty() }

private fun same(wanted: List<String>, text: String?): Boolean = words(text) == wanted

/** Every word of [query] is somewhere in [texts], case and punctuation aside. */
fun coversEveryWord(query: String, vararg texts: String?): Boolean = words(query).let { it.isNotEmpty() && covers(it, *texts) }

private fun covers(wanted: List<String>, vararg texts: String?): Boolean {
    val have = texts.flatMap { words(it) }.toSet()
    return wanted.all { it in have }
}

private const val ARTIST_ALBUMS = 8
private const val QUEUE_MAX = 50
