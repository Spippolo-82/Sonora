package io.ymusic.ui.files

import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerKind
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.playhistory.PlayHistoryStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import projectcommon.error.runSuspendCatching
import projectcommon.net.HostCredentials
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A network folder's scan as the source page shows it; [failed] is the error code of a scan that stopped. */
data class FolderScanState(
    val running: Boolean = false,
    val found: Int = 0,
    val read: Int = 0,
    val tracks: Int? = null,
    val unlisted: Int = 0,
    val unread: Int = 0,
    val failed: Throwable? = null,
)

/**
 * The indexes of the user's network folders, for the whole process: the songs of each account held in memory
 * once read, and at most one scan per account at a time.
 */
@OptIn(ExperimentalTime::class)
object FolderLibraries {
    @Volatile
    private var index: FolderIndex? = null
    private var settings: SettingsStore? = null
    private var scope: CoroutineScope? = null
    private var logger: Logger? = null
    private var similarArtists: (suspend (String?) -> List<String>)? = null

    private val loaded = HashMap<String, List<IndexedTrack>>()
    private val loading = Mutex()
    private val running = HashMap<String, Job>()

    private val _states = MutableStateFlow<Map<String, FolderScanState>>(emptyMap())
    val states: StateFlow<Map<String, FolderScanState>> = _states.asStateFlow()

    private val _changes = MutableStateFlow(0)

    /** Bumps whenever an account's songs change; screens reload on it. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun start(
        history: PlayHistoryStore?,
        settings: SettingsStore,
        servers: MusicServers,
        scope: CoroutineScope,
        logger: Logger?,
        similarArtists: (suspend (String?) -> List<String>)? = null,
    ) {
        this.index = history?.folderIndex
        this.similarArtists = similarArtists
        this.settings = settings
        this.scope = scope
        this.logger = logger?.fork("folder-library")
        scope.launch { followAccounts(servers) }
    }

    /** Keeps every folder account's credentials registered, and forgets the index of an account the user removed. */
    private suspend fun followAccounts(servers: MusicServers) {
        var registered = emptySet<String>()
        var known = emptySet<String>()
        servers.storedAccountsFlow().collect { accounts ->
            val folders = accounts.filter { it.kind == ServerKind.WebDav }
            val now = HashSet<String>()
            for (account in folders) {
                for (address in account.addresses) {
                    if (account.username.isNotEmpty()) HostCredentials.putBasic(address, account.username, account.password)
                    now += address
                }
            }
            (registered - now).forEach(HostCredentials::remove)
            registered = now
            val ids = folders.map { it.id }.toSet()
            (known - ids).forEach { remove(it) }
            known = ids
        }
    }

    /** Artists like [artist] from Last.fm or ListenBrainz when connected; empty otherwise. */
    suspend fun similarArtistsOf(artist: String?): List<String> = similarArtists?.invoke(artist).orEmpty()

    fun requireIndex(): FolderIndex = index ?: error("folder library: no index on this shell")

    suspend fun tracks(accountId: String): List<IndexedTrack> = loading.withLock {
        loaded[accountId] ?: requireIndex().tracks(accountId).also { loaded[accountId] = it }
    }

    suspend fun updateTrack(accountId: String, path: String, change: (IndexedTrack) -> IndexedTrack) {
        val track = tracks(accountId).firstOrNull { it.path == path } ?: return
        val next = change(track)
        requireIndex().setMark(accountId, path, next.starred, next.rating)
        loading.withLock { loaded[accountId]?.let { all -> loaded[accountId] = all.map { if (it.path == path) next else it } } }
        _changes.update { it + 1 }
    }

    /** Writes a file's new version, read after Sonora rewrote it, to the index; its hearts and stars stay. */
    suspend fun replaceTrack(accountId: String, path: String, change: (IndexedTrack) -> IndexedTrack) {
        val track = tracks(accountId).firstOrNull { it.path == path } ?: return
        val next = change(track)
        requireIndex().update(accountId, listOf(next), emptyList())
        loading.withLock { loaded[accountId]?.let { all -> loaded[accountId] = all.map { if (it.path == path) next else it } } }
        _changes.update { it + 1 }
    }

    /** Scans [folder] unless a scan runs already, or one finished within [SCAN_EVERY_MS] and [force] is false. */
    fun scan(accountId: String, folder: RemoteFolder, force: Boolean = false) {
        val scope = scope ?: return
        val index = index ?: return
        synchronizedJobs {
            if (running[accountId]?.isActive == true) return
            running[accountId] = scope.launch(scanDispatcher) {
                val settings = settings
                val last = settings?.string(lastScanKey(accountId), "")?.value?.toLongOrNull() ?: 0L
                val now = Clock.System.now().toEpochMilliseconds()
                if (!force && now - last < SCAN_EVERY_MS && tracks(accountId).isNotEmpty()) return@launch
                setState(accountId) { FolderScanState(running = true) }
                val log = logger?.fork("scan", mapOf("account" to accountId))
                runSuspendCatching {
                    FolderScanner(folder, index, accountId) { Clock.System.now().toEpochMilliseconds() }.scan { found, read ->
                        setState(accountId) { it.copy(found = found, read = read) }
                    }
                }.onSuccess { result ->
                    result.unlisted.forEach { log?.log(Logger.Level.WARN, "folder not listed: ${it.path}", it.cause) }
                    result.unread.take(LOGGED_PROBLEMS).forEach { log?.log(Logger.Level.WARN, "tags not read: ${it.path}", it.cause) }
                    loading.withLock { loaded.remove(accountId) }
                    settings?.putString(lastScanKey(accountId), now.toString())
                    setState(accountId) {
                        FolderScanState(tracks = result.tracks, unlisted = result.unlisted.size, unread = result.unread.size)
                    }
                    _changes.update { it + 1 }
                }.onFailure { e ->
                    log?.log(Logger.Level.WARN, "scan failed", e)
                    setState(accountId) { it.copy(running = false, failed = e) }
                }
            }
        }
    }

    /** Forgets the account: stops its scan, drops its songs, playlists and credentials. */
    suspend fun remove(accountId: String) {
        synchronizedJobs { running.remove(accountId)?.cancel() }
        loading.withLock { loaded.remove(accountId) }
        index?.removeAccount(accountId)
        settings?.remove(lastScanKey(accountId))
        _states.update { it - accountId }
        _changes.update { it + 1 }
    }

    private fun setState(accountId: String, change: (FolderScanState) -> FolderScanState) =
        _states.update { it + (accountId to change(it[accountId] ?: FolderScanState())) }

    private val jobsLock = kotlinx.atomicfu.locks.SynchronizedObject()

    private inline fun <T> synchronizedJobs(block: () -> T): T = kotlinx.atomicfu.locks.synchronized(jobsLock, block)

    private fun lastScanKey(accountId: String) = "folders.scanned.$accountId"

    // One thread: a scan's tag reads interleave at suspension points only, so its counters need no lock.
    private val scanDispatcher = Dispatchers.Default.limitedParallelism(1)

    private const val SCAN_EVERY_MS = 6 * 60 * 60 * 1000L
    private const val LOGGED_PROBLEMS = 20
}
