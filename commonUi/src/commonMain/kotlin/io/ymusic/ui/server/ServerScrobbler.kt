package io.ymusic.ui.server

import io.sonora.core.spi.listenedMs
import io.sonora.core.spi.server.MusicServer
import io.ymusic.download.DownloadService
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * Tells the signed-in server what is playing, streamed or from its downloaded copy: "now playing" when a song
 * starts, and a play once it has been listened to for half its length or four minutes, songs over 30 s only.
 */
class ServerScrobbler(
    private val player: Player,
    settings: SettingsStore,
    private val server: StateFlow<MusicServer?>,
    private val downloads: DownloadService?,
    scope: CoroutineScope,
    private val log: Logger?,
) {
    init {
        scope.launch {
            combine(
                settings.flow(AppSettings.serverScrobble),
                server,
                player.queue.map { it.currentItem as? PlayableItem.LocalMedia }.distinctUntilChanged(),
            ) { on, server, item -> if (on && server != null && item != null) server to item else null }
                .collectLatest { playing -> playing?.let { (server, item) -> follow(server, item) } }
        }
    }

    private suspend fun follow(server: MusicServer, item: PlayableItem.LocalMedia) {
        val songId = ServerOffline.songIdOf(server, item.uri, downloads) ?: return
        report(server, songId, submission = false)
        var listened = 0L
        var last = player.progress.value.positionMs
        var lastAt = Clock.System.now().toEpochMilliseconds()
        while (true) {
            delay(SAMPLE_MS)
            val progress = player.progress.value
            val at = Clock.System.now().toEpochMilliseconds()
            listened += listenedMs(progress.positionMs - last, at - lastAt)
            last = progress.positionMs
            lastAt = at
            val duration = progress.durationMs
            if (duration < MIN_DURATION_MS) continue
            if (listened >= minOf(duration / 2, MAX_THRESHOLD_MS)) break
        }
        report(server, songId, submission = true)
    }

    private suspend fun report(server: MusicServer, songId: String, submission: Boolean) {
        try {
            server.scrobble(songId, submission)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.fork("scrobble", mapOf("songId" to songId, "submission" to "$submission"))
                ?.log(Logger.Level.WARN, "server scrobble failed", e)
        }
    }

    private companion object {
        const val SAMPLE_MS = 1_000L
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 240_000L
    }
}
