package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.ymusic.download.DownloadService
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.toLocalMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps a queue going: when fewer than [AppSettings.autoDjThreshold] songs are left after the current one, songs
 * like it are appended, [AppSettings.autoDjCount] at a time: the server's mix for a server song (random songs when
 * the server has no mix), the same artist's and genre's songs from the phone's library for a library song. Only a
 * queue that would end does this; repeat-all and a playlist with more pages don't.
 */
class AutoDj(
    private val player: Player,
    private val settings: SettingsStore,
    servers: MusicServers,
    private val downloads: DownloadService?,
    private val library: BetterMediaStore?,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    val enabled: StateFlow<Boolean> = settings.flow(AppSettings.autoDj)

    val server: StateFlow<MusicServer?> = servers.accountFlow()
        .map { account -> account?.let { servers.create(it) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Whether there is anything to draw from: a signed-in server or the phone's library. */
    val available: StateFlow<Boolean> = server.map { it != null || library != null }.stateIn(scope, SharingStarted.Eagerly, false)

    /** Seeds already asked for, so a mix that adds nothing new isn't asked for again. */
    private val asked = ArrayDeque<String>()

    init {
        scope.launch {
            combine(
                enabled,
                server,
                player.queue,
                settings.flow(AppSettings.autoDjThreshold),
            ) { on, server, queue, threshold -> if (on) seedOf(server, queue, threshold) else null }
                .distinctUntilChanged()
                .collectLatest { seed -> if (seed != null) refill(seed) }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        settings.put(AppSettings.autoDj, on)
    }

    /** The song the next songs are picked from: a server song ([songId]) or a library one ([mediaId]). */
    private data class Seed(val uri: String, val artist: String?, val server: MusicServer?, val songId: String?, val mediaId: Long?)

    private suspend fun seedOf(server: MusicServer?, queue: QueueState, threshold: Int): Seed? {
        val current = queue.currentItem as? PlayableItem.LocalMedia ?: return null
        if (queue.loopMode == LoopMode.All || queue.more != null) return null
        if (queue.items.size - 1 - queue.currentIndex >= threshold.coerceIn(1, 10)) return null
        val songId = server?.let { ServerOffline.songIdOf(it, current.uri, downloads) }
        if (songId != null) return Seed(current.uri, current.artist, server, songId, null)
        val mediaId = current.mediaId?.takeIf { library != null } ?: return null
        return Seed(current.uri, current.artist, server, null, mediaId)
    }

    private suspend fun refill(seed: Seed) {
        if (seed.uri in asked) return
        asked.addLast(seed.uri)
        if (asked.size > ASKED_MAX) asked.removeFirst()
        val count = settings.flow(AppSettings.autoDjCount).value.coerceIn(1, 20)
        val items = try {
            pick(tiers(seed, count), count)
        } catch (e: CancellationException) {
            asked.remove(seed.uri)
            throw e
        } catch (e: Exception) {
            asked.remove(seed.uri)
            log?.fork("autodj", mapOf("songId" to (seed.songId ?: seed.mediaId.toString())))?.log(Logger.Level.WARN, "auto dj refill failed", e)
            return
        }
        if (items.isEmpty()) return
        withContext(Dispatchers.Main) {
            if ((player.queue.value.currentItem as? PlayableItem.LocalMedia)?.uri == seed.uri) player.add(items)
        }
    }

    /**
     * The candidates, best first: a server song's mix, or a library song's artist, genre, then any. With
     * [AppSettings.autoDjAllSources] the same artist's songs from the other source join the first tier.
     */
    private suspend fun tiers(seed: Seed, count: Int): List<List<PlayableItem.LocalMedia>> {
        val everywhere = settings.flow(AppSettings.autoDjAllSources).value
        if (seed.server != null && seed.songId != null) {
            val similar = fromServer(seed.server, seed.songId, count)
            val mine = if (everywhere) libraryTiers(null, seed.artist).firstOrNull().orEmpty() else emptyList()
            return listOf(similar + mine)
        }
        val tiers = libraryTiers(seed.mediaId, seed.artist)
        if (!everywhere || seed.server == null || tiers.isEmpty()) return tiers
        return listOf(tiers.first() + serverByArtist(seed.server, seed.artist, count)) + tiers.drop(1)
    }

    private suspend fun fromServer(server: MusicServer, songId: String, count: Int): List<PlayableItem.LocalMedia> {
        val downloaded = ServerOffline.downloaded(downloads, server)
        val queued = player.queue.value.items.mapNotNullTo(HashSet()) { item ->
            (item as? PlayableItem.LocalMedia)?.uri?.let { uri -> server.songIdOf(uri) ?: downloaded.entries.firstOrNull { it.value == uri }?.key }
        }
        val songs = server.similarSongs(songId, count * 2).filter { it.id !in queued }.distinctBy { it.id }.take(count)
        return ServerOffline.queue(server, songs, 0, downloads).first
    }

    /** The server's songs by [artist], matched by name; none when the server can't be reached. */
    private suspend fun serverByArtist(server: MusicServer, artist: String?, count: Int): List<PlayableItem.LocalMedia> {
        val name = artist?.let(::keyOf)?.takeIf { it.isNotEmpty() } ?: return emptyList()
        return try {
            val found = server.search(artist).artists.firstOrNull { keyOf(it.name) == name } ?: return emptyList()
            val songs = server.artistAlbums(found.id).shuffled().take(ARTIST_ALBUMS).flatMap { server.albumSongs(it.id) }
            ServerOffline.queue(server, songs.shuffled().take(count * 2), 0, downloads).first
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork("autodj", mapOf("artist" to artist))?.log(Logger.Level.WARN, "the server's songs by the artist are unavailable", e)
            emptyList()
        }
    }

    /** The library's songs by the seed's artist, then its genre's, then any; empty without a library. A seed
     *  that isn't in the library ([mediaId] null) gives its artist's tier only. */
    private suspend fun libraryTiers(mediaId: Long?, artist: String?): List<List<PlayableItem.LocalMedia>> {
        val store = library ?: return emptyList()
        val all = withContext(Dispatchers.Default) { store.allItems() }
        val song = mediaId?.let { id -> all.firstOrNull { it.id == id } }
        if (mediaId != null && song == null) return emptyList()
        val name = (song?.artist ?: artist)?.let(::keyOf)?.takeIf { it.isNotEmpty() }
        val candidates = all.filter { it.id != song?.id }
        val byArtist = if (name == null) emptyList() else candidates.filter { it.artist?.let(::keyOf) == name }
        if (song == null) return listOf(byArtist.map { it.toLocalMedia() })
        fun same(a: String?, b: String?) = a != null && b != null && a.trim().equals(b.trim(), ignoreCase = true)
        return listOf(byArtist, candidates.filter { same(it.genre, song.genre) }, candidates).map { tier -> tier.map { it.toLocalMedia() } }
    }

    /** Up to [count] songs, a tier before the next and shuffled within it, none already queued; a song both
     *  sources hold is one, played from the phone. */
    private fun pick(tiers: List<List<PlayableItem.LocalMedia>>, count: Int): List<PlayableItem.LocalMedia> {
        val queued = player.queue.value.items.mapNotNullTo(HashSet()) { (it as? PlayableItem.LocalMedia)?.let(::songKey) }
        val best = LinkedHashMap<String, Pair<Int, PlayableItem.LocalMedia>>()
        tiers.forEachIndexed { tier, items ->
            items.forEach { item ->
                val key = songKey(item)
                if (key in queued) return@forEach
                val held = best[key]
                if (held == null || held.second.mediaId == null && item.mediaId != null) best[key] = minOf(tier, held?.first ?: tier) to item
            }
        }
        return best.values.groupBy { it.first }.entries.sortedBy { it.key }.flatMap { it.value.shuffled() }.map { it.second }.take(count)
    }

    private companion object {
        const val ASKED_MAX = 32
        const val ARTIST_ALBUMS = 4
        val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

        fun keyOf(text: String): String = text.lowercase().replace(NOT_WORD, "")

        fun songKey(item: PlayableItem.LocalMedia): String {
            val title = item.title?.let(::keyOf).orEmpty()
            return if (title.isEmpty()) item.uri else title + "|" + item.artist?.let(::keyOf).orEmpty()
        }
    }
}
