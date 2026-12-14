package io.ymusic.ui

import io.sonora.core.spi.playlists.SmartMark
import io.sonora.core.spi.playlists.SmartPlayStat
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSongStats
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.SongSort
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicBrowse
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.player.PlayableItem
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.playhistory.ListenKind
import io.ymusic.ui.playhistory.LocalPlayStat
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.titleKey
import io.ymusic.ui.server.playable
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import io.ymusic.ui.server.errorText as serverErrorText

/** The listening a smart playlist's rules read: device songs by their play-history code, server and YouTube songs by artist and title. */
internal class SmartStats(
    val device: Map<String, LocalPlayStat>,
    val server: Map<String, LocalPlayStat>,
    val youtube: Map<String, LocalPlayStat> = emptyMap(),
    private val marks: Map<String, ItemMark> = emptyMap(),
) : SmartSongStats {
    override fun playOf(song: SmartSong): SmartPlayStat? = when (val s = song as AppSmartSong) {
        is AppSmartSong.Device -> device[s.item.playlistCode]
        is AppSmartSong.Server -> server[titleKey(s.artist, s.title)]
        is AppSmartSong.YouTube -> youtube[titleKey(s.artist, s.title)]
    }?.let { SmartPlayStat(it.watchTimeMs, it.lastPlayedAt) }

    /** The heart and stars as the song's menu shows them: the server's own, else those kept on this device. */
    override fun markOf(song: SmartSong): SmartMark = when (val s = song as AppSmartSong) {
        is AppSmartSong.Device -> marks["uri:${s.item.uri}"]?.let { SmartMark(it.liked, it.rating) } ?: SmartMark()
        is AppSmartSong.Server -> {
            val kept = marks["srv:${s.accountId}:${s.song.id}"]
            SmartMark(s.song.starred || kept?.liked == true, s.song.rating ?: kept?.rating ?: 0)
        }
        is AppSmartSong.YouTube -> {
            val kept = marks["yt:${s.item.videoId}"]
            SmartMark(s.liked || kept?.liked == true, kept?.rating ?: 0)
        }
    }

    companion object {
        val None = SmartStats(emptyMap(), emptyMap())

        suspend fun load(graph: AppGraph): SmartStats {
            val history = graph.playHistory ?: return None
            return SmartStats(
                history.localStats(),
                history.listens.titleStats(ListenKind.Server),
                history.listens.titleStats(ListenKind.YouTube),
                history.marks.all(),
            )
        }
    }
}

/** YouTube's songs for smart playlists: the signed-in account's liked songs and every YouTube song heard in Sonora. */
internal object SmartYouTubeSongs {
    private val lock = Mutex()
    private var memory: Pair<Long, List<AppSmartSong.YouTube>>? = null

    suspend fun load(graph: AppGraph, log: Logger?): List<AppSmartSong.YouTube> {
        val now = Clock.System.now().toEpochMilliseconds()
        lock.withLock { memory }?.takeIf { now - it.first < MEMORY_MS }?.let { return it.second }
        val heard = graph.playHistory?.listens?.heard(ListenKind.YouTube).orEmpty().mapNotNull { listen ->
            (listen.item as? PlayableItem.YtMedia)?.let { AppSmartSong.YouTube(it, listen.album, listen.at) }
        }
        val firstHeard = heard.associateBy { it.item.videoId }
        val liked = if (graph.engines.ytLoginStatus()) likedSongs(graph, log) else emptyList()
        val songs = (liked.map { item -> (firstHeard[item.videoId] ?: AppSmartSong.YouTube(item, null, null)).copy(liked = true) } + heard)
            .distinctBy { it.item.videoId }
        lock.withLock { memory = now to songs }
        return songs
    }

    private suspend fun likedSongs(graph: AppGraph, log: Logger?): List<PlayableItem.YtMedia> {
        val library = graph.engines.extractMusicLibrary(logger = log).sections.flatMap { it.items }
        val url = library.firstOrNull { it.kind == YtFeedItem.KIND_PLAYLIST && it.id.removePrefix("VL") == LIKED }?.url ?: return emptyList()
        val out = mutableListOf<PlayableItem.YtMedia>()
        var continuation: String? = null
        repeat(MAX_PAGES) {
            val page = if (url.startsWith(MusicBrowsePrefix)) {
                graph.engines.extractMusicBrowse(url, continuation, logger = log)
            } else {
                graph.engines.extractPlaylistDetail(url, continuation, logger = log)
            }
            page.sections.flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO }.forEach { out += it.toYtMedia() }
            continuation = page.continuation ?: return out
        }
        return out
    }

    private const val LIKED = "LM"
    private const val MAX_PAGES = 40
    private const val MEMORY_MS = 10 * 60_000L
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
internal suspend fun smartCandidates(graph: AppGraph, playlist: SmartPlaylist, log: Logger?): List<AppSmartSong> = buildList {
    if (SmartPlaylist.DEVICE in playlist.sources) graph.mediaStore?.allItems()?.forEach { add(AppSmartSong.Device(it)) }
    if (SmartPlaylist.YOUTUBE in playlist.sources) addAll(SmartYouTubeSongs.load(graph, log))
    for (accountId in playlist.serverIds) {
        val server = graph.serverRefs.server(accountId) ?: continue
        SmartServerSongs.load(graph, server, log).forEach { add(AppSmartSong.Server(accountId, it)) }
    }
}

/** [playlist]'s songs right now, ready to play from any of its sources. */
internal suspend fun smartPlaylistMixed(graph: AppGraph, playlist: SmartPlaylist, log: Logger?): MixedPlaylistSongs {
    val candidates = smartCandidates(graph, playlist, log)
    val stats = SmartStats.load(graph)
    val picked = withContext(Dispatchers.Default) { graph.smartPlaylists.pick(playlist, candidates, stats, Clock.System.now().toEpochMilliseconds()) }
    val playable = HashMap<AppSmartSong, PlayableItem>()
    picked.filterIsInstance<AppSmartSong.Server>().groupBy { it.accountId }.forEach { (accountId, songs) ->
        val server = graph.serverRefs.server(accountId) ?: return@forEach
        server.playable(songs.map { it.song }).zip(songs).forEach { (item, song) -> playable[song] = item }
    }
    val items = mutableListOf<PlayableItem>()
    val refs = mutableListOf<String?>()
    for (song in picked) {
        when (song) {
            is AppSmartSong.Device -> {
                items += song.item.toLocalMedia()
                refs += null
            }
            is AppSmartSong.Server -> playable[song]?.let {
                items += it
                refs += "${song.accountId}/${song.song.id}"
            }
            is AppSmartSong.YouTube -> {
                items += song.item
                refs += null
            }
        }
    }
    return MixedPlaylistSongs(playlist.name, items, refs)
}

/** Source [key]'s songs for the editor (YouTube or a server account); a failure is told through [notice] and reads as no songs. */
internal suspend fun smartEditorSourceSongs(graph: AppGraph, key: String, log: Logger?, notice: suspend (String) -> Unit): List<AppSmartSong> = try {
    if (key == SmartPlaylist.YOUTUBE) {
        SmartYouTubeSongs.load(graph, log)
    } else {
        val server = graph.serverRefs.server(key)
        server?.let { SmartServerSongs.load(graph, it, log).map { song -> AppSmartSong.Server(key, song) } }.orEmpty()
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, "smart playlist editor could not read a source's songs", e)
    notice(getString(serverErrorText(e)))
    emptyList()
}
