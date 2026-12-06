package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import io.ymusic.download.DownloadService
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.PlayerError
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Radio from [songId]: the song playing now goes on, the rest of the queue becomes the server's songs like it.
 * False when the server has none.
 */
suspend fun startServerRadio(player: Player, server: MusicServer, songId: String, downloads: DownloadService?): Boolean {
    val songs = server.mixSongs(SmartMix.Radio, songId)
    if (songs.isEmpty()) return false
    val (items, _) = ServerOffline.queue(server, songs, 0, downloads)
    if (items.isEmpty()) return false
    withContext(Dispatchers.Main) {
        val queue = player.queue.value
        if (queue.currentIndex + 1 < queue.items.size) player.remove(queue.currentIndex + 1, queue.items.size)
        player.add(items, null)
    }
    return true
}

/** The server song [item] plays (a stream or a downloaded copy), or null. */
@Composable
internal fun rememberServerSongId(server: MusicServer?, item: PlayableItem?, downloads: DownloadService?): State<String?> =
    produceState<String?>(null, server, item, downloads) {
        val uri = (item as? PlayableItem.LocalMedia)?.uri
        value = if (server == null || uri == null) null else ServerOffline.songIdOf(server, uri, downloads)
    }

/**
 * Keeps a server queue playing past a stream the engine can't read (a format it lacks, or a server answering with
 * an error page instead of audio): the song plays again from where it stopped as the server's MP3 transcode, and
 * when that fails too, or the server can't transcode, the queue moves on to the next song.
 */
class StreamRecovery(
    private val player: Player,
    private val server: StateFlow<MusicServer?>,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    private val transcoded = HashSet<String>()

    init {
        scope.launch {
            player.status.map { (it.state as? PlaybackState.Error)?.error }
                .distinctUntilChanged()
                .collect { error -> if (error != null) recover(error) }
        }
    }

    private suspend fun recover(error: PlayerError) {
        if (!error.canRetry) return
        val server = server.value ?: return
        val queue = player.queue.value
        val item = queue.currentItem as? PlayableItem.LocalMedia ?: return
        val index = queue.currentIndex
        val songId = server.songIdOf(item.uri) ?: return
        val trail = log?.fork("stream-recovery", mapOf("songId" to songId, "code" to error.code))
        if (item.uri !in transcoded) {
            val uri = try {
                server.transcodedStream(songId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                trail?.log(Logger.Level.WARN, "transcoded stream unavailable", e)
                return
            }
            if (uri != null) {
                transcoded += uri
                val resumeMs = player.progress.value.positionMs
                trail?.log(Logger.Level.INFO, "retrying as transcoded stream at $resumeMs ms", error.cause)
                withContext(Dispatchers.Main) {
                    if (player.queue.value.currentItem != item) return@withContext
                    player.add(listOf(item.copy(uri = uri)), index + 1)
                    player.playAt(index + 1)
                    player.removeAt(index)
                    if (resumeMs > 0) player.seekTo(resumeMs)
                }
                return
            }
        }
        if (error.code !in UNREADABLE && item.uri !in transcoded) return
        trail?.log(Logger.Level.WARN, "stream unplayable, skipping", error.cause)
        withContext(Dispatchers.Main) {
            val now = player.queue.value
            if (now.currentItem == item && now.currentIndex + 1 < now.items.size) player.skipNext()
        }
    }

    private companion object {
        /** The engines' parse and decode failures: the file, not the network. */
        val UNREADABLE = setOf("E60011", "E60012")
    }
}
