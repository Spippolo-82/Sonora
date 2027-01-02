package io.ymusic.ui.playhistory

import io.sonora.core.model.TrackTitles
import io.sonora.core.spi.listenedMs
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Logs every listen into [log]: an item counts once heard for half its length or four minutes (as a scrobble does),
 * and its row then keeps the time heard until the next item starts.
 */
internal class ListenRecorder(
    private val player: Player,
    private val log: ListenLog,
    scope: CoroutineScope,
    private val guest: Boolean,
    logger: Logger?,
    private val isEpisode: (PlayableItem) -> Boolean,
) {
    private val logger = logger?.fork("listen-log")

    init {
        scope.launch {
            player.queue.map { it.currentItem }.distinctUntilChanged().collectLatest { item -> item?.let { follow(it) } }
        }
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun follow(item: PlayableItem) {
        if (item is PlayableItem.YtMedia && (guest || item.live)) return
        val startedAt = Clock.System.now().toEpochMilliseconds()
        var listened = 0L
        var last = player.progress.value.positionMs
        var lastAt = Clock.System.now().toEpochMilliseconds()
        var row: Long? = null
        var saved = 0L
        try {
            while (true) {
                delay(SAMPLE_MS)
                val progress = player.progress.value
                val at = Clock.System.now().toEpochMilliseconds()
                listened += listenedMs(progress.positionMs - last, at - lastAt)
                last = progress.positionMs
                lastAt = at
                val id = row
                if (id == null) {
                    val duration = progress.durationMs
                    if (duration < MIN_DURATION_MS || listened < minOf(duration / 2, MAX_THRESHOLD_MS)) continue
                    row = log.add(listen(item, kindOf(item), startedAt, listened))
                    saved = listened
                } else if (listened - saved >= SAVE_EVERY_MS) {
                    log.updateListened(id, listened)
                    saved = listened
                }
            }
        } catch (e: CancellationException) {
            val id = row
            if (id != null && listened > saved) withContext(NonCancellable) { save(id, listened) }
            throw e
        } catch (e: Exception) {
            logger?.log(Logger.Level.WARN, "a listen could not be logged", e)
        }
    }

    private fun kindOf(item: PlayableItem): ListenKind = when {
        item is PlayableItem.YtMedia -> ListenKind.YouTube
        isEpisode(item) -> ListenKind.Podcast
        (item as? PlayableItem.LocalMedia)?.mediaId != null -> ListenKind.Local
        else -> ListenKind.Server
    }

    private suspend fun save(id: Long, listened: Long) {
        try {
            log.updateListened(id, listened)
        } catch (e: Exception) {
            logger?.log(Logger.Level.WARN, "a listen's time could not be saved", e)
        }
    }

    private fun listen(item: PlayableItem, kind: ListenKind, at: Long, listened: Long): Listen {
        val (artist, title) = when (item) {
            is PlayableItem.YtMedia -> scrobbleMetadata(item) ?: (item.artist to item.displayTitle)
            is PlayableItem.LocalMedia -> item.artist to item.displayTitle
        }
        return Listen(
            at = at,
            listenedMs = listened,
            kind = kind,
            title = title,
            artist = artist?.takeIf { it.isNotBlank() },
            album = (item as? PlayableItem.LocalMedia)?.album?.takeIf { it.isNotBlank() },
            art = item.displayThumbnailUrl,
            item = item,
        )
    }

    private companion object {
        const val SAMPLE_MS = 1_000L
        const val MIN_DURATION_MS = 30_000L
        const val MAX_THRESHOLD_MS = 240_000L
        const val SAVE_EVERY_MS = 30_000L
    }
}

/** A video's artist and title from its name and channel ([TrackTitles.ofVideo]); null for a live stream. */
private fun scrobbleMetadata(item: PlayableItem.YtMedia): Pair<String, String>? =
    if (item.live) null else TrackTitles.ofVideo(item.title.orEmpty(), item.artist.orEmpty())
