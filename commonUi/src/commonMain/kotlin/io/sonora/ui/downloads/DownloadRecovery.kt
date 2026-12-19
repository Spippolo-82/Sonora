package io.sonora.ui.downloads

import io.ymusic.download.DownloadChange
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import projectcommon.error.NETWORK_CODE
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Brings downloads back without the user: at start the ones the app's last run left unfinished or the network
 * had failed, and later each one a network failure ends, after a wait that grows with every failure in a row.
 * A download the user paused stays paused; one that fails for another reason stays failed.
 */
class DownloadRecovery(private val service: DownloadService, private val scope: CoroutineScope, logger: Logger?) {
    private val log = logger?.fork("downloads")?.fork("recovery")

    // Touched by the one collector below only.
    private val failures = HashMap<String, Int>()
    private val furthest = HashMap<String, Long>()
    private val waits = HashMap<String, Job>()
    private val planned = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** The downloads waiting for another try, each with when it starts, in epoch milliseconds. */
    val retries: StateFlow<Map<String, Long>> = planned.asStateFlow()

    init {
        scope.launch {
            service.changes.onSubscription { resumeLeftovers() }.collect(::onChange)
        }
    }

    /** Starts every waiting download again without its wait. */
    fun retryNow() = planned.value.keys.forEach(service::resume)

    private suspend fun resumeLeftovers() {
        val interrupted = service.interruptedAtStart().toSet()
        val back = service.snapshot().filter { it.id in interrupted || it.failedOnNetwork() }
        if (back.isEmpty()) return
        log?.log(Logger.Level.INFO, "resuming ${back.size} downloads left from the last run")
        back.forEach { service.resume(it.id) }
    }

    private fun onChange(change: DownloadChange) {
        when (change) {
            is DownloadChange.StateChanged -> {
                unplan(change.id)
                if (change.state == DownloadState.FAILED && change.error?.code == NETWORK_CODE) retryLater(change.id)
            }
            is DownloadChange.ProgressChanged -> if (change.downloaded > (furthest[change.id] ?: 0L)) {
                furthest[change.id] = change.downloaded
                failures.remove(change.id)
            }
            is DownloadChange.Completed -> forget(change.id)
            is DownloadChange.Removed -> forget(change.id)
            else -> Unit
        }
    }

    private fun retryLater(id: String) {
        val failed = (failures[id] ?: 0) + 1
        failures[id] = failed
        val wait = WAITS.getOrNull(failed - 1)
        if (wait == null) {
            log?.log(Logger.Level.WARN, "download $id failed on the network $failed times in a row: left to the user")
            return
        }
        planned.update { it + (id to Clock.System.now().toEpochMilliseconds() + wait.inWholeMilliseconds) }
        waits[id] = scope.launch {
            delay(wait)
            if (service.snapshot().any { it.id == id && it.failedOnNetwork() }) service.resume(id)
        }
    }

    private fun unplan(id: String) {
        waits.remove(id)?.cancel()
        planned.update { it - id }
    }

    private fun forget(id: String) {
        unplan(id)
        failures.remove(id)
        furthest.remove(id)
    }

    private companion object {
        val WAITS: List<Duration> = listOf(15.seconds, 1.minutes, 5.minutes, 15.minutes, 30.minutes, 60.minutes)
    }
}

private fun io.ymusic.download.DownloadTask.failedOnNetwork(): Boolean =
    state == DownloadState.FAILED && errorCode == NETWORK_CODE
