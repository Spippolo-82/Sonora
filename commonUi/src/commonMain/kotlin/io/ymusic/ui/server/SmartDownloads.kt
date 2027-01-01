package io.ymusic.ui.server

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.core.spi.server.SongSort
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.download.DownloadTask
import io.ymusic.download.serverSongId
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import projectcommon.net.NetworkMetering

/**
 * Keeps the active server's songs with a heart, in its own list or only here, and the playlists the user chose downloaded. It queues a batch at a time
 * and the next once that batch is done, so the space limit is checked as the files land; songs whose download failed
 * are not queued again.
 */
class SmartDownloads(
    private val settings: SettingsStore,
    private val servers: MusicServers,
    private val downloads: DownloadService,
    private val hearts: () -> Flow<List<MediaUri>>,
    scope: CoroutineScope,
    log: Logger?,
) {
    private val log = log?.fork("smart-downloads")
    private var server: MusicServer? = null

    init {
        val ticks = flow {
            while (true) {
                emit(Unit)
                delay(RECHECK_MS)
            }
        }
        val config = combine(
            settings.flow(AppSettings.smartDownloads),
            settings.flow(AppSettings.smartDownloadsFavorites),
            settings.flow(AppSettings.smartDownloadsPlaylists),
            settings.flow(AppSettings.smartDownloadsLimitGb),
            settings.flow(AppSettings.smartDownloadsWifiOnly),
        ) { _, _, _, _, _ -> }
        val allDownloads = settings.flow(AppSettings.downloadsWifiOnly).map { }
        val finished = downloads.changes.map { }.onStart { emit(Unit) }
        scope.launch {
            merge(config, allDownloads, ticks, finished, servers.accountFlow().map { }).debounce(DEBOUNCE_MS).collect {
                try {
                    round()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    this@SmartDownloads.log?.log(Logger.Level.WARN, "a smart downloads round failed; the next one retries", e)
                }
            }
        }
    }

    private suspend fun round() {
        if (!settings.flow(AppSettings.smartDownloads).value) return
        val wifiOnly = settings.flow(AppSettings.smartDownloadsWifiOnly).value || settings.flow(AppSettings.downloadsWifiOnly).value
        if (wifiOnly && NetworkMetering.metered()) return
        val account = servers.account() ?: return
        val tasks = downloads.snapshot()
        val limitBytes = (settings.flow(AppSettings.smartDownloadsLimitGb).value.toLongOrNull() ?: 0L) * BYTES_PER_GB
        if (!roomForMore(tasks, account.id, limitBytes)) return
        val music = server?.takeIf { it.account == account } ?: servers.create(account).also { server = it }
        val batch = nextBatch(tasks, account.id, wanted(music, account, tasks))
        if (batch.isNotEmpty()) ServerOffline.download(downloads, music, batch)
    }

    private suspend fun wanted(server: MusicServer, account: ServerAccount, tasks: List<DownloadTask>): List<ServerSong> {
        val songs = mutableListOf<ServerSong>()
        if (settings.flow(AppSettings.smartDownloadsFavorites).value && !server.listsFavoriteSongs) {
            songs += heartsOf(server, account, tasks)
        } else if (settings.flow(AppSettings.smartDownloadsFavorites).value) {
            val sort = server.songSorts.firstOrNull { it == SongSort.Recent } ?: server.songSorts.firstOrNull() ?: SongSort.Title
            var start = 0
            while (start < MAX_FAVORITES) {
                val page = server.songs(sort, LibraryFilter(starred = true), start, PAGE)
                songs += page
                if (page.size < PAGE) break
                start += PAGE
            }
        }
        chosenPlaylists(settings, account).forEach { songs += server.playlistSongs(it) }
        return songs.distinctBy { it.id }
    }

    /** The next songs with a heart kept here, for a server that lists none; only those not queued before are asked for. */
    private suspend fun heartsOf(server: MusicServer, account: ServerAccount, tasks: List<DownloadTask>): List<ServerSong> {
        val tried = tried(tasks, account.id)
        val found = mutableListOf<ServerSong>()
        for (uri in hearts().first()) {
            val own = uri.sourceType == ServerSource.SOURCE_TYPE && uri.instanceId == ServerSource.instanceId(account) && uri.entityType == MediaEntityType.Track
            if (own && uri.entityId !in tried) server.song(uri.entityId)?.let { found += it }
            if (found.size == BATCH) break
        }
        return found
    }

    companion object {
        private const val BATCH = 25
        private const val PAGE = 500
        private const val MAX_FAVORITES = 5_000
        private const val BYTES_PER_GB = 1_000_000_000L
        private const val RECHECK_MS = 30 * 60_000L
        private const val DEBOUNCE_MS = 2_000L

        /** Whether a new batch may start: [accountId]'s downloads are all done and use less than [limitBytes] (0: no limit). */
        internal fun roomForMore(tasks: List<DownloadTask>, accountId: String, limitBytes: Long): Boolean {
            val ofServer = tasks.filter { it.serverSongId?.substringBefore('/') == accountId }
            if (ofServer.any { it.state.isActive }) return false
            val used = ofServer.filter { it.state == DownloadState.COMPLETED }.sumOf { it.totalBytes.coerceAtLeast(0L) }
            return limitBytes <= 0 || used < limitBytes
        }

        /** The next songs of [wanted] to queue: those never queued from [accountId] before, whatever became of them. */
        internal fun nextBatch(tasks: List<DownloadTask>, accountId: String, wanted: List<ServerSong>): List<ServerSong> {
            val tried = tried(tasks, accountId)
            return wanted.filter { it.id !in tried }.take(BATCH)
        }

        private fun tried(tasks: List<DownloadTask>, accountId: String): Set<String> = tasks.mapNotNullTo(HashSet()) { task ->
            task.serverSongId?.takeIf { it.substringBefore('/') == accountId }?.substringAfter('/')
        }

        /** The ids of [account]'s playlists the user chose to keep downloaded. */
        fun chosenPlaylists(settings: SettingsStore, account: ServerAccount): List<String> =
            settings.flow(AppSettings.smartDownloadsPlaylists).value.split(',')
                .filter { it.startsWith(account.id + "/") }
                .map { it.substringAfter('/') }
    }
}
