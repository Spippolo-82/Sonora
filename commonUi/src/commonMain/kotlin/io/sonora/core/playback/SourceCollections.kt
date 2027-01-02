package io.sonora.core.playback

import io.sonora.core.model.AlbumRef
import io.sonora.core.spi.CollectionTrack
import io.sonora.core.spi.LibraryTracksCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.capability
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServerCapability
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ServerSongsCodec
import io.ymusic.ui.librarySaveKey
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.playhistory.LocalPlayStat
import io.ymusic.ui.playhistory.titleKey
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/** A song of a source's library; [item] is what played when it was heard here, for a source that lists only favorites. */
internal class CollectedSong(val of: CollectionTrack, val item: PlayableItem? = null)

/** The sources' whole libraries, for smart playlists, radio and Auto DJ: read once, then kept a while. */
internal class SourceCollections(private val graph: AppGraph, private val log: Logger?) {
    private val lock = Mutex()
    private val memory = HashMap<String, Pair<Long, List<CollectedSong>>>()

    /** Every song of [source]; empty for one that lists none. */
    suspend fun songs(source: MusicSourceExtension): List<CollectedSong> {
        val library = source.capability<LibraryTracksCapability>() ?: return emptyList()
        if (source.sourceType == LocalSource.SOURCE_TYPE) return library.libraryTracks().map { CollectedSong(it) }
        val key = "${source.sourceType}/${source.id}"
        val now = Clock.System.now().toEpochMilliseconds()
        lock.withLock { memory[key] }?.takeIf { now - it.first < MEMORY_MS }?.let { return current(it) }
        val saved = source.capability<MusicServerCapability>()?.let { saved(it.server, now) }
        val songs = saved?.second ?: try {
            library.libraryTracks()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val old = source.capability<MusicServerCapability>()?.let { saved(it.server, now, within = Long.MAX_VALUE) } ?: throw e
            log?.log(Logger.Level.WARN, "a library could not be read, using the one saved last", e)
            return current(old.first to old.second.map { CollectedSong(it) })
        }
        val all = if (library.wholeLibrary) songs.map { CollectedSong(it) } else withHeard(songs, source)
        val read = (saved?.first ?: now) to all
        lock.withLock { memory[key] = read }
        return current(read)
    }

    /** The songs of [read] without the hearts and stars taken away since. */
    private suspend fun current(read: Pair<Long, List<CollectedSong>>): List<CollectedSong> {
        val taken = graph.takenMarks.after(read.first)
        if (taken.none) return read.second
        return read.second.map { song ->
            val uri = song.of.track.uri
            val heart = taken.heart(uri)
            val stars = taken.stars(uri)
            if (!heart && !stars) song else CollectedSong(song.of.copy(favorite = song.of.favorite.takeIf { !heart }, rating = song.of.rating.takeIf { !stars }), song.item)
        }
    }

    /** How much each of [source]'s songs was heard here, by [titleKey]. */
    suspend fun heard(source: MusicSourceExtension): Map<String, LocalPlayStat> =
        graph.playHistory?.listens?.titleStats(kindOf(source)).orEmpty()

    /** The song list the Library saved of [server] and when, while it is younger than [within]. */
    private suspend fun saved(server: MusicServer, now: Long, within: Long = SAVED_MS): Pair<Long, List<CollectionTrack>>? {
        val key = librarySaveKey(server.account.id, SearchKind.Songs)
        val cache = graph.playHistory?.screenCache ?: return null
        val at = cache.savedAt(key)?.takeIf { now - it < within } ?: return null
        return try {
            cache.read(key)?.let { text ->
                at to ServerSongsCodec.decode(text).map { song ->
                    val track = song.canonicalTrack(server.account).copy(artworkUrl = song.coverId?.let { server.coverUrl(it, ART_SIZE) })
                    CollectionTrack(track, song.addedAt, song.starred, song.rating)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "saved songs $key could not be read", e)
            null
        }
    }

    private suspend fun withHeard(favorites: List<CollectionTrack>, source: MusicSourceExtension): List<CollectedSong> {
        val heard = graph.playHistory?.listens?.heard(kindOf(source)).orEmpty().mapNotNull { listen ->
            val item = listen.item ?: return@mapNotNull null
            val uri = graph.tracks.uriOf(item)?.takeIf { it.sourceType == source.sourceType && it.instanceId == source.id } ?: return@mapNotNull null
            val track = item.canonicalTrack(uri, episode = false)
            CollectedSong(CollectionTrack(track.copy(album = track.album ?: listen.album?.let { AlbumRef(it) }), addedAt = listen.at), item)
        }
        val firstHeard = heard.associateBy { it.of.track.uri }
        val listed = favorites.map { song -> firstHeard[song.track.uri]?.let { CollectedSong(it.of.copy(favorite = true), it.item) } ?: CollectedSong(song) }
        return (listed + heard).distinctBy { it.of.track.uri }
    }

    private fun kindOf(source: MusicSourceExtension) =
        if (source.sourceType == YouTubeSource.SOURCE_TYPE) ListenKind.YouTube else ListenKind.Server

    private companion object {
        const val MEMORY_MS = 10 * 60_000L
        const val SAVED_MS = 24 * 60 * 60_000L
        const val ART_SIZE = 600
    }
}
