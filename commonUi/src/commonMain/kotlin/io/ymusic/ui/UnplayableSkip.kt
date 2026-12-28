package io.ymusic.ui

import io.sonora.core.spi.server.MusicServer
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.PlayerError
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The Android engines' decode and parse failures, upstream's then Sonora's: the file, not the network. */
internal val UNREADABLE_CODES = setOf("E60011", "E60012", "E61011", "E61012")

/**
 * With [AppSettings.skipUnplayable], a song that cannot play (its file gone, unreadable, refused for good) gives way
 * to the next one. A server stream is [io.ymusic.ui.server.StreamRecovery]'s to retry first. A run of [MAX_RUN]
 * failures in a row stops skipping, so a lost connection doesn't run through the whole queue.
 */
internal class UnplayableSkip(
    private val player: Player,
    private val settings: SettingsStore,
    private val server: StateFlow<MusicServer?>,
    scope: CoroutineScope,
    log: Logger?,
) {
    private val log = log?.fork("unplayable-skip")
    private var run = 0

    init {
        scope.launch {
            player.status.map { (it.state as? PlaybackState.Prepared)?.let { s -> s.playWhenReady && !s.buffering } == true }
                .distinctUntilChanged()
                .collect { playing -> if (playing) run = 0 }
        }
        scope.launch {
            player.status.map { (it.state as? PlaybackState.Error)?.error }
                .distinctUntilChanged()
                .collect { error -> if (error != null) skip(error) }
        }
    }

    private suspend fun skip(error: PlayerError) {
        if (!settings.flow(AppSettings.skipUnplayable).value) return
        if (error.canRetry && error.code !in UNPLAYABLE) return
        val item = player.queue.value.currentItem ?: return
        val uri = (item as? PlayableItem.LocalMedia)?.uri
        if (error.canRetry && uri != null && server.value?.songIdOf(uri) != null) return
        if (++run > MAX_RUN) return
        delay(SKIP_DELAY_MS)
        withContext(Dispatchers.Main) {
            val queue = player.queue.value
            if (queue.currentItem != item || player.status.value.state !is PlaybackState.Error) return@withContext
            if (queue.currentIndex + 1 >= queue.items.size) return@withContext
            log?.log(Logger.Level.INFO, "skipping an unplayable song (${error.code})", error.cause)
            player.skipNext()
        }
    }

    private companion object {
        val UNPLAYABLE = setOf(PlayerError.FILE_MISSING, PlayerError.FOLDER_ACCESS_LOST) + UNREADABLE_CODES
        const val MAX_RUN = 5
        const val SKIP_DELAY_MS = 1_500L
    }
}
