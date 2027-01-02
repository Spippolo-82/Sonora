package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import io.sonora.core.installPlatformFeatures
import io.sonora.core.playback.bindEnergySaver
import io.sonora.core.playback.bindSmartFades
import io.sonora.core.playback.bindSongGains
import io.sonora.core.playback.bindStreamCache
import io.sonora.core.spi.FileDeletionCapability
import io.sonora.core.spi.LibraryScanCapability
import io.sonora.core.spi.LibraryScanResult
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.SourceCapability
import io.sonora.core.spi.backingStore
import io.sonora.core.spi.capability
import io.sonora.core.spi.playlists.PlaylistsFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.server.MusicServers
import io.sonora.core.spi.server.ServerKind
import io.sonora.ui.eq.bindParametricEq
import io.sonora.ui.log.bindLogLevel
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.yt.handleWebViewPlayNext
import io.ymusic.imageloader.ImageLoader
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.player.LoopMode
import io.ymusic.player.Normalization
import io.ymusic.player.NormalizationMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.player.VideoQualityState
import io.ymusic.remoteconfig.ApiService
import io.ymusic.remoteconfig.RemoteConfigData
import io.ymusic.remoteconfig.StatUsage
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.mapState
import io.ymusic.settings.put
import io.ymusic.ui.files.FolderLibraryServer
import io.ymusic.ui.files.WebDavFolder
import io.ymusic.ui.playhistory.MixedSongPlaylists
import io.ymusic.ui.playhistory.PlayAgainRecorder
import io.ymusic.ui.playhistory.PlayHistoryStore
import io.ymusic.ui.server.NoMusicServers
import kmpcommon.WorkerThread
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import projectcommon.error.DISK_FULL_CODE
import projectcommon.error.errorCode
import projectcommon.error.runSuspendCatching

/** The player-quality settings key — public because shell settings stores (iOS NSUserDefaults
 *  seeding) enumerate the keys they persist. */
const val PlaybackQualitySettingKey = "player.preferVideoQuality"
const val PlaybackAudioOnlyKey = "player.audioOnly"
const val PlaybackVolumeKey = "player.volume"
const val PlaybackSpeedKey = "player.speed"
const val PlaybackPitchKey = "player.pitch"
const val PlaybackEqKey = "player.eq"
const val PlaybackShuffleKey = "player.shuffle"
const val PlaybackLoopModeKey = "player.loopMode"

/** How a shell scan ended; the shared UI renders it as the user-facing summary. */
sealed interface ScanResult {
    data class Done(val scanned: Int, val added: Int, val updated: Int, val removed: Int, val failed: Int) : ScanResult

    /** A rescan of every library root found none to rescan. */
    data object NoFolders : ScanResult

    /** The metadata extractor (ffmpeg) is missing from this install. */
    data object ExtractorMissing : ScanResult
}

fun LibraryScanResult.toScanResult(): ScanResult = when (this) {
    is LibraryScanResult.Done -> ScanResult.Done(scanned, added, updated, removed, failed)
    LibraryScanResult.NoFolders -> ScanResult.NoFolders
    LibraryScanResult.ExtractorMissing -> ScanResult.ExtractorMissing
}

/**
 * A shell scan/rescan action: reports the running scanned-file count through [onProgress] while it
 * works, and returns how it ended (or null when a folder pick was canceled).
 */
typealias ScanAction = suspend (onProgress: (scanned: Int) -> Unit) -> ScanResult?

/**
 * Re-scan already-indexed folders. [folderUri] null means every library root; otherwise only that
 * folder and its children. Reports the running scanned-file count through [onProgress] and returns
 * how it ended.
 */
typealias RescanAction = suspend (folderUri: String?, onProgress: (scanned: Int) -> Unit) -> ScanResult?

