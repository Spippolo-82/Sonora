package io.ymusic.ui.server

import io.ymusic.download.DownloadService
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueState
import io.ymusic.settings.SettingsStore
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
 * Keeps a server song's queue going: when it reaches its last song, the server's mix seeded by that song
 * is appended. Only a queue that would end does this; repeat-all and a playlist with more pages don't.
 */
class AutoDj(
    private val player: Player,
    private val settings: SettingsStore,
    private val downloads: DownloadService?,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, false)

    val server: StateFlow<MusicServer?> = ServerSettings.accountFlow(settings)
        .map { account -> account?.let { MusicServer.create(it, settings) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** Whether a server is signed in, the only source Auto DJ draws from. */
    val available: StateFlow<Boolean> = server.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    /** Seeds already asked for, so a mix that adds nothing new isn't asked for again. */
    private val asked = ArrayDeque<String>()

    init {
        scope.launch {
            combine(enabled, server, player.queue) { on, server, queue -> if (on && server != null) seedOf(server, queue) else null }
                .distinctUntilChanged()
                .collectLatest { seed -> if (seed != null) refill(seed) }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        settings.putBoolean(ENABLED, on)
    }

    private data class Seed(val server: MusicServer, val uri: String, val songId: String)

    private suspend fun seedOf(server: MusicServer, queue: QueueState): Seed? {
        val current = queue.currentItem as? PlayableItem.LocalMedia ?: return null
        if (queue.loopMode == LoopMode.All || queue.more != null) return null
        if (queue.items.size - 1 - queue.currentIndex >= REFILL_THRESHOLD) return null
        val songId = ServerOffline.songIdOf(server, current.uri, downloads) ?: return null
        return Seed(server, current.uri, songId)
    }

    private suspend fun refill(seed: Seed) {
        if (seed.uri in asked) return
        asked.addLast(seed.uri)
        if (asked.size > ASKED_MAX) asked.removeFirst()
        val items = try {
            val downloaded = ServerOffline.downloaded(downloads)
            val queued = player.queue.value.items.mapNotNullTo(HashSet()) { item ->
                (item as? PlayableItem.LocalMedia)?.uri?.let { uri -> seed.server.songIdOf(uri) ?: downloaded.entries.firstOrNull { it.value == uri }?.key }
            }
            val songs = seed.server.similarSongs(seed.songId, REFILL_COUNT).filter { it.id !in queued }.distinctBy { it.id }
            ServerOffline.queue(seed.server, songs, 0, downloads).first
        } catch (e: CancellationException) {
            asked.remove(seed.uri)
            throw e
        } catch (e: Exception) {
            asked.remove(seed.uri)
            log?.fork("autodj", mapOf("songId" to seed.songId))?.log(Logger.Level.WARN, "auto dj refill failed", e)
            return
        }
        if (items.isEmpty()) return
        withContext(Dispatchers.Main) {
            if ((player.queue.value.currentItem as? PlayableItem.LocalMedia)?.uri == seed.uri) player.add(items)
        }
    }

    private companion object {
        const val ENABLED = "autodj.enabled"
        const val REFILL_THRESHOLD = 1
        const val REFILL_COUNT = 10
        const val ASKED_MAX = 32
    }
}
