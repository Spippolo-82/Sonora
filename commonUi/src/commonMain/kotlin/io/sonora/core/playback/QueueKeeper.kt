package io.sonora.core.playback

import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.startRadioQueue
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.ui.toYtMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Keeps a YouTube queue from ending by accident: a queue page that failed to load is asked for again, and with
 * Auto DJ on a queue of videos that would end takes the playing video's radio, [AppSettings.autoDjCount] at a time.
 */
class QueueKeeper(
    private val player: Player,
    private val settings: SettingsStore,
    private val engines: DynamicEngineManager,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    /** Videos already asked for, so a radio that adds nothing new isn't asked for again. */
    private val asked = ArrayDeque<String>()

    private var retriedAt: Pair<Int, Int>? = null
    private var retries = 0

    init {
        scope.launch {
            player.queue
                .map { queue -> if (queue.more?.error != null) queue.currentIndex to queue.items.size else null }
                .distinctUntilChanged()
                .collectLatest { failedAt -> if (failedAt != null) retry(failedAt) }
        }
        scope.launch {
            combine(
                settings.flow(AppSettings.autoDj),
                player.queue,
                settings.flow(AppSettings.autoDjThreshold),
            ) { on, queue, threshold -> if (on) seedOf(queue, threshold) else null }
                .distinctUntilChanged()
                .collectLatest { videoId -> if (videoId != null) refill(videoId) }
        }
    }

    /** A few times for one place in the queue; a song change starts over, so a queue reaching its end asks again. */
    private suspend fun retry(failedAt: Pair<Int, Int>) {
        if (failedAt != retriedAt) {
            retriedAt = failedAt
            retries = 0
        }
        val wait = RETRY_DELAYS_MS.getOrNull(retries) ?: return
        delay(wait)
        retries++
        withContext(Dispatchers.Main) { player.loadMore() }
    }

    private fun seedOf(queue: QueueState, threshold: Int): String? {
        val current = queue.currentItem as? PlayableItem.YtMedia ?: return null
        if (current.live || queue.loopMode == LoopMode.All) return null
        val more = queue.more
        if (more != null && (more.hasMore || more.loading)) return null
        if (queue.items.size - 1 - queue.currentIndex >= threshold.coerceIn(1, 10)) return null
        return current.videoId
    }

    private suspend fun refill(videoId: String) {
        if (videoId in asked) return
        asked.addLast(videoId)
        if (asked.size > ASKED_MAX) asked.removeFirst()
        val count = settings.flow(AppSettings.autoDjCount).value.coerceIn(1, 20)
        val page = try {
            engines.startRadioQueue(videoId, log?.fork("autodj", mapOf("videoId" to videoId)))
        } catch (e: CancellationException) {
            asked.remove(videoId)
            throw e
        } catch (e: Exception) {
            asked.remove(videoId)
            log?.fork("autodj", mapOf("videoId" to videoId))?.log(Logger.Level.WARN, "auto dj radio failed", e)
            return
        }
        withContext(Dispatchers.Main) {
            val queue = player.queue.value
            if ((queue.currentItem as? PlayableItem.YtMedia)?.videoId != videoId) return@withContext
            val queued = queue.items.mapNotNullTo(HashSet()) { (it as? PlayableItem.YtMedia)?.videoId }
            val items = page.sections.flatMap { it.items }
                .filter { it.kind == YtFeedItem.KIND_VIDEO && !it.live && queued.add(it.id) }
                .take(count)
                .map { it.toYtMedia() }
            if (items.isNotEmpty()) player.add(items)
        }
    }

    private companion object {
        const val ASKED_MAX = 32
        val RETRY_DELAYS_MS = longArrayOf(4_000L, 15_000L, 45_000L)
    }
}