/**
 * Everything the shared UI needs, built once by the platform shell (the composition root): the
 * running engine manager, the player facade, and the platform video surface. [playerSurface] hosts
 * the **one** shared video container the shell handed to the engines (a Swing panel on desktop, a
 * `FrameLayout` on Android) — each engine attaches its own surface (MSE / SurfaceView / ffmpeg)
 * into it and owns that surface's visibility, so the UI never needs to know which engine is active.
 *
 * [playHistory] is watch-time ranking (Library Recent play / Top tracks, Discover Top tracks) and the
 * "Play again" saved queues; null skips recording both.
 * [scanLibraryFolder] is the shell's directory-pick + scan action (desktop's FileDialog + media
 * scanner): it returns a user-facing summary line, or null when the pick was canceled.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppGraph(
    val engines: DynamicEngineManager,
    val player: Player,
    val playHistory: PlayHistoryStore? = null,
    /**
     * A throwaway guest launch: no sign-in, no account, no YouTube play history (Top tracks, Play
     * again) — nothing of it outlives the process. The local Library works as for anyone.
     */
    val guest: Boolean = false,
    val scanLibraryFolder: ScanAction? = null,
    /**
     * Opens the OS folder picker and registers the chosen folder as a Library bucket (a lightweight
     * `upsertBucket`, so it works even for an empty folder — no media scan), returning its bucket uri,
     * or null if the user canceled. Unlike [scanLibraryFolder] (which scans + reports a summary for the
     * Library pill), the caller needs the picked folder's identity — used to set a download location.
     * Null on shells without a folder picker.
     */
    val libraryFolderPicker: (suspend () -> String?)? = null,
    /** Whether the app can write into a folder [libraryFolderPicker] returned; Android checks the SAF grant,
     *  which some providers refuse (read-only). */
    val canWriteFolder: (String) -> Boolean = { true },
    /** Test-writes (creates, writes, deletes) a file in a would-be download folder; null when that works. */
    val probeDownloadFolder: suspend (String) -> FolderWriteProblem? = { null },
    /**
     * Soft-deletes every Library folder whose storage grant the app no longer holds (Android SAF), so
     * its items stop showing as playable; re-adding the folder revives them. Null where grants can't be lost.
     */
    val pruneUngrantedFolders: (suspend () -> Unit)? = null,
    /** Reveal a file or folder (by its uri) in the OS file manager — desktop only; null on mobile,
     *  which hides every "Reveal in …" action. */
    val revealInFolder: (suspend (uri: String) -> Unit)? = null,
    /** That action's label in the host OS's own words ("Reveal in Finder" / "… in File Explorer"). */
    val revealInFolderLabel: org.jetbrains.compose.resources.StringResource? = null,
    /** Opens the system share sheet with a text (a link). Null = the UI copies it to the clipboard instead. */
    val shareText: ((text: String) -> Unit)? = null,
    /** Opens the system share sheet with a picture (the listening overview). Null hides the action. */
    val shareImage: (suspend (image: androidx.compose.ui.graphics.ImageBitmap) -> Unit)? = null,
    /** Writes the app log to a file and opens the system share sheet with it, for a problem report. Null hides it. */
    val shareLog: (suspend () -> Unit)? = null,
    /** Writes the app log to a file the user picks, where there is no share sheet; false when the pick was canceled. */
    val saveLog: (suspend () -> Boolean)? = null,
    /** The app log, for the page that reads it; null hides the page. */
    val logStore: io.ymusic.logstore.LogStore? = null,
    /** Renames downloaded files in place (Downloads' "Rename"); null hides the action. */
    val fileRenaming: FileRenaming? = null,
    val castPlatform: io.ymusic.ui.cast.CastPlatform? = null,
    /** Display version for the drawer header (e.g. "4.0.1 · arm64"); null hides the line. */
    val appVersion: String? = null,
    /** Settings › Versions: the build's versionName and versionCode; null hides the app line. */
    val appVersionName: String? = null,
    val appVersionCode: Int? = null,
    /** Settings › Versions: the engine.js / player.js revisions actually running. */
    val runningBundles: io.ymusic.remoteconfig.RunningBundles? = null,
    /** Thumbnail loading; null keeps the placeholder boxes (e.g. a shell without a cache dir yet). */
    val imageLoader: ImageLoader? = null,
    /** The app's root logger (Sentry-backed in the shells); screens fork their own scope off it. */
    val logger: kmpcommon.log.Logger? = null,
    /** The process's one settings store. */
    val settings: SettingsStore,
    /**
     * True when [playerSurface] may be shown at any size (MSE blit / ffmpeg frames scale) —
     * the mini player then hosts it as its 36dp art tile. False keeps a real-size docked preview
     * instead of shrinking the surface into the mini-player art.
     */
    val surfaceScalesDown: Boolean = false,
    /**
     * The platform browser WebView for the YouTube sign-in flow, provided by the shell (like
     * [playerSurface]) so the shared UI carries no WebView dependency. Null hosts fall through to
     * [cookieSignIn] (desktop QR / paste) or a "sign-in unavailable" note. It MUST use the
     * platform's default cookie store — the same jar the engine reads — so sign-in cookies reach the
     * login gate.
     */
    val loginBrowser: LoginBrowser? = null,
    /**
     * Desktop YouTube sign-in (QR / DevTools paste), provided by the shell like [loginBrowser].
     * Null on mobile.
     */
    val cookieSignIn: CookieSignIn? = null,
    /** Signs in with YouTube cookies a linked phone sends; null where this shell can't keep them. */
    val importSessionCookies: (suspend (List<SessionCookie>) -> Unit)? = null,
    /**
     * Reads the current YouTube/Google cookies from the shell's store. Null hides Settings →
     * Link devices together with [scanQrCode].
     */
    val exportSessionCookies: (suspend () -> List<SessionCookie>)? = null,
    /**
     * Opens the camera, scans one QR, and returns its raw payload (null if the user canceled).
     * Null hides Settings → Link devices together with [exportSessionCookies].
     */
    val scanQrCode: (suspend () -> String?)? = null,
    /** What the app's own files take, by category; null hides Settings › Storage. */
    val measureStorage: (suspend () -> List<StorageUsage>)? = null,
    /** Empties the cover and image caches on disk; null leaves them out of Settings › Storage's clearing. */
    val clearImageCaches: (suspend () -> Unit)? = null,
    /** Listens for one spoken query (see [SpeechEvent]); canceling the collection stops listening.
     *  Null hides the search field's mic. */
    val speechToText: (() -> kotlinx.coroutines.flow.Flow<SpeechEvent>)? = null,
    /**
     * OS PIN / biometric / passcode prompt. True if the user unlocked, false if they canceled.
     * Throws with message `no-lock` when the phone has no screen lock. Null hides Settings →
     * Link devices together with [exportSessionCookies] and [scanQrCode].
     */
    val confirmDeviceOwner: (suspend (title: String, subtitle: String) -> Boolean)? = null,
    /**
     * The offline-download queue service; null on a shell that can't download (headless test
     * graph) — the Downloads screen then shows an unavailable note. Built once per shell,
     * like [mediaStore].
     */
    val downloads: io.ymusic.download.DownloadService? = null,
    /** The OS and CPU for the report-a-problem issue (e.g. "Android 16 · arm64-v8a"); null omits them. */
    val platformInfo: String? = null,
    /** The OS "save as" picker: a sink into the chosen file (the caller closes it), null when canceled.
     *  Null hides playlist backup. */
    val createDocument: (suspend (suggestedName: String, mimeType: String) -> okio.Sink?)? = null,
    /** The OS file picker: a source over the chosen file (the caller closes it), null when canceled.
     *  Null hides playlist restore. */
    val openDocument: (suspend (mimeTypes: List<String>) -> okio.Source?)? = null,
    /** Playlists other apps registered with the OS; null hides "Import from device". */
    val devicePlaylists: DevicePlaylistSource? = null,
    /**
     * The shell's self-updater; null where the platform store owns updates (iOS) or the shell
     * has none — the update prompt and its setting then never appear.
     */
    val updates: AppUpdates? = null,
    /** The YMusic service's latest config (flags, links); null without a service client. */
    val remoteConfig: SharedFlow<RemoteConfigData>? = null,
    /** The legacy Premium its buyers keep: on Android, the "Support Development" app is installed. */
    legacyPremium: StateFlow<Boolean> = MutableStateFlow(false),
    /** The system's Material You accent (Android 12+: from the wallpaper or the chosen palette); null where there is none. */
    val systemAccent: (() -> androidx.compose.ui.graphics.Color)? = null,
    /**
     * Anonymous usage stats — `stats?.record("play")` from any screen. The consent gate and the
     * no-service case are its own business ([StatUsage.record] returns before doing any work);
     * null only in shells and tests that wire no recorder at all.
     */
    val stats: StatUsage? = null,
    /** The YMusic service (the QR sign-in relay rides it); null when this build has no service url. */
    val api: ApiService? = null,
    /**
     * Desktop: true while the top-level window is being resized. The shell sets this from
     * `componentResized` and clears it after 300ms without another event. Unused on mobile.
     */
    val windowResizing: MutableStateFlow<Boolean> = MutableStateFlow(false),
    /** The shell honors [io.ymusic.settings.AppSettings.systemAudioEffects] (Android); false hides the setting. */
    val systemAudioEffects: Boolean = false,
    /** The shell honors [io.ymusic.settings.AppSettings.audioFocus] (Android); false hides the setting. */
    val audioFocusSetting: Boolean = false,
    /** The shell draws its own window frame and honors the window button side and rounded corners settings (desktop). */
    val windowStyleSettings: Boolean = false,
    /** The shell opens the quick tour on the first launch of a new install (rigs and tests leave it off). */
    val firstRunIntro: Boolean = false,
    /** The shell serves Android Auto's browser, laid out by [io.ymusic.ui.auto.AutoConfig]; false hides its settings. */
    val carBrowser: Boolean = false,
    /** The player cache, for its size limit and Settings' usage line; null hides the setting. */
    val playerCache: io.ymusic.ytmedia.cache.MediaCache? = null,
    /** The v3 registries; shells build it to register their sources and features before the UI starts. */
    val core: io.sonora.core.SonoraCoreContainer = io.sonora.core.SonoraCoreContainer(),
    // Kept last so shells pass it as the trailing lambda.
    val playerSurface: @Composable (modifier: Modifier) -> Unit,
) {
    /** The device library's store, from the local source the shell registered in [core] before building the graph. */
    val mediaStore: BetterMediaStore? = core.sources.backingStore(BetterMediaStore::class)

    /** The music servers, from the server sources the shell installed in [core] before building the graph. */
    val servers: MusicServers = core.features.get<MusicServers>() ?: NoMusicServers

    /** Mixed and smart playlists, from the playlists feature the shell installed in [core] before building the graph. */
    val playlists: PlaylistsFeature = core.features.get<PlaylistsFeature>() ?: NoPlaylists

    /** The mixed playlists as queue items; null without a play-history database. */
    val mixedPlaylists: MixedSongPlaylists? = playlists.mixed?.let(::MixedSongPlaylists)

    val smartPlaylists: SmartPlaylists get() = playlists.smart

    /**
     * Re-scans already-added folders in place (no folder pick). [folderUri] null means every library
     * root; otherwise only that folder and its children. Null when the local source can't scan.
     */
    val rescanLibrary: RescanAction?
        get() {
            val scans = localCapability<LibraryScanCapability>() ?: return null
            return { folderUri, onProgress -> scans.rescan(folderUri, onProgress)?.toScanResult() }
        }

    /**
     * Permanently deletes a library item's FILE from storage, the destructive half of the Library's
     * "Remove from disk"; the UI removes the media-store row only after this returns. Throws on failure
     * (surfaced in the confirm dialog). Null hides the menu action entirely.
     */
    val deleteFromDisk: (suspend (io.ymusic.mediastore.model.MediaStoreItem) -> Unit)?
        get() {
            val deletion = localCapability<FileDeletionCapability>() ?: return null
            return { item -> deletion.deleteFromDisk(LocalSource.trackUri(item.id)) }
        }

    private inline fun <reified T : SourceCapability> localCapability(): T? =
        core.sources[LocalSource.SOURCE_TYPE, LocalSource.INSTANCE_ID]?.capability<T>()

    init {
        core.features.installPlatformFeatures(this)
        io.ymusic.ui.files.TagReader.use(core.features)
        servers.provide(ServerKind.WebDav) { FolderLibraryServer(it, WebDavFolder(it, mediaHttp)) }
        core.uiExtensions.registerConnectSections(this)
    }

    /** The Quick download preset, [QuickDownloadPreset.default] until one is saved. Change it with [saveQuickDownload]. */
    val quickDownload: StateFlow<QuickDownloadPreset> =
        settings.flow(AppSettings.quickDownloadPreset).mapState { QuickDownloadPreset.decode(it, downloads?.ffmpegAvailable == true) }

    suspend fun saveQuickDownload(preset: QuickDownloadPreset) = settings.put(AppSettings.quickDownloadPreset, preset.encode())
    /**
     * Bumped after a locale pick landed in the engine (SettingsScreen). The content locale itself
     * LIVES in the engine — the app only hears "it changed" and throws locale-shaped caches away.
     */
    val pip = PipCoordinator(player, settings)

    /** Uris readable only through a temporary grant ("Open with" a file), kept out of Play again, which outlives the grant. */
    val temporaryUris = MutableStateFlow<Set<String>>(emptySet())

    /** Per process, so the notice outlives an activity recreation. */
    internal val upgradeNotice by lazy { UpgradeNotice(settings, appVersionCode) }

    /** One per process — a second instance double-captures playback failures and double-credits watch time.
     *  Lazy: its collectors start at once and must only see a fully constructed graph. */
    val playback by lazy {
        val onFailure = CoroutineExceptionHandler { _, e -> logger?.fork("playback")?.captureError(e, "playback coordinator failed") }
        PlaybackCoordinator(this, CoroutineScope(SupervisorJob() + Dispatchers.Default + onFailure))
    }

    /** Accounts handed between linked devices; null while Sonora Connect is not installed or is off. */
    val accountLink: StateFlow<io.ymusic.ui.accounts.AccountLink?> by lazy {
        combine(core.features.observe<io.sonora.core.spi.ConnectFeature>(), settings.flow(AppSettings.connectEnabled)) { connect, on -> connect.takeIf { on } }
            .distinctUntilChanged()
            .map { connect -> connect?.let { io.ymusic.ui.accounts.AccountLink(it) { accounts -> playback.importAccounts(accounts) } } }
            .stateIn(processScope, SharingStarted.Eagerly, null)
    }

    /** Listens and Play again copied between linked devices while Connect is installed; null without a play history. */
    val historySync by lazy {
        val history = playHistory?.takeUnless { guest } ?: return@lazy null
        io.ymusic.ui.playhistory.HistorySync(core.features, history, settings, processScope, logger)
    }

    /** The active server's favorites and chosen playlists kept downloaded; null without downloads or for a guest. */
    val smartDownloads by lazy {
        val service = downloads?.takeUnless { guest } ?: return@lazy null
        io.ymusic.ui.server.SmartDownloads(settings, servers, service, marks::hearts, processScope, logger)
    }

    /** Queued downloads kept back on a metered network while the user asked for Wi-Fi only; null without downloads. */
    val wifiOnlyDownloads by lazy {
        downloads?.let { io.sonora.ui.downloads.WifiOnlyDownloads(settings, it, processScope, logger) }
    }

    /** Unfinished and network-failed downloads coming back by themselves; null without downloads. */
    val downloadRecovery by lazy {
        val service = downloads ?: return@lazy null
        wifiOnlyDownloads // its hold is in place before anything is resumed
        io.sonora.ui.downloads.DownloadRecovery(service, processScope, logger)
    }

    /** Work that must outlive any screen or activity: the process also runs without the UI. */
    internal val processScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, e -> logger?.fork("app")?.captureError(e, "process-scope job failed") },
    )

    /** The player's queue items by source, and any source's songs as queue items. */
    val tracks = io.sonora.core.playback.SourceTracks(core.sources, mediaStore, downloads, logger?.fork("source-tracks")) {
        servers.account()?.let(io.sonora.core.spi.server.ServerSource::instanceId)
    }

    /** The sources' whole libraries. */
    internal val collections by lazy { io.sonora.core.playback.SourceCollections(this, logger?.fork("collections")) }

    internal val takenMarks by lazy { io.sonora.core.marks.TakenMarks(playHistory?.screenCache, logger?.fork("marks")) }

    /** The user's hearts and stars, on this device and in the sources that keep them. */
    val marks by lazy {
        io.sonora.core.marks.SourceMarks(
            playHistory?.marks ?: io.ymusic.ui.playhistory.ItemMarks(null),
            core.sources,
            processScope,
            logger?.fork("marks"),
            takenMarks,
        )
    }

    val episodes = io.sonora.core.marks.EpisodeItems(core.features, tracks, downloads, settings.flow(AppSettings.podcastsEnabled), processScope, logger?.fork("episodes"))

    /** Changes when more items turn out to be episodes, for what shows a [markUriOf]. */
    val episodeFiles get() = episodes.files

    /** What the heart and stars of [item] are kept under; null for a podcast's episode, which has none. */
    fun markUriOf(item: io.ymusic.player.PlayableItem): io.sonora.core.model.MediaUri? = if (episodes.has(item)) null else tracks.uriOf(item)

    /** [marks] by their keys, without those of podcast episodes. */
    internal fun songMarks(marks: Map<String, io.ymusic.ui.playhistory.ItemMark>): Map<String, io.ymusic.ui.playhistory.ItemMark> =
        marks.filterKeys { key -> io.sonora.core.marks.SourceMarks.uriOf(key)?.let(episodes::has) != true }

    /** [markUriOf] for what [task] downloads. */
    internal fun markUriOf(task: io.ymusic.download.DownloadTask): io.sonora.core.model.MediaUri? = if (episodes.has(task)) null else tracks.uriOf(task)

    /** Keeps the marks of device songs on their files; null without a library or a place to keep them. */
    internal val fileMarks by lazy {
        val store = mediaStore ?: return@lazy null
        playHistory?.let { io.sonora.core.marks.FileMarks(it.marks, it.markFiles, store, logger?.fork("marks")) }
    }

    /** The sources' songs by ref, for queues saved across a server's address or sign-in changing. */
    val serverRefs by lazy { io.ymusic.ui.server.ServerRefs(servers, core.sources, tracks, processScope, logger?.fork("server-refs")) }

    internal val playlistImport by lazy { io.sonora.ui.playlists.imports.PlaylistImport(this) }

    internal val missingSongs by lazy { io.sonora.ui.playlists.imports.MissingSongs(this) }

    /** Premium, the drawer's badge. */
    val premium: StateFlow<Boolean> = legacyPremium

    /** Sign-in state, one per process; probes the login on first use. */
    internal val account by lazy { AccountController(this, processScope) }

    /** Library scans, one per process so a scan outlives the screen and the activity that started it. */
    internal val scans by lazy { ScanController(processScope, logger?.fork("library-scan")) }

    /** "Sync now" and the automatic sync of every source. */
    internal val sync by lazy { SyncController(this, processScope) }

    /**
     * Applies a folder pick whose caller is gone: Android killed the process (or the screen) while the picker
     * covered it, then delivered the picked [uri] to a fresh one. [asDownloadLocation] makes it the download
     * location (the shell has registered its bucket already); either way the folder is then scanned.
     */
    fun adoptPickedFolder(uri: String, asDownloadLocation: Boolean) {
        processScope.launch {
            if (asDownloadLocation && !assignDownloadFolder(this@AppGraph, uri, scans::notify)) return@launch
            val rescan = rescanLibrary ?: return@launch
            scans.start { onProgress -> rescan(uri, onProgress) }
        }
    }

    private val appliedUiLanguage = MutableStateFlow(uiLanguageTag(settings).also(::applyUiLocale))

    /** The UI language in effect; the composition rebuilds on it (the platform locale is not snapshot state). */
    val uiLanguage: StateFlow<String> = appliedUiLanguage

    /** Puts [uiLanguage] back as the platform locale after the system reset it (an Android system language change). */
    fun reapplyUiLanguage() = applyUiLocale(appliedUiLanguage.value)

    init {
        // Settings reach the player, cache and locale here, not in App: the process also runs without the UI
        // (Android Auto, media buttons, the playback service).
        val bindings = processScope
        io.ymusic.ui.files.FolderLibraries.start(playHistory, settings, servers, processScope, logger) { artist ->
            similarArtistsOf(this, artist, logger?.fork("folder-radio"))
        }
        bindings.launch {
            settings.flow(AppSettings.uiLanguage).map { uiLanguageTag(settings) }.distinctUntilChanged().collect { tag ->
                applyUiLocale(tag)
                appliedUiLanguage.value = tag
            }
        }
        bindings.launch { AppSettings.retiredKeys.forEach { settings.remove(it) } }
        bindPlayerConfig(bindings)
        bindings.launch { pip.pictureHidden.collect { player.setVideoHidden(it) } }
        bindings.launch { settings.flow(AppSettings.stableVolume).collect { player.setStableVolume(it) } }
        bindings.launch { settings.flow(AppSettings.crossfadeSeconds).collect { player.setCrossfade(it * 1000L) } }
        bindings.launch { settings.flow(AppSettings.crossfadeSameAlbum).collect { player.setCrossfadeSameAlbum(it) } }
        bindings.launch { settings.flow(AppSettings.fadeOnPause).collect { player.setFadeOnPause(it) } }
        bindSmartFades(bindings)
        bindEnergySaver(bindings)
        bindSongGains(bindings)
        bindStreamCache(bindings)
        bindLogLevel(bindings)
        bindings.launch {
            combine(
                settings.flow(AppSettings.normalization),
                settings.flow(AppSettings.normalizationPreamp),
                settings.flow(AppSettings.preventClipping),
            ) { mode, preamp, preventClipping ->
                Normalization(normalizationModeOf(mode), preamp.coerceIn(-12f, 12f), preventClipping)
            }.collect { player.setNormalization(it) }
        }
        bindPlayerCacheLimit(bindings)
        sync.start()
        fileMarks?.start(bindings)
        bindings.launch {
            player.watchNextSeen.collect { seen ->
                // The Recommended feed's raw material; a failed hand-off must never disturb playback.
                runSuspendCatching { engines.handleWebViewPlayNext(seen.videoId, seen.contentsJson) }
                    .onFailure { logger?.fork("watch-next-harvest")?.log(Logger.Level.WARN, "harvest hand-off failed", it) }
            }
        }
        // Process-lifetime like the graph itself: every queue is recorded, whatever screen is up.
        playHistory?.takeUnless { guest }?.let {
            PlayAgainRecorder(
                player,
                it.playAgain,
                logger?.fork("play-again"),
                labelOf = { queueId -> playback.queueLabels.value[queueId] },
                serverRefOf = serverRefs::refOf,
            ) { item ->
                item is PlayableItem.LocalMedia && item.uri in temporaryUris.value
            }
                .start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
        bindings.launch { historySync }
        bindings.launch { marks }
        bindings.launch { accountLink }
        bindings.launch { smartDownloads }
        bindings.launch { wifiOnlyDownloads }
        bindings.launch { downloadRecovery }
        bindings.launch {
            val savedLoop = settings.string(PlaybackLoopModeKey, "").value
            player.setLoopMode(LoopMode.entries.firstOrNull { it.name == savedLoop } ?: LoopMode.None)
            player.setShuffle(settings.string(PlaybackShuffleKey, "0").value == "1")
            player.queue.map { it.shuffle to it.loopMode }.distinctUntilChanged().collect { (shuffle, loop) ->
                settings.putString(PlaybackShuffleKey, if (shuffle) "1" else "0")
                settings.putString(PlaybackLoopModeKey, loop.name)
            }
        }
    }

    /** Restores the saved quality, audio-only, volume, speed, pitch and EQ, and saves every later change. */
    private fun bindPlayerConfig(scope: CoroutineScope) {
        scope.launch {
            val quality = settings.string(PlaybackQualitySettingKey, VideoQualityState.AUTO).value
            if (quality != VideoQualityState.AUDIO_ONLY) player.selectVideoQuality(quality)
            player.setAudioOnly(settings.string(PlaybackAudioOnlyKey, "1").value != "0")
            player.volume = settings.string(PlaybackVolumeKey, "1").value.toFloatOrNull()?.coerceIn(0f, 1f) ?: 1f
            player.speed = settings.string(PlaybackSpeedKey, "1").value.toFloatOrNull()?.coerceIn(0.25f, 4f) ?: 1f
            player.setPitch(settings.string(PlaybackPitchKey, "1").value.toFloatOrNull()?.coerceIn(0.5f, 2f) ?: 1f)
            settings.string(PlaybackEqKey, "").value.split(',').mapNotNull { it.toFloatOrNull() }.let { eq ->
                if (eq.size >= 12) {
                    player.setBassBoost(eq[0])
                    player.setVirtualizer(eq[1])
                    player.setEqBands(eq.drop(2).take(10))
                    eq.getOrNull(12)?.let { player.setPreamp(it) }
                }
            }
            bindParametricEq(this)
            launch {
                player.config.map { it.preferVideoQuality.first }.distinctUntilChanged()
                    .collect { settings.putString(PlaybackQualitySettingKey, it) }
            }
            launch {
                combine(player.config.map { it.audioOnly }, pip.demotedToAudioOnly) { audioOnly, demoted ->
                    audioOnly.takeUnless { demoted }
                }.filterNotNull().distinctUntilChanged()
                    .collect { settings.putString(PlaybackAudioOnlyKey, if (it) "1" else "0") }
            }
            launch {
                player.config.map { listOf(it.volume, it.speed, it.pitchFactor) to Triple(it.bassBoostDb, it.virtualizer, it.eqBands to it.preampDb) }
                    .distinctUntilChanged()
                    .collect { (levels, eq) ->
                        settings.putString(PlaybackVolumeKey, levels[0].toString())
                        settings.putString(PlaybackSpeedKey, levels[1].toString())
                        settings.putString(PlaybackPitchKey, levels[2].toString())
                        // bass, virtualizer, 10 bands, preamp — preamp last so 12-value saves still load.
                        settings.putString(PlaybackEqKey, "${eq.first},${eq.second},${eq.third.first.joinToString(",")},${eq.third.second}")
                    }
            }
        }
    }

    private fun bindPlayerCacheLimit(scope: CoroutineScope) {
        val cache = playerCache ?: return
        scope.launch {
            settings.flow(AppSettings.playerCacheMaxMb).collect { mb ->
                runSuspendCatching { withContext(Dispatchers.IO) { cache.blobs.setMaxSize(mb * 1024L * 1024L) } }
                    .onFailure { error ->
                        val log = logger?.fork("player-cache")
                        if (error.errorCode() == DISK_FULL_CODE) {
                            log?.log(Logger.Level.WARN, "player cache cap: storage is full", error)
                        } else {
                            log?.captureError(error, "player cache cap failed")
                        }
                    }
            }
        }
    }

    /** Video-only Now Playing: stretch the picture to the hole. The other layouts always fit. */
    val videoFillScreen = mutableStateOf(false)

    /** Landscape Now Playing shows the queue beside the video, in full screen too; kept while the app runs. */
    val nowPlayingQueueShown = mutableStateOf(true)

    /** Fullscreen only: how the video follows the phone's rotation, regardless of the system lock. */
    val videoRotation = mutableStateOf(VideoRotation.Free)

    val localeEpoch = MutableStateFlow(0)

    /**
     * App-wide reload signal (desktop F5/Cmd+R, Sync now, the automatic sync): the visible feed surface refetches.
     * Each carries whether the user asked for it, so a screen tells a failure of only those.
     */
    val refreshRequests = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)

    fun requestRefresh(asked: Boolean = true) {
        refreshRequests.tryEmit(asked)
    }
}

/** Renaming a media file in its own folder. */
@WorkerThread
interface FileRenaming {
    /** The file's current name, extension included; null when it is gone. */
    fun nameOf(uri: String): String?

    /** Renames the file to [newName] (extension included) and returns its new uri. Throws on failure. */
    fun rename(uri: String, newName: String): String
}

/** The stored [AppSettings.normalization] value as a mode; anything unknown is the default, per track. */
internal fun normalizationModeOf(stored: String): NormalizationMode = when (stored) {
    "off" -> NormalizationMode.Off
    "album" -> NormalizationMode.Album
    else -> NormalizationMode.Track
}
