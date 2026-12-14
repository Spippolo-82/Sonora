package io.ymusic.ui.server

import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerPlayQueue
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueOrigin
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Keeps the play queue on the music server too (Subsonic's savePlayQueue), so another device, Sonora or any
 * other client, can pick it up where it was left, wherever it is. Only the server's own songs are saved.
 */
@OptIn(FlowPreview::class)
class ServerQueueSync(
    private val player: Player,
    private val settings: SettingsStore,
    val server: StateFlow<MusicServer?>,
    scope: CoroutineScope,
    log: Logger?,
) {
    private val log = log?.fork("server-queue")

    val enabled: StateFlow<Boolean> = settings.boolean(ENABLED, true)

    private data class Snapshot(val server: MusicServer, val songIds: List<String>, val currentId: String, val playing: Boolean)

    init {
        scope.launch {
            combine(enabled, server, player.queue, player.status) { on, server, queue, status ->
                if (!on || server == null || !server.keepsPlayQueue) return@combine null
                val current = (queue.currentItem as? PlayableItem.LocalMedia)?.let { server.songIdOf(it.uri) } ?: return@combine null
                val from = (queue.currentIndex - WINDOW / 2).coerceAtLeast(0)
                val ids = queue.items.drop(from).take(WINDOW).mapNotNull { (it as? PlayableItem.LocalMedia)?.let { item -> server.songIdOf(item.uri) } }
                Snapshot(server, ids, current, status.playWhenReady)
            }.distinctUntilChanged().debounce(SAVE_AFTER_MS).collect { snapshot ->
                if (snapshot != null) save(snapshot)
            }
        }
    }

    suspend fun setEnabled(on: Boolean) {
        settings.putBoolean(ENABLED, on)
    }

    /** The queue saved on the server, by this device or another client. */
    suspend fun saved(): ServerPlayQueue? = server.value?.takeIf { it.keepsPlayQueue }?.playQueue()

    /** Plays the server's saved queue here, from its saved position. Throws when it can't be read. */
    suspend fun resume(): Boolean {
        val server = server.value ?: return false
        val queue = server.playQueue() ?: return false
        val items = server.playable(queue.songs)
        if (items.isEmpty()) return false
        val index = queue.songs.indexOfFirst { it.id == queue.currentId }.coerceAtLeast(0)
        player.setQueue(items, playIndex = index, startPositionMs = queue.positionMs, playWhenReady = true, origin = QueueOrigin.Playlist)
        return true
    }

    private suspend fun save(snapshot: Snapshot) {
        try {
            snapshot.server.savePlayQueue(snapshot.songIds, snapshot.currentId, player.progress.value.positionMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.INFO, "saving the play queue on the server failed; the next change saves it again", e)
        }
    }

    private companion object {
        const val ENABLED = "server.queueSync"
        const val WINDOW = 200
        const val SAVE_AFTER_MS = 4_000L
    }
}
