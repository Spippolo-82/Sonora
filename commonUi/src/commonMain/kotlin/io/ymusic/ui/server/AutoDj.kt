package io.ymusic.ui.server

import io.ymusic.download.DownloadService
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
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
    private val downloads: DownloadService?,
    private val library: BetterMediaStore?,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    val enabled: StateFlow<Boolean> = settings.flow(AppSettings.autoDj)

    val server: StateFlow<MusicServer?> = ServerSettings.accountFlow(settings)
        .map { account -> account?.let { MusicServer.create(it, settings) } }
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
    private data class Seed(val uri: String, val server: MusicServer?, val songId: String?, val mediaId: Long?)

    private suspend fun seedOf(server: MusicServer?, queue: QueueState, threshold: Int): Seed? {
        val current = queue.currentItem as? PlayableItem.LocalMedia ?: return null
        if (queue.loopMode == LoopMode.All || queue.more != null) return null
        if (queue.items.size - 1 - queue.currentIndex >= threshold.coerceIn(1, 10)) return null
        val songId = server?.let { ServerOffline.songIdOf(it, current.uri, downloads) }
        if (songId != null) return Seed(current.uri, server, songId, null)
        val mediaId = current.mediaId?.takeIf { library != null } ?: return null
        return Seed(current.uri, null, null, mediaId)
    }

    private suspend fun refill(seed: Seed) {
        if (seed.uri in asked) return
        asked.addLast(seed.uri)
        if (asked.size > ASKED_MAX) asked.removeFirst()
        val count = settings.flow(AppSettings.autoDjCount).value.coerceIn(1, 20)
        val items = try {
            if (seed.server != null && seed.songId != null) fromServer(seed.server, seed.songId, count) else fromLibrary(seed, count)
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

    private suspend fun fromServer(server: MusicServer, songId: String, count: Int): List<PlayableItem.LocalMedia> {
        val downloaded = ServerOffline.downloaded(downloads)
        val queued = player.queue.value.items.mapNotNullTo(HashSet()) { item ->
            (item as? PlayableItem.LocalMedia)?.uri?.let { uri -> server.songIdOf(uri) ?: downloaded.entries.firstOrNull { it.value == uri }?.key }
        }
        val songs = server.similarSongs(songId, count * 2).filter { it.id !in queued }.distinctBy { it.id }.take(count)
        return ServerOffline.queue(server, songs, 0, downloads).first
    }

    /** The seed's artist's other songs, then its genre's, then any, none already queued, shuffled within each. */
    private suspend fun fromLibrary(seed: Seed, count: Int): List<PlayableItem.LocalMedia> {
        val store = library ?: return emptyList()
        val all = withContext(Dispatchers.Default) { store.allItems() }
        val song = all.firstOrNull { it.id == seed.mediaId } ?: return emptyList()
        val queued = player.queue.value.items.mapNotNullTo(HashSet()) { (it as? PlayableItem.LocalMedia)?.mediaId }
        val candidates = all.filter { it.id !in queued && it.id != song.id }
        fun same(a: String?, b: String?) = a != null && b != null && a.trim().equals(b.trim(), ignoreCase = true)
        val picked = LinkedHashSet<MediaStoreItem>()
        for (tier in listOf(
            candidates.filter { same(it.artist, song.artist) },
            candidates.filter { same(it.genre, song.genre) },
            candidates,
        )) {
            tier.shuffled().forEach { if (picked.size < count) picked += it }
            if (picked.size >= count) break
        }
        return picked.map { it.toLocalMedia() }
    }

    private companion object {
        const val ASKED_MAX = 32
    }
}
