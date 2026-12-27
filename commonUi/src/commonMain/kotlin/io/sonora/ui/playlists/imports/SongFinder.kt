package io.sonora.ui.playlists.imports

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.playback.SourceTracks
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SearchableCapability
import io.sonora.core.spi.capability
import io.sonora.core.spi.playlists.WantedSong
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.sources.pages.artistNames
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.musicSearch
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.playhistory.entriesOf
import io.ymusic.ui.server.playable
import io.ymusic.ui.toLocalMedia
import io.ymusic.ui.toYtMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** A song a source has; [serverRef] is the [SourceTracks.refOf] of a server's or another source's. */
internal class FoundSong(val item: PlayableItem, val serverRef: String?, val match: SongMatch) {
    val sure: Boolean get() = match == SongMatch.Sure

    fun picked() = FoundSong(item, serverRef, SongMatch.Sure)

    fun entry(): JsonObject = entriesOf(listOf(item), listOf(serverRef)).single()
}

/**
 * Looks songs up in [places] (the keys of the sources menu), in that order: the first sure match wins, a doubtful one
 * only when no place has a sure one. A place that keeps failing is left alone; [failures] says which did not answer
 * and why. Main thread only, as its state is.
 */
internal class SongFinder(private val graph: AppGraph, private val places: List<String>, private val log: Logger?) {
    private val failed = mutableMapOf<String, Throwable>()
    private val failuresInARow = mutableMapOf<String, Int>()
    private var library: Map<String, List<MediaStoreItem>>? = null

    val failures: Map<String, Throwable> get() = failed

    /** Looks for each of [songs], reporting every answer as it comes; null where no place has the song. */
    suspend fun find(songs: Collection<WantedSong>, onAnswer: (WantedSong, FoundSong?) -> Unit) = coroutineScope {
        if (AppSource.Local.key in places) loadLibrary()
        val gate = Semaphore(LOOKUPS_AT_ONCE)
        songs.forEach { song ->
            gate.acquire()
            launch {
                try {
                    onAnswer(song, findOne(song))
                } finally {
                    gate.release()
                }
            }
        }
    }

    private suspend fun findOne(song: WantedSong): FoundSong? {
        var doubtful: FoundSong? = null
        for (place in places) {
            val found = ask(place) { best(place, song) } ?: continue
            if (found.sure) return found
            if (doubtful == null) doubtful = found
        }
        return doubtful
    }

    /** What every place answers to [query] as typed, for the user to pick from, in the places' order. */
    suspend fun search(query: String): List<FoundSong> = coroutineScope {
        if (AppSource.Local.key in places) loadLibrary()
        places.map { place -> async { ask(place) { byHand(place, query) }.orEmpty() } }.awaitAll().flatten()
    }

    private suspend fun <T> ask(place: String, request: suspend () -> T): T? {
        if ((failuresInARow[place] ?: 0) >= FAILURES_TO_GIVE_UP) return null
        return try {
            request().also { failuresInARow[place] = 0 }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork("place", mapOf("place" to place.substringBefore(':')))?.log(Logger.Level.WARN, "a source failed to look a song up", e)
            failed[place] = e
            failuresInARow[place] = (failuresInARow[place] ?: 0) + 1
            null
        }
    }

    private suspend fun best(place: String, song: WantedSong): FoundSong? = when (place) {
        AppSource.Local.key -> closest(song, library.orEmpty()[SongTitle(song.title).key].orEmpty(), { it.title }, { it.artist }, { it.durationMs })
            ?.let { (item, match) -> FoundSong(item.toLocalMedia(), null, match) }
        AppSource.YouTubeMusic.key -> closest(song, youtube(listOf(mainArtist(song.artist), song.title).joinToString(" ").trim()), { it.title }, { it.channelTitle }, { it.durationMs })
            ?.let { (item, match) -> FoundSong(item.toYtMedia(), null, match) }
        else -> serverOf(place)?.let { server ->
            twice(song) { query -> closest(song, server.search(query).songs, { it.title }, { it.artist }, { it.durationMs }) }
                ?.let { (item, match) -> streamed(server, listOf(item)).single().let { FoundSong(it.item, it.serverRef, match) } }
        } ?: otherSourceAt(graph, place)?.let { source ->
            twice(song) { query -> closest(song, tracks(source, query), { it.title }, { it.artistNames() }, { it.durationMs }) }
                ?.let { (track, match) -> playing(listOf(track), match).singleOrNull() }
        }
    }

