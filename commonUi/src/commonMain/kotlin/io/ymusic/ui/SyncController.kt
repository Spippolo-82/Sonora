package io.ymusic.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.podcast.PodcastDirectory
import io.ymusic.ui.podcast.PodcastStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Clock

/**
 * When pages fetch fresh content, as [AppSettings.syncMode] stores it: each time one opens, or only after a sync,
 * automatic at an [SyncInterval] or by hand.
 */
internal enum class SyncMode(val key: String) {
    OnOpen("open"),
    Interval("interval"),
    Manual("manual"),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: OnOpen
    }
}

/**
 * What a page with saved content does under the [mode]: refetch on every open, or keep what was saved since the
 * last sync ([lastSyncMs]).
 */
internal class SyncPolicy(val mode: SyncMode, val lastSyncMs: Long?) {
    fun keepsSaved(savedAtMs: Long?): Boolean = mode != SyncMode.OnOpen && savedAtMs != null && savedAtMs >= (lastSyncMs ?: 0L)
}

internal val LocalSyncPolicy = staticCompositionLocalOf<SyncPolicy?> { null }

/** How often the sources sync on their own in [SyncMode.Interval], as [AppSettings.syncInterval] stores it. */
internal enum class SyncInterval(val key: String, val ms: Long) {
    SixHours("6h", 6 * HOUR_MS),
    TwelveHours("12h", 12 * HOUR_MS),
    Daily("24h", 24 * HOUR_MS),
    Weekly("7d", 7 * 24 * HOUR_MS),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Daily
    }
}

private const val HOUR_MS = 60L * 60 * 1000

/** The least time between two automatic syncs, so one that could not record itself does not loop. */
private const val MIN_GAP_MS = 60L * 1000

/**
 * Brings every source up to date at once: rescans the device's music folders, rereads the subscribed podcast feeds
 * and reloads the server and YouTube screens on show. [syncNow] does it on request; in [SyncMode.Interval] it repeats
 * on its own while the app runs, catching up at start when one is overdue.
 */
internal class SyncController(private val graph: AppGraph, private val scope: CoroutineScope) {
    private val log = graph.logger?.fork("sync")
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()
    private var job: Job? = null

    fun start() {
        scope.launch {
            combine(graph.settings.flow(AppSettings.syncMode), graph.settings.flow(AppSettings.syncInterval)) { mode, interval ->
                SyncInterval.of(interval).ms.takeIf { SyncMode.of(mode) == SyncMode.Interval }
            }.collectLatest { everyOrNull ->
                val every = everyOrNull ?: awaitCancellation()
                while (true) {
                    val last = graph.settings.flow(AppSettings.syncLast).value.toLongOrNull() ?: 0L
                    val wait = last + every - now()
                    if (wait > 0) {
                        delay(wait)
                    } else {
                        try {
                            run(quiet = true)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            log?.log(Logger.Level.WARN, "an automatic sync failed", e)
                        }
                        delay(MIN_GAP_MS)
                    }
                }
            }
        }
    }

    fun syncNow() {
        if (job?.isActive == true) return
        job = scope.launch { run(quiet = false) }
    }

    private suspend fun run(quiet: Boolean) {
        if (_running.value) return
        _running.value = true
        try {
            val startedAt = now()
            graph.requestRefresh()
            rescanFolders(quiet)
            refreshPodcasts()
            graph.settings.put(AppSettings.syncLast, startedAt.toString())
        } finally {
            _running.value = false
        }
    }

    private suspend fun rescanFolders(quiet: Boolean) {
        val store = graph.mediaStore ?: return
        val rescan = graph.rescanLibrary ?: return
        val hasFolders = try {
            store.childBuckets(null).isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the music folders could not be listed for a sync", e)
            false
        }
        if (!hasFolders) return
        val action: ScanAction = { onProgress -> rescan(null, onProgress) }
        if (quiet) graph.scans.startQuietly(action) else graph.scans.start(action)
    }

    private suspend fun refreshPodcasts() {
        val store = PodcastStore(graph.settings)
        val gate = Semaphore(4)
        coroutineScope {
            store.subscriptionsNow().forEach { podcast ->
                launch {
                    gate.withPermit {
                        try {
                            store.refresh(PodcastDirectory.fetch(podcast.feedUrl).podcast)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            log?.fork("podcast")?.log(Logger.Level.INFO, "a podcast feed could not be reread", e)
                        }
                    }
                }
            }
        }
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()
}
