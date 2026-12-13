package io.ymusic.ui

import io.ymusic.player.PlayableItem
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.playhistory.LocalPlayStat
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.titleKey
import io.ymusic.ui.server.LibraryFilter
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerSong
import io.ymusic.ui.server.SongSort
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import io.ymusic.ui.server.errorText as serverErrorText

/** The listening a smart playlist's rules read: device songs by their play-history code, server songs by artist and title. */
internal class SmartStats(val device: Map<String, LocalPlayStat>, val server: Map<String, LocalPlayStat>) {
    fun of(song: SmartSong): LocalPlayStat? = when (song) {
        is SmartSong.Device -> device[song.item.playlistCode]
        is SmartSong.Server -> server[titleKey(song.artist, song.title)]
    }

    companion object {
        val None = SmartStats(emptyMap(), emptyMap())

        suspend fun load(graph: AppGraph): SmartStats {
            val history = graph.playHistory ?: return None
            return SmartStats(history.localStats(), history.listens.titleStats(ListenKind.Server))
        }
    }
}

/** Every song of a music server, for smart playlists: the saved library list while it is fresh, else fetched again. */
internal object SmartServerSongs {
    private val lock = Mutex()
    private val memory = HashMap<String, Pair<Long, List<ServerSong>>>()

    suspend fun load(graph: AppGraph, server: MusicServer, log: Logger?): List<ServerSong> {
        val key = librarySaveKey(server.account.id, SearchKind.Songs)
        val now = Clock.System.now().toEpochMilliseconds()
        lock.withLock { memory[key] }?.takeIf { now - it.first < MEMORY_MS }?.let { return it.second }
        val cache = graph.playHistory?.screenCache
        val saved = cache?.savedAt(key)?.takeIf { now - it < SAVED_MS }?.let { at ->
            try {
                cache.read(key)?.let { at to ServerSongsCodec.decode(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "saved songs $key could not be read", e)
                null
            }
        }
        val songs = saved?.second ?: fetch(server)
        lock.withLock { memory[key] = (saved?.first ?: now) to songs }
        return songs
    }

    private suspend fun fetch(server: MusicServer): List<ServerSong> {
        val all = mutableListOf<ServerSong>()
        while (true) {
            val next = server.songs(SongSort.Title, LibraryFilter(), start = all.size, count = SERVER_PAGE)
            all += next
            if (next.size < SERVER_PAGE) return all
        }
    }

    private const val MEMORY_MS = 10 * 60_000L
    private const val SAVED_MS = 24 * 60 * 60_000L
}

/** The songs of [playlist]'s sources its rules pick; a server that is gone adds nothing. */
internal suspend fun smartCandidates(graph: AppGraph, playlist: SmartPlaylist, log: Logger?): List<SmartSong> = buildList {
    if (SmartPlaylist.DEVICE in playlist.sources) graph.mediaStore?.allItems()?.forEach { add(SmartSong.Device(it)) }
    for (accountId in playlist.serverIds) {
        val server = graph.serverRefs.server(accountId) ?: continue
        SmartServerSongs.load(graph, server, log).forEach { add(SmartSong.Server(accountId, it)) }
    }
}

/** [playlist]'s songs right now, ready to play from any of its sources. */
internal suspend fun smartPlaylistMixed(graph: AppGraph, playlist: SmartPlaylist, log: Logger?): MixedPlaylistSongs {
    val candidates = smartCandidates(graph, playlist, log)
    val stats = SmartStats.load(graph)
    val picked = withContext(Dispatchers.Default) { playlist.pick(candidates, stats::of, Clock.System.now().toEpochMilliseconds()) }
    val playable = HashMap<SmartSong, PlayableItem>()
    picked.filterIsInstance<SmartSong.Server>().groupBy { it.accountId }.forEach { (accountId, songs) ->
        val server = graph.serverRefs.server(accountId) ?: return@forEach
        server.playable(songs.map { it.song }).zip(songs).forEach { (item, song) -> playable[song] = item }
    }
    val items = mutableListOf<PlayableItem>()
    val refs = mutableListOf<String?>()
    for (song in picked) {
        when (song) {
            is SmartSong.Device -> {
                items += song.item.toLocalMedia()
                refs += null
            }
            is SmartSong.Server -> playable[song]?.let {
                items += it
                refs += "${song.accountId}/${song.song.id}"
            }
        }
    }
    return MixedPlaylistSongs(playlist.name, items, refs)
}

/** Server [accountId]'s songs for the editor; a failure is told through [notice] and reads as no songs. */
internal suspend fun smartEditorServerSongs(graph: AppGraph, accountId: String, log: Logger?, notice: suspend (String) -> Unit): List<ServerSong> {
    val server = graph.serverRefs.server(accountId) ?: return emptyList()
    return try {
        SmartServerSongs.load(graph, server, log)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "smart playlist editor could not read a server's songs", e)
        notice(getString(serverErrorText(e)))
        emptyList()
    }
}