    /** [look]s for [song] by its title, then, short of a sure match, by its artist too. */
    private suspend fun <T> twice(song: WantedSong, look: suspend (String) -> Pair<T, SongMatch>?): Pair<T, SongMatch>? {
        val title = song.title.substringBefore(" - ").substringBefore(" (").trim().ifEmpty { song.title }
        val first = look(title)
        return if (first?.second == SongMatch.Sure || song.artist.isBlank()) first else look("${mainArtist(song.artist)} $title") ?: first
    }

    private suspend fun byHand(place: String, query: String): List<FoundSong> = when (place) {
        AppSource.Local.key -> {
            val words = query.lowercase().split(' ').filter { it.isNotBlank() }
            withContext(Dispatchers.Default) { library.orEmpty().values.flatten().filter { item -> words.all { word -> "${item.title} ${item.artist.orEmpty()} ${item.album.orEmpty()}".contains(word, ignoreCase = true) } } }
                .take(HITS_BY_HAND)
                .map { FoundSong(it.toLocalMedia(), null, SongMatch.Sure) }
        }
        AppSource.YouTubeMusic.key -> youtube(query).take(HITS_BY_HAND).map { FoundSong(it.toYtMedia(), null, SongMatch.Sure) }
        else -> serverOf(place)?.let { server -> streamed(server, server.search(query).songs.take(HITS_BY_HAND)) }
            ?: otherSourceAt(graph, place)?.let { source -> playing(tracks(source, query).take(HITS_BY_HAND), SongMatch.Sure) }.orEmpty()
    }

    /** The best match among [candidates]: a sure one before a doubtful one, then the closest length. */
    private suspend fun <T> closest(song: WantedSong, candidates: List<T>, title: (T) -> String, artist: (T) -> String?, durationMs: (T) -> Long?): Pair<T, SongMatch>? = withContext(Dispatchers.Default) {
        candidates.mapNotNull { item -> matchOf(song, title(item), artist(item), durationMs(item))?.let { item to it } }
            .minWithOrNull(compareBy({ it.second }, { durationGap(song, durationMs(it.first)) ?: Long.MAX_VALUE }))
    }

    private suspend fun youtube(query: String): List<YtFeedItem> =
        graph.engines.musicSearch(query = query, logger = log?.fork("youtube-music")).sections
            .flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO && !it.live }.distinctBy { it.id }

    private suspend fun streamed(server: MusicServer, songs: List<ServerSong>): List<FoundSong> =
        songs.zip(server.playable(songs)).map { (song, item) -> FoundSong(item, "${server.account.id}/${song.id}", SongMatch.Sure) }

    private suspend fun tracks(source: MusicSourceExtension, query: String): List<CanonicalTrack> =
        source.capability<SearchableCapability>()?.search(query, setOf(MediaEntityType.Track), SOURCE_HITS)?.tracks.orEmpty()

    /** [tracks] ready to play, without the ones their source can't play now. */
    private suspend fun playing(tracks: List<CanonicalTrack>, match: SongMatch): List<FoundSong> =
        tracks.zip(graph.tracks.items(tracks)).mapNotNull { (track, item) -> item?.let { FoundSong(it, SourceTracks.refOf(track.uri), match) } }

    private fun serverOf(place: String): MusicServer? = graph.serverRefs.server(place.substringAfter(':'))

    private suspend fun loadLibrary() {
        if (library != null) return
        val store = graph.mediaStore ?: return
        library = withContext(Dispatchers.IO) { store.allItems().groupBy { SongTitle(it.title).key } }
    }

    private companion object {
        const val LOOKUPS_AT_ONCE = 4
        const val FAILURES_TO_GIVE_UP = 3
        const val HITS_BY_HAND = 8
        const val SOURCE_HITS = 20
    }
}
