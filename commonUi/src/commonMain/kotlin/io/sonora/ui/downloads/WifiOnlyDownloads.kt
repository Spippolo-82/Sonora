package io.sonora.ui.downloads

import io.ymusic.download.DownloadChange
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import projectcommon.net.NetworkMetering
import kotlin.concurrent.Volatile

/**
 * With [AppSettings.downloadsWifiOnly], keeps queued downloads from starting on a metered network: they start
 * by themselves once the network is not metered, or when the user says [downloadNow], which lasts until the
 * queue is empty. A download already running when the network changes goes on.
 */
class WifiOnlyDownloads(
    private val settings: SettingsStore,
    private val service: DownloadService,
    scope: CoroutineScope,
    logger: Logger?,
) {
    private val log = logger?.fork("downloads")?.fork("wifi-only")
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val held = MutableStateFlow(0)

    @Volatile
    private var allowedOnce = false

    /** How many queued downloads wait for an unmetered network. */
    val waiting: StateFlow<Int> = held.asStateFlow()

    /** A download was added and waits: once per burst of additions. */
    @OptIn(FlowPreview::class)
    val heldBack: Flow<Unit> = service.changes.filterIsInstance<DownloadChange.Added>().debounce(ADDED_PAUSE_MS).filter { holds() }.map { }

    init {
        service.held = ::holds
        scope.launch {
            merge(
                service.changes.filter { it !is DownloadChange.ProgressChanged }.map { },
                settings.flow(AppSettings.downloadsWifiOnly).map { },
            ).collect { wake.trySend(Unit) }
        }
        scope.launch {
            while (true) {
                val queued = try {
                    check()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.log(Logger.Level.WARN, "the download queue could not be read; the next change retries", e)
                    0
                }
                if (queued > 0 && holds()) withTimeoutOrNull(POLL_MS) { wake.receive() } else wake.receive()
            }
        }
    }

    fun downloadNow() {
        allowedOnce = true
        wake.trySend(Unit)
    }

    private fun holds(): Boolean = !allowedOnce && settings.flow(AppSettings.downloadsWifiOnly).value && NetworkMetering.metered()

    /** Brings [waiting] up to date and starts what is no longer held; the count of queued downloads. */
    private suspend fun check(): Int {
        val tasks = service.snapshot()
        val queued = tasks.count { it.state == DownloadState.QUEUED }
        if (queued == 0 && tasks.none { it.state.isActive }) allowedOnce = false
        val holding = holds()
        held.value = if (holding) queued else 0
        if (!holding && queued > 0) service.refill()
        return queued
    }

    private companion object {
        const val POLL_MS = 15_000L
        const val ADDED_PAUSE_MS = 600L
    }
}
