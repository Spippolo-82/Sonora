package io.ymusic.android

import android.app.Activity
import android.app.Application
import android.app.UiModeManager
import android.content.ComponentCallbacks2
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.system.OsConstants
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.SonoraCoreContainer
import io.sonora.feature.connect.installConnect
import io.sonora.feature.lyrics.installLyrics
import io.sonora.feature.playlists.PlaylistDatabase
import io.sonora.feature.playlists.installPlaylists
import io.sonora.feature.podcast.installPodcasts
import io.sonora.feature.scrobble.installScrobbling
import io.sonora.feature.share.SharePlatform
import io.sonora.feature.share.installShare
import io.sonora.feature.sponsorblock.installSponsorBlock
import io.sonora.feature.tags.TagEditor
import io.sonora.feature.tags.installTags
import io.sonora.feature.tags.reader.installTagReader
import io.sonora.feature.waveform.installWaveforms
import io.sonora.player.SilenceEdges
import io.sonora.player.StreamCache
import io.sonora.player.createSonoraLocalPlayer
import io.sonora.source.local.CachedMediaStore
import io.sonora.source.local.LocalLibrary
import io.sonora.source.local.installLocalSource
import io.sonora.source.server.installServerSources
import io.sonora.source.youtube.installYouTubeSource
import io.sonora.update.GitHubUpdateFeed
import io.ymusic.download.DownloadChange
import io.ymusic.download.DownloadFolderAccessException
import io.ymusic.download.db.DownloadDatabase
import io.ymusic.dynamicengine.CacheStore
import io.ymusic.dynamicengine.DefaultJsSourceProvider
import io.ymusic.dynamicengine.DynamicEngineManager
import io.ymusic.dynamicengine.EMBEDDED_PLAYER_JS_VERSION
import io.ymusic.dynamicengine.ENGINE_BUNDLE
import io.ymusic.dynamicengine.JsSourceProvider
import io.ymusic.dynamicengine.androidEngineCacheStore
import io.ymusic.dynamicengine.player.bindMseNativeLogs
import io.ymusic.dynamicengine.playerJsSource
import io.ymusic.dynamicengine.yt.ytLoginStatus
import io.ymusic.imageloader.DiskScaledImageCache
import io.ymusic.imageloader.DiskVariantIndex
import io.ymusic.imageloader.ImageLoader
import io.ymusic.imageloader.ImageSourceCache
import io.ymusic.imageloader.defaultMemoryCacheBudget
import io.ymusic.imageloader.fileFetcher
import io.ymusic.imageloader.networkFetcher
import io.ymusic.logstore.DbLogger
import io.ymusic.logstore.LogStore
import io.ymusic.logstore.androidLogDatabaseDriver
import io.ymusic.mediascanner.DocumentInfo
import io.ymusic.mediascanner.FfmpegMetadataExtractor
import io.ymusic.mediascanner.MediaScanner
import io.ymusic.mediascanner.SafDocumentsProvider
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.mediaStoreAndroidDriver
import io.ymusic.mediastore.model.BucketDraft
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mse.MseDecoderCaps
import io.ymusic.mse.MseVideoSurface
import io.ymusic.player.LocalPlayerContext
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.PlayerEngines
import io.ymusic.player.createLocalPlayer
import io.ymusic.player.createPlayer
import io.ymusic.player.isPlaying
import io.ymusic.player.mse.MsePlayer
import io.ymusic.player.showsVideo
import io.ymusic.quickjs.QuickJsRuntime
import io.ymusic.remoteconfig.ApiService
import io.ymusic.remoteconfig.HttpApiService
import io.ymusic.remoteconfig.RemoteConfig
import io.ymusic.remoteconfig.RunningBundles
import io.ymusic.remoteconfig.StatUsage
import io.ymusic.settings.AppSettings
import io.ymusic.settings.EngineSettingKeys
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.anonymousDeviceId
import io.ymusic.settings.flow
import io.ymusic.settings.limitedTo
import io.ymusic.settings.put
import io.ymusic.ui.APP_HTTP_TIMEOUT
import io.ymusic.ui.AndroidInputMode
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppHttpClients
import io.ymusic.ui.CookieSignInScreen
import io.ymusic.ui.FolderWriteProblem
import io.ymusic.ui.ScanResult
import io.ymusic.ui.YtEngineSabrSpecResolver
import io.ymusic.ui.bundleConfig
import io.ymusic.ui.downloadLocationFolder
import io.ymusic.ui.ensureAppLanguage
import io.ymusic.ui.importSessionCookies
import io.ymusic.ui.loaderYoutubeArt
import io.ymusic.ui.localArtUrl
import io.ymusic.ui.mediaStoreArtFetcher
import io.ymusic.ui.playhistory.PlayHistorySchema
import io.ymusic.ui.playhistory.PlayHistoryStore
import io.ymusic.ui.registerCompletedDownload
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.sponsorblock.SponsorBlockSchema
import io.ymusic.ui.sponsorblock.SqliteSponsorBlockStore
import io.ymusic.ui.toScanResult
import io.ymusic.ytmedia.YOUTUBE_USER_AGENT
import io.ymusic.ytmedia.cache.DiskMediaBlobCache
import io.ymusic.ytmedia.cache.MediaCache
import io.ymusic.ytmedia.cache.SqlDelightBlobIndex
import io.ymusic.ytmedia.cache.SqlDelightCacheStats
import io.ymusic.ytmedia.cache.SqlDelightSegmentIndex
import io.ymusic.ytmedia.db.SegmentDatabase
import io.ymusic.ytmedia.proxy.LocalMediaProxy
import kmpcommon.WorkerThread
import kmpcommon.log.Logger
import kmpcommon.log.TeeLogger
import kmpcommon.log.info
import kmpcommon.uri.Uri
import kmpffmpeg.AndroidFfInputResolver
import kmpffmpeg.metadata.FfmpegMetadataGetter
import kmphttp.KmpHttpClient
import kmphttp.RedirectOptions
import kmphttp.create
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import okio.Path.Companion.toPath
import okio.sink
import okio.source
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental
import java.io.File
import java.lang.ref.WeakReference
import kotlin.math.roundToInt

/**
 * The PROCESS-scoped half of the app graph: everything that must exist exactly once no matter how
 * many times the Activity is recreated. AppHttpClients is the load-bearing member — a second
 * instance would open a second okhttp Cache over the same directory, which corrupts it (see its
 * KDoc) — but the engine manager, media store, settings and image loader equally have no business
 * dying with a rotation.
 */
class SharedServices(
    val http: AppHttpClients,
    val cookies: WebViewCookieJar,
    val settings: PrefsSettingsStore,
    /** [settings] as the YouTube engines see it. */
    val engineSettings: SettingsStore,
    val engines: DynamicEngineManager,
    val cacheStore: CacheStore,
    val mediaStore: CachedMediaStore,
    /** The MSE player bundle, upgraded between player sessions. */
    val playerJs: JsSourceProvider,
    val imageLoader: ImageLoader,
    val clearImageCaches: suspend () -> Unit,
    val stats: StatUsage,
    val updates: AndroidAppUpdates,
    /** The YMusic service; null when this build has no service url. */
    val api: ApiService?,
    val remoteConfig: RemoteConfig,
    /** The running engine.js / player.js revisions the service calls report. */
    val runningBundles: RunningBundles,
)

class YMusicApplication : Application() {

    /** The v3 registries, for the graph and every Android surface (Auto, widgets) alike. */
    val sonoraCore = SonoraCoreContainer()

    /** The resumed MainActivity, for launches that must stay in YMusic's task (share). */
    var resumedActivity: WeakReference<Activity>? = null

    /** The system share sheet, over the visible activity when there is one. */
    private fun bindHomeNetwork(connectivity: android.net.ConnectivityManager?) {
        val wifi = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
        val home = io.sonora.source.server.HomeNetwork
        home.namesWifi = wifi != null
        home.canReadWifi = { hasLocation() }
        home.wifiName = { currentWifiName(connectivity, wifi) }
        home.requestAccess = {
            hasLocation() || permissionRequester?.invoke(android.Manifest.permission.ACCESS_FINE_LOCATION) == true
        }
        home.localAddresses = { localAddresses(connectivity) }
        home.openSettings = {
            val settings = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null))
            startActivity(settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        var last: String? = null
        connectivity?.registerDefaultNetworkCallback(
            object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) = changed(network)

                override fun onLost(network: android.net.Network) = changed(null)

                override fun onCapabilitiesChanged(network: android.net.Network, capabilities: android.net.NetworkCapabilities) =
                    changed(network)

                override fun onLinkPropertiesChanged(network: android.net.Network, properties: android.net.LinkProperties) =
                    changed(network)

                // Capabilities change with every signal tick: only a different network, Wi-Fi name or address counts.
                private fun changed(network: android.net.Network?) {
                    val key = "$network/${currentWifiName(connectivity, wifi)}/${localAddresses(connectivity)}"
                    if (key == last) return
                    last = key
                    home.changes.value++
                }
            },
        )
    }

    private fun hasLocation(): Boolean =
        checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED

    private fun localAddresses(connectivity: android.net.ConnectivityManager?): List<Pair<String, Int>> {
        val properties = connectivity?.getLinkProperties(connectivity.activeNetwork) ?: return emptyList()
        return properties.linkAddresses
            .filter { it.address is java.net.Inet4Address && !it.address.isLoopbackAddress }
            .mapNotNull { link -> link.address.hostAddress?.let { it to link.prefixLength } }
    }

    /** The Wi-Fi network's name; Android hides it without the location permission. */
    @Suppress("DEPRECATION")
    private fun currentWifiName(connectivity: android.net.ConnectivityManager?, wifi: android.net.wifi.WifiManager?): String? {
        val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork) ?: return null
        if (!capabilities.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) || !hasLocation()) return null
        val ssid = wifi?.connectionInfo?.ssid?.removeSurrounding("\"") ?: return null
        return ssid.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
    }

    private fun startShare(intent: Intent) {
        val chooser = Intent.createChooser(intent, null)
        val activity = resumedActivity?.get()
        if (activity != null) activity.startActivity(chooser) else startActivity(chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The app log (`logs.db`): feedback export and the lines an error event sends. Lazy: needs a Context. */
    val logStore: LogStore by lazy { LogStore(androidLogDatabaseDriver(this)) }

    /** The app's root logger: the app log, and logcat in debug builds only. */
    val rootLogger: Logger by lazy {
        val db = DbLogger(logStore)
        (if (BuildConfig.DEBUG) TeeLogger(db, LogcatLogger()) else db).also { it.bindMseNativeLogs() }
    }

    /** Escaped coroutine failures are still one job dying — capture, don't crash the process. */
    private fun uncaught(scopeName: String) = CoroutineExceptionHandler { _, e ->
        rootLogger.fork(scopeName).fork("uncaught").captureUnlessEnvironmental(e)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + uncaught("app-default"))

    /** Main-thread, app-lifetime scope for playback glue (service start, audio focus). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaught("app-main"))

    /** Activities between onStart and onStop: above zero, the app is in front. */
    private val startedActivities = MutableStateFlow(0)

    override fun onCreate() {
        super.onCreate()
        CrashCapture.installHandler({ rootLogger }, { logStore })
        // Before the graph applies the user's log level, which may leave out INFO.
        rootLogger.fork("app").info("Sonora ${BuildConfig.VERSION_NAME} (${BuildConfig.BASE_VERSION_CODE}) started")
        scope.launch(Dispatchers.IO) { CrashCapture.logPreviousExits(this@YMusicApplication, rootLogger) }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = startedActivities.update { it + 1 }
            override fun onActivityStopped(activity: Activity) = startedActivities.update { it - 1 }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /** The home-screen player widgets; live once the graph is built. */
    val widgets: PlayerWidgets by lazy { PlayerWidgets(this, appScope, rootLogger.fork("widgets")) }

    /** The current Activity's folder pick (a SAF tree, or a `file://` folder where the device has no tree
     *  picker), registered while it lives. The graph is app-scoped but a pick needs an Activity; a scan is
     *  always user-driven, so one is up when this runs. `writable` = only a folder the app can write into may be
     *  chosen (the download location). */
    @Volatile var folderPicker: (suspend (writable: Boolean) -> Uri?)? = null

    /** The picks [folderPicker] is waiting on; outlives the Activity that launched the picker. */
    internal val folderPicks = FolderPicks()

    /** The current Activity's QR scan — same lifecycle as [folderPicker]. */
    @Volatile var qrScanner: (suspend () -> String?)? = null

    /** The current Activity's voice search — same lifecycle as [folderPicker]. */
    @Volatile internal var speechInput: AndroidSpeechInput? = null

    private fun speechRecognitionAvailable(): Boolean =
        packageManager.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty() ||
            SpeechRecognizer.isRecognitionAvailable(this)

    /** The current Activity's PIN / biometric prompt — same lifecycle as [folderPicker]. */
    @Volatile var deviceOwnerAuth: (suspend (String, String) -> Boolean)? = null

    /** The current Activity's "save as" picker (suggested name, mime type) — same lifecycle as [folderPicker]. */
    @Volatile var documentCreator: (suspend (String, String) -> android.net.Uri?)? = null

    /** The current Activity's single-file picker (accepted mime types) — same lifecycle as [folderPicker]. */
    @Volatile var documentOpener: (suspend (List<String>) -> android.net.Uri?)? = null

    /** The current Activity's runtime permission prompt — same lifecycle as [folderPicker]. */
    @Volatile var permissionRequester: (suspend (String) -> Boolean)? = null

    // For onTrimMemory, which cannot await the deferred; set once the build completes.
    @Volatile private var builtImageLoader: ImageLoader? = null

    /** Built off-main on FIRST await, not in onCreate — the first CookieManager.getInstance()
     *  alone initializes the whole WebView provider, which froze a slow device for seconds. */
    private val streamCache by lazy { StreamCache(this, rootLogger.fork("stream-cache")) }

    val services: Deferred<SharedServices> by lazy { scope.async { buildServices() } }

    private var builtGraph: Deferred<AppGraph>? = null

    /** Single-flight graph build over [services]; call from the main thread. Playback must outlive
     *  the Activity (the [PlaybackService] mirrors the player into a MediaSession after the UI is
     *  gone), so the player and its video container live here, against the application context. */
    fun graphAsync(): Deferred<AppGraph> =
        builtGraph ?: appScope.async { buildGraph() }.also { builtGraph = it }

    /** The graph [graphAsync] has built, without starting a build; null before (nothing plays yet). */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun graphIfBuilt(): AppGraph? = builtGraph?.takeIf { it.isCompleted && !it.isCancelled }?.getCompleted()

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // A system language change resets the default locale before the Activity is recreated.
        graphIfBuilt()?.reapplyUiLanguage()
    }

    /** Device facts every engine sees in `versions`: the real display for YouTube's quality cap, the
     *  rest for device-specific fixes in a remote bundle. */
    private fun hostVersions(): Map<String, Any> {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION") // getRealMetrics: the whole display, which is what a browser's screen reports
        getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.getRealMetrics(metrics)
        return buildMap {
            put("os", "android")
            put("osVersion", Build.VERSION.RELEASE.orEmpty())
            put("brand", Build.BRAND.orEmpty())
            put("model", Build.MODEL.orEmpty())
            if (metrics.widthPixels > 0 && metrics.heightPixels > 0 && metrics.density > 0f) {
                put("screenWidth", metrics.widthPixels)
                put("screenHeight", metrics.heightPixels)
                put("screenDensity", metrics.density.toDouble())
            }
        }
    }

    private suspend fun buildServices(): SharedServices {
        MseDecoderCaps.start(rootLogger)
        QuickJsRuntime.hostVersions = hostVersions()
        // YouTube + API cookies live in the WebView CookieManager (the login WebView writes
        // there; this jar is a wrapper so HTTP sees the same store).
        val cookies = WebViewCookieJar()
        // One client stack, one disk cache, shared by the engine and the player's embed fetch.
        val http = AppHttpClients(cacheDir.resolve("http-cache").toOkioPath(), logger = rootLogger)
        val settings = PrefsSettingsStore.open(this)
        settings.onSealFailure = { message, error -> rootLogger.fork("secrets").log(Logger.Level.WARN, message, error) }
        val engineSettings = settings.limitedTo(EngineSettingKeys) { key ->
            rootLogger.fork("engine-settings").log(Logger.Level.WARN, "the engine asked for the setting $key, which it may not see")
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val uiModes = getSystemService(UiModeManager::class.java)
            scope.launch {
                settings.flow(AppSettings.theme).collect { theme ->
                    val darkWhenSystemLight = io.ymusic.ui.isDarkTheme(theme, systemDark = false)
                    val followsSystem = darkWhenSystemLight != io.ymusic.ui.isDarkTheme(theme, systemDark = true)
                    uiModes.setApplicationNightMode(
                        when {
                            followsSystem -> UiModeManager.MODE_NIGHT_AUTO
                            darkWhenSystemLight -> UiModeManager.MODE_NIGHT_YES
                            else -> UiModeManager.MODE_NIGHT_NO
                        },
                    )
                }
            }
        }
        val deviceId = settings.anonymousDeviceId()

        // The one client of the YMusic service; null when this build has no service url. Its own
        // client instance carries the API cookie jar (the activity watermark survives restarts) —
        // the engine client stays jar-less on purpose, the engine JS owns YouTube cookies.
        val runningBundles = RunningBundles(
            engineFloor = maxOf(BuildConfig.ENGINE_JS_VERSION.toInt(), settings.flow(AppSettings.lastLoadedEngineJsVer).value),
            playerFloor = maxOf(EMBEDDED_PLAYER_JS_VERSION.toInt(), settings.flow(AppSettings.lastLoadedPlayerJsVer).value),
        )
        AndroidInputMode.init(this)
        val api = BuildConfig.REMOTE_CONFIG_URL.takeIf { it.isNotBlank() }?.let { baseUrl ->
            HttpApiService(
                client = http.engine.newBuilder().apply {
                    cookieJar = cookies
                }.build(),
                os = "android",
                osVersion = android.os.Build.VERSION.RELEASE ?: "",
                appVersionCode = BuildConfig.BASE_VERSION_CODE,
                appVersionName = BuildConfig.VERSION_NAME,
                deviceId = deviceId,
                baseUrl = baseUrl,
                now = { System.currentTimeMillis() },
                // The device's preferred ABI, so the service can offer its split APK.
                arch = android.os.Build.SUPPORTED_ABIS.firstOrNull(),
                bundles = runningBundles,
                formFactor = if (AndroidInputMode.isTelevision) "tv" else null,
            )
        }
        // Flags, the newest JS bundle revisions, and update availability. Started here so the first
        // fetch overlaps the rest of startup; nothing waits on it, the JS bundles follow what it publishes.
        val remoteConfig = RemoteConfig(
            api = api,
            cacheFile = File(filesDir, "remote-config.json").toOkioPath(),
            fileSystem = FileSystem.SYSTEM,
            scope = appScope,
            now = { System.currentTimeMillis() },
            log = rootLogger.fork("remote-config"),
        ).also { it.checkUpdate() } // app open is itself a hotpoint
        appScope.launch {
            // The cap waits for the loaded config: the store trims nothing until it has one.
            remoteConfig.awaitLoaded()
            remoteConfig.features.collect { logStore.setMaxLines(it.logLines) }
        }
        // Anonymous usage stats — held by SharedServices so the graph (and any screen) can
        // record events. The "Send anonymous stats" answer is read per event, so the Settings
        // switch applies live, and a disabled gate costs nothing.
        val stats = StatUsage(
            api = api,
            enabled = { settings.flow(AppSettings.stats).value },
            queueFile = File(filesDir, "stat-queue.json").toOkioPath(),
            fileSystem = FileSystem.SYSTEM,
            scope = scope,
            now = { System.currentTimeMillis() },
            log = rootLogger.fork("stats"),
        ).also { it.onAppStart() }
        // First launch decides the app language (device if supported, else English) and persists
        // it — BEFORE the engine starts: the engine pulls the same key as its content-language.
        ensureAppLanguage(settings)
        // The engine bundle: asset embed (no compiled-in constant) + file cache + the revision the
        // config service publishes, which the manager follows from start.
        val engineSource = DefaultJsSourceProvider(
            client = http.engine,
            config = remoteConfig.bundleConfig(remoteConfig.engineJs),
            name = ENGINE_BUNDLE,
            publicKey = BuildConfig.BUNDLE_PUBLIC_KEY,
            embedVersion = BuildConfig.ENGINE_JS_VERSION,
            embedSource = { assets.open("engine_ymusic.js").readBytes().decodeToString() },
            fileSystem = FileSystem.SYSTEM,
            directory = File(filesDir, "engine-js").toOkioPath(),
            now = { System.currentTimeMillis() },
            logger = rootLogger,
            ioDispatcher = Dispatchers.IO,
        )
        val cacheStore = androidEngineCacheStore(this, logger = rootLogger)
        val engines = DynamicEngineManager(
            http.engine,
            appVersion = BuildConfig.BASE_VERSION_CODE,
            logger = rootLogger,
            cacheStore = cacheStore,
            cookieJar = cookies,
            settings = engineSettings,
            remoteFeature = { remoteConfig.awaitLoaded().features.getByKey(it) },
            // Debug builds crash on an engine-thread stall (StrictMode-style); release only logs.
            strictStints = BuildConfig.DEBUG,
            onBackendVersion = { version ->
                runningBundles.engine = version
                scope.launch { settings.put(AppSettings.lastLoadedEngineJsVer, version) }
            },
            jsSource = engineSource,
        )
        engines.start()

        val mediaStore = CachedMediaStore(BetterMediaStore.create(mediaStoreAndroidDriver(this)), scope)

        // Thumbnails: everything is a fetcher — http on a cache-less client (originals stream to
        // the fetcher's disk cache, decode from file) + local files + art:// embedded covers via
        // the bundled ffmpeg (absent binary keeps art:// unresolved → placeholders). Memory budget
        // scales with the device's heap class; onTrimMemory (below) sheds it under pressure.
        val ffmpegBin = File(applicationInfo.nativeLibraryDir, "libffmpeg.so")
            .takeIf { it.exists() }?.absolutePath
        val imageSourceCache = ImageSourceCache(FileSystem.SYSTEM, cacheDir.resolve("image-source-cache").toOkioPath())
        val imageCoverCache = ImageSourceCache(FileSystem.SYSTEM, cacheDir.resolve("image-cover-cache").toOkioPath(), 32L * 1024 * 1024)
        val imageNetworkFetcher = networkFetcher(http.image, imageSourceCache)
        var loaderRef: ImageLoader? = null
        val imageLoader = ImageLoader(
            fetchers = listOfNotNull(
                imageNetworkFetcher,
                fileFetcher(),
                ffmpegBin?.let {
                    val artLogger = rootLogger.fork("local-art")
                    mediaStoreArtFetcher(
                        FfmpegMetadataGetter(it, AndroidFfInputResolver(contentResolver)),
                        mediaStore,
                        loaderYoutubeArt { checkNotNull(loaderRef) },
                        artLogger,
                        coverCache = imageCoverCache,
                        frameFallback = PlatformVideoFrameExtractor(this, artLogger),
                        extractorVersion = BuildConfig.BASE_VERSION_CODE.toString(),
                    )
                },
            ),
            scaledCache = DiskScaledImageCache(FileSystem.SYSTEM, cacheDir.resolve("image-scaled-cache").toOkioPath()),
            logger = rootLogger,
            memoryCacheBytes = defaultMemoryCacheBudget(this),
            variantIndex = DiskVariantIndex(FileSystem.SYSTEM, cacheDir.resolve("image-variants").toOkioPath()),
        ).also {
            loaderRef = it
            builtImageLoader = it
        }

        val playerJs = playerJsSource(
            client = http.engine,
            config = remoteConfig.bundleConfig(remoteConfig.playerJs),
            publicKey = BuildConfig.BUNDLE_PUBLIC_KEY,
            fileSystem = FileSystem.SYSTEM,
            directory = File(filesDir, "player-js").toOkioPath(),
            now = { System.currentTimeMillis() },
            logger = rootLogger,
            ioDispatcher = Dispatchers.IO,
        )
        val updateFeed = GitHubUpdateFeed(
            client = http.engine,
            section = "android",
            builds = Build.SUPPORTED_ABIS.toList(),
            signedPrefix = "app-android-",
            scope = scope,
            logger = rootLogger,
            publicKey = BuildConfig.UPDATE_PUBLIC_KEY,
            enabled = !BuildConfig.TEST_BUILD,
        )
        val updates = AndroidAppUpdates(
            context = this,
            client = http.engine,
            currentVersionCode = BuildConfig.BASE_VERSION_CODE,
            scope = scope,
            logger = rootLogger,
            autoDownload = { settings.flow(AppSettings.autoDownloadUpdates).value },
            autoDownloadFailed = { settings.flow(AppSettings.updateAutoDownloadFailed).value },
            rememberAutoDownloadFailed = { settings.put(AppSettings.updateAutoDownloadFailed, it) },
            fetchUpdate = updateFeed::refresh,
            downloadSite = { GitHubUpdateFeed.DOWNLOAD_PAGE },
            configUpdates = updateFeed.latest,
        )
        updates.pruneDownloads()
        val clearImageCaches: suspend () -> Unit = {
            imageSourceCache.clear()
            imageCoverCache.clear()
            imageLoader.clearDiskCache()
        }
        return SharedServices(http, cookies, settings, engineSettings, engines, cacheStore, mediaStore, playerJs, imageLoader, clearImageCaches, stats, updates, api, remoteConfig, runningBundles)
    }

    private suspend fun buildGraph(): AppGraph {
        // One shared video host (a FrameLayout): the local engine adds its SurfaceView, MSE paints
        // into a TextureView, and a hidden WebView cooks download specs. Views must be born on the
        // main thread; everything else builds off it (see [services]).
        val videoContainer = FrameLayout(this)
        val downloadContainer = FrameLayout(this).apply { visibility = View.GONE }
        videoContainer.addView(downloadContainer, FrameLayout.LayoutParams(1, 1))
        val mseTexture = TextureView(this).apply { isOpaque = true }
        videoContainer.addView(
            mseTexture,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )
        mseTexture.visibility = View.GONE
        val mseBridge = MseSurfaceBridge(mseTexture, rootLogger.fork("mse-surface"))
        mseTexture.surfaceTextureListener = mseBridge.listener
        val graph = withContext(Dispatchers.Default) {
            buildGraphOffMain(videoContainer, downloadContainer, mseTexture, mseBridge)
        }
        installLyrics(graph.core.features, graph.core.sources, graph.core.uiExtensions, graph.settings, rootLogger)
        installShare(graph.core.features, graph.core.sources, graph.core.uiExtensions, graph.settings, SharePlatform(graph.shareText, graph.shareImage), rootLogger)
        installPodcasts(graph.core.features, graph.core.uiExtensions, graph.settings, graph.openDocument, graph.createDocument, scope, rootLogger)
        installSponsorBlock(
            graph.core.features,
            graph.core.uiExtensions,
            graph.settings,
            SqliteSponsorBlockStore(walDriver(SponsorBlockSchema, this, "sponsor-block.db", rootLogger)),
            graph.api,
            scope,
            rootLogger,
        )
        installScrobbling(
            graph.core.features,
            graph.core.uiExtensions,
            graph.core.playbackEvents,
            graph.settings,
            scope,
            rootLogger,
            artistMbid = io.sonora.feature.tags.MetadataLookup::artistMbid,
        )
        // The session/notification host must be up whenever playback is — every playing transition
        // (re)starts it. Playback only ever starts from a user action with the app foregrounded, so
        // the FGS-start restriction doesn't bite; if it ever does, media3 notification actions and
        // media buttons can still revive the service.
        appScope.launch {
            combine(graph.player.status, graph.player.queue) { status, queue -> isPlaying(status, queue) }
                .distinctUntilChanged()
                .filter { it }
                .collect {
                    try {
                        ContextCompat.startForegroundService(
                            this@YMusicApplication,
                            Intent(this@YMusicApplication, PlaybackService::class.java),
                        )
                    } catch (e: IllegalStateException) {
                        rootLogger.fork("playback-service").log(Logger.Level.WARN, "foreground start rejected", e)
                    }
                }
        }
        AudioFocusCoordinator(this, graph.player, graph.settings, appScope, rootLogger.fork("audio-focus")).start()
        SystemAudioEffects(this, graph.player, graph.settings, appScope, rootLogger.fork("system-audio-fx")).start()
        widgets.attach(graph)
        graph.pruneUngrantedFolders?.let { prune -> scope.launch { prune() } }
        scope.launch { StartupCleanups(this@YMusicApplication, graph.settings, rootLogger).run() }
        // Same pattern for downloads: any change that (re)starts work also (re)starts the
        // dataSync foreground host; the service winds itself down when the queue drains. Enqueue
        // and resume are user actions with the app foregrounded, so FGS-start is permitted.
        graph.downloads?.let { downloads ->
            appScope.launch {
                downloads.changes.collect { change ->
                    val startsWork = change is DownloadChange.Added ||
                        (
                            change is DownloadChange.StateChanged &&
                                change.state.isActive
                            )
                    if (startsWork) {
                        try {
                            ContextCompat.startForegroundService(
                                this@YMusicApplication,
                                Intent(this@YMusicApplication, DownloadForegroundService::class.java),
                            )
                        } catch (e: IllegalStateException) {
                            rootLogger.fork("download-service").log(Logger.Level.WARN, "foreground start rejected", e)
                        }
                    }
                }
            }
        }
        return graph
    }

    private suspend fun buildGraphOffMain(
        videoContainer: FrameLayout,
        downloadContainer: FrameLayout,
        mseTexture: TextureView,
        mseBridge: MseSurfaceBridge,
    ): AppGraph {
        val shared = services.await()
        val servers = installServerSources(
            sonoraCore.sources,
            sonoraCore.features,
            sonoraCore.uiExtensions,
            shared.settings,
            CoroutineScope(appScope.coroutineContext + Dispatchers.Default),
        )

        // The player cache; shared read-only with the download stack so a download reuses segments already
        // cached from playback (never writing into it).
        val playerCache = run {
            val cacheRoot = File(applicationContext.cacheDir, "player-cache").apply { mkdirs() }
            val driver = walDriver(SegmentDatabase.Schema, applicationContext, "yt_segments.db", rootLogger) // shared: span index + segment index
            MediaCache(
                DiskMediaBlobCache(
                    cacheRoot.toOkioPath(),
                    FileSystem.SYSTEM,
                    SqlDelightBlobIndex(driver, now = { System.currentTimeMillis() }),
                    logger = rootLogger.fork("player-cache"),
                ),
                SqlDelightSegmentIndex(driver, now = { System.currentTimeMillis() }),
                SqlDelightCacheStats(driver),
                logger = rootLogger.fork("player-cache"),
            ).also { it.pruneIndex() }
        }
        val mediaProxyClient = KmpHttpClient.create {
            defaultExecuteTimeout = APP_HTTP_TIMEOUT
            logger = rootLogger.fork("kmphttp")
            cookieJar = shared.cookies
            defaultRedirectOptions = RedirectOptions(followRedirects = true, followSslRedirects = true)
        }
        val mediaProxy = LocalMediaProxy(
            playerCache,
            mediaProxyClient,
            userAgent = YOUTUBE_USER_AGENT,
            logger = rootLogger,
            // Per-request media-path logging — debug builds only, it narrates the hot path.
            verbose = BuildConfig.DEBUG,
            cacheEnabled = { shared.remoteConfig.config.value.features.playerCacheEnabled },
        )

        val silenceEdges = SilenceEdges(active = shared.settings.flow(AppSettings.playbackEngine).value == "sonora")
        val parametricEq = io.sonora.player.ParametricEqControl()
        var ytEngine: io.ymusic.player.YtEngine? = null
        var msePlayer: MsePlayer? = null
        val player = createPlayer(
            PlayerEngines(
                local = {
                    val context = LocalPlayerContext(this, videoContainer)
                    if (silenceEdges.active) createSonoraLocalPlayer(context, silenceEdges, parametricEq, streamCache, rootLogger) else createLocalPlayer(context)
                },
                youtube = {
                    MsePlayer.create(
                        client = shared.http.engine,
                        appVersion = BuildConfig.BASE_VERSION_CODE,
                        logger = rootLogger,
                        cacheStore = shared.cacheStore,
                        cookieJar = shared.cookies,
                        settings = shared.engineSettings,
                        remoteFeature = { shared.remoteConfig.awaitLoaded().features.getByKey(it) },
                        videoSurface = MseVideoSurface(),
                        main = shared.engines,
                        mediaProxy = mediaProxy,
                        playerJs = shared.playerJs,
                        onPlayerJsVersion = { version ->
                            shared.runningBundles.player = version
                            scope.launch { shared.settings.put(AppSettings.lastLoadedPlayerJsVer, version) }
                        },
                    ).also {
                        ytEngine = it
                        msePlayer = it
                        mseBridge.attach(it)
                    }
                },
            ),
        )
        mseBridge.videoShown = { showsYoutubeVideo(player) }

        // Offline downloads: SABR stack + on-device ffmpeg. Spec from MSE /player + decoded SABR URL.
        val downloadService = run {
            val ffmpegBin = File(applicationInfo.nativeLibraryDir, "libffmpeg.so")
                .takeIf { f -> f.exists() }?.absolutePath
            // Probes a finished download's metadata into its Library bucket (same path as the folder scan,
            // and it reads content:// via SAF); null without ffmpeg → a hand-built draft fallback.
            val downloadScanner = ffmpegBin?.let {
                MediaScanner.create(
                    shared.mediaStore,
                    SafDocumentsProvider(applicationContext),
                    FfmpegMetadataExtractor(FfmpegMetadataGetter(it, AndroidFfInputResolver(contentResolver))),
                )
            }
            val sabrClient = KmpHttpClient.create {
                interceptors += projectcommon.net.HostCredentials.interceptor
                interceptors += projectcommon.net.ByteRangeFragment.interceptor
                defaultExecuteTimeout = APP_HTTP_TIMEOUT
                logger = rootLogger.fork("kmphttp")
                cookieJar = shared.cookies
                defaultRedirectOptions = RedirectOptions(followRedirects = false, followSslRedirects = false)
            }
            val ytResolver = YtEngineSabrSpecResolver {
                withContext(Dispatchers.Main) { player.prepareYoutubeEngine() }
                ytEngine ?: error("youtube engine missing")
            }
            // Leftover scratch root of beta builds; best-effort, the OS may trim it anyway.
            File(cacheDir, "download-work").deleteRecursively()
            io.ymusic.download.DownloadService(
                store = io.ymusic.download.DownloadStore(walDriver(DownloadDatabase.Schema, applicationContext, "downloads.db", rootLogger), rootLogger),
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + uncaught("downloads")),
                now = { System.currentTimeMillis() },
                resolver = ytResolver,
                client = sabrClient,
                userAgent = YOUTUBE_USER_AGENT,
                ffmpeg = ffmpegBin?.let { bin -> io.ymusic.download.Ffmpeg(bin) },
                // Handles file:// (app dirs) via okio and user-picked SAF folders (content://) via SAF.
                // App data, not cacheDir (trimmed mid-download under storage pressure); no_backup keeps
                // multi-MB scratch out of Auto Backup's quota.
                storage = AndroidDownloadStorage(
                    applicationContext,
                    FileSystem.SYSTEM,
                    File(noBackupFilesDir, "download-work").absolutePath.toPath(),
                    rootLogger.fork("download-storage"),
                ),
                mediaCache = playerCache, // read-only (see YtStreamDownloader): reuse cached playback bytes
                // Own segment index for SABR resume (byte range per segment), separate from the player cache DB.
                segmentIndex = SqlDelightSegmentIndex(
                    walDriver(SegmentDatabase.Schema, applicationContext, "download_segments.db", rootLogger),
                    now = { System.currentTimeMillis() },
                ),
                // The user's chosen download location (SAF content:// or file://). The flow picks one before
                // enqueue, yet queued tasks have run with none set (YMUSIC-KMP-7R).
                downloadFolder = {
                    shared.settings.downloadLocationFolder()
                        ?: throw DownloadFolderAccessException("(none)", IllegalStateException("no download folder is set"))
                },
                onCompleted = { task, result ->
                    registerCompletedDownload(shared.mediaStore, shared.settings, downloadScanner, task, result)
                },
                logger = rootLogger,
                playerResponse = ytResolver::playerResponse,
                serverFiles = { songId -> ServerOffline.file(servers, sonoraCore.sources, songId) },
            )
        }

        val connect = androidConnect(this, shared.settings, rootLogger)
        installConnect(sonoraCore.features, sonoraCore.uiExtensions, connect, shared.settings, appScope, stayReachable = true)
        installTagReader(sonoraCore.features)
        appScope.launch {
            combine(startedActivities, player.status) { started, status -> started > 0 || status.playWhenReady }
                .distinctUntilChanged()
                .collect(connect::setActive)
        }
        appScope.launch {
            combine(shared.settings.flow(AppSettings.connectStayReachable), connect.enabled, connect.internet) { on, lan, net -> on && (lan || net) }
                .distinctUntilChanged()
                .collect { on ->
                    val intent = ConnectForegroundService.intent(this@YMusicApplication)
                    if (on) {
                        runCatching { ContextCompat.startForegroundService(this@YMusicApplication, intent) }
                            .onFailure { rootLogger.fork("stayReachable").log(Logger.Level.WARN, "foreground service refused", it) }
                    } else {
                        stopService(intent)
                    }
                }
        }
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName
        // Decided before the graph: a TV signs in through the phone (QR) rather than a WebView it cannot type into.
        AndroidInputMode.init(this)
        val television = AndroidInputMode.isTelevision
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
        projectcommon.net.NetworkMetering.metered = { connectivity?.isActiveNetworkMetered == true }
        bindHomeNetwork(connectivity)
        val tagEditor = File(applicationInfo.nativeLibraryDir, "libffmpeg.so").takeIf { it.exists() }?.absolutePath?.let { bin ->
            val metadata = FfmpegMetadataGetter(bin, AndroidFfInputResolver(contentResolver))
            TagEditor(
                ffmpeg = io.ymusic.download.Ffmpeg(bin),
                metadata = metadata,
                files = AndroidLocalMediaFiles(contentResolver),
                scanner = MediaScanner.create(shared.mediaStore, SafDocumentsProvider(applicationContext), FfmpegMetadataExtractor(metadata)),
                workDir = File(cacheDir, "tag-work").toOkioPath(),
            )
        }
        val localLibrary = LocalLibrary(
            shared.mediaStore,
            scanner = { libraryScanner(shared.mediaStore) },
            deleteFile = ::deleteLibraryFile,
            logger = rootLogger,
        )
        installLocalSource(sonoraCore.sources, localLibrary, shared.settings, appScope)
        installYouTubeSource(sonoraCore.sources, shared.engines, shared.settings, appScope, rootLogger)
        val playHistory = PlayHistoryStore(walDriver(PlayHistorySchema, this, "play-history.db", rootLogger))
        installPlaylists(
            sonoraCore.features,
            sonoraCore.sources,
            shared.settings,
            PlaylistDatabase(playHistory.sharedDriver, playHistory.sharedDispatcher),
            ::localArtUrl,
            rootLogger,
        )
        val graph = AppGraph(
            shared.engines,
            player,
            logger = rootLogger,
            playerCache = playerCache,
            core = sonoraCore,
            systemAudioEffects = true,
            audioFocusSetting = true,
            firstRunIntro = true,
            carBrowser = true,
            stats = shared.stats,
            updates = shared.updates,
            shareText = { text ->
                startShare(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text))
            },
            shareImage = { image ->
                val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    File(cacheDir, "shared").apply { mkdirs() }.resolve("sonora-overview.png").also { out ->
                        out.outputStream().use { image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.share", file)
                startShare(
                    Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .apply { clipData = android.content.ClipData.newRawUri(null, uri) },
                )
            },
            logStore = logStore,
            shareLog = {
                val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    File(cacheDir, "shared").apply { mkdirs() }.resolve("sonora-log.txt.gz")
                }
                logStore.exportGzip(okio.FileSystem.SYSTEM, file.absolutePath.toPath())
                val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.share", file)
                startShare(
                    Intent(Intent.ACTION_SEND).setType("application/gzip").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        .apply { clipData = android.content.ClipData.newRawUri(null, uri) },
                )
            },
            fileRenaming = AndroidFileRenaming(contentResolver),
            castPlatform = androidCastPlatform(this, rootLogger),
            api = shared.api,
            remoteConfig = shared.remoteConfig.config,
            playHistory = playHistory,
            scanLibraryFolder = { onProgress -> scanPickedFolder(localLibrary, onProgress) },
            libraryFolderPicker = { pickAndRegisterFolder(shared.mediaStore) },
            canWriteFolder = { uri ->
                val parsed = android.net.Uri.parse(uri)
                if (parsed.scheme == ContentResolver.SCHEME_FILE) {
                    File(checkNotNull(parsed.path) { "file uri without a path: $uri" }).canWrite()
                } else {
                    checkCallingOrSelfUriPermission(parsed, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED
                }
            },
            probeDownloadFolder = { uri -> probeDownloadFolder(android.net.Uri.parse(uri)) },
            pruneUngrantedFolders = { pruneUngrantedFolders(shared.mediaStore) },
            appVersion = listOfNotNull(versionName, android.os.Build.SUPPORTED_ABIS.firstOrNull()).joinToString(" · "),
            appVersionName = versionName,
            appVersionCode = BuildConfig.BASE_VERSION_CODE,
            runningBundles = shared.runningBundles,
            imageLoader = shared.imageLoader,
            settings = shared.settings,
            loginBrowser = { url, userAgent, state, onPageChanged, modifier ->
                AndroidLoginBrowser(url, userAgent, state, onPageChanged, modifier)
            },
            cookieSignIn = if (!television) {
                null
            } else {
                { onComplete, onBack ->
                    CookieSignInScreen(
                        api = shared.api,
                        importCookies = { shared.cookies.importSessionCookies(it) },
                        loginStatus = { shared.engines.ytLoginStatus() },
                        logger = rootLogger,
                        onComplete = onComplete,
                        onBack = onBack,
                    )
                }
            },
            exportSessionCookies = { shared.cookies.exportSessionCookies() },
            importSessionCookies = { list -> shared.cookies.importSessionCookies(list) },
            scanQrCode = { qrScanner?.invoke() },
            clearImageCaches = shared.clearImageCaches,
            measureStorage = {
                withContext(Dispatchers.IO) {
                    val roots = listOfNotNull(File(applicationInfo.dataDir), getExternalFilesDir(null)?.parentFile)
                    io.ymusic.ui.measureStorage(roots, rootLogger.fork("storage"))
                }
            },
            speechToText = if (speechRecognitionAvailable()) {
                {
                    val appLanguage = shared.settings.string(AppSettings.uiLanguage.key, "").value
                    speechInput?.listen(appLanguage) ?: emptyFlow()
                }
            } else {
                null
            },
            confirmDeviceOwner = { title, subtitle ->
                val fn = deviceOwnerAuth ?: error("no-lock")
                fn(title, subtitle)
            },
            downloads = downloadService,
            platformInfo = listOfNotNull("Android ${android.os.Build.VERSION.RELEASE}", android.os.Build.SUPPORTED_ABIS.firstOrNull()).joinToString(" · "),
            createDocument = { name, mimeType ->
                documentCreator?.invoke(name, mimeType)?.let { uri ->
                    withContext(Dispatchers.IO) {
                        contentResolver.openOutputStream(uri, "wt")?.sink() ?: error("no output stream for $uri")
                    }
                }
            },
            systemAccent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                { androidx.compose.ui.graphics.Color(getColor(android.R.color.system_accent1_500)) }
            } else {
                null
            },
            openDocument = { mimeTypes ->
                documentOpener?.invoke(mimeTypes)?.let { uri ->
                    withContext(Dispatchers.IO) {
                        contentResolver.openInputStream(uri)?.source() ?: error("no input stream for $uri")
                    }
                }
            },
            devicePlaylists = AndroidDevicePlaylists(this) { permission -> permissionRequester?.invoke(permission) ?: false },
        ) { modifier ->
            // The ONE shared videoContainer is hosted at two call sites (the docked preview and Now
            // Playing). They're logically exclusive, but across a transition frame Compose builds the
            // new host before disposing the old one — and Android's addView does NOT auto-detach
            // (unlike Swing/UIKit), so adding the container directly throws "child already has a
            // parent". So each AndroidView gets its own empty host and re-parents the shared container
            // into whichever is active, detaching from the previous parent first.
            val queue by player.queue.collectAsStateWithLifecycle()
            val config by player.config.collectAsStateWithLifecycle()
            val quality by player.videoQuality.collectAsStateWithLifecycle()
            val showMse = queue.currentItem is PlayableItem.YtMedia && showsVideo(config, quality)
            AndroidView(
                factory = { context -> FrameLayout(context) },
                modifier = modifier.fillMaxSize(),
                update = { host ->
                    if (videoContainer.parent !== host) {
                        (videoContainer.parent as? ViewGroup)?.removeView(videoContainer)
                        host.addView(videoContainer)
                        mseBridge.reattach(mseTexture)
                    }
                    mseTexture.visibility = if (showMse) View.VISIBLE else View.GONE
                    if (showMse) mseTexture.bringToFront()
                },
            )
        }
        appScope.launch { graph.episodes.downloaded.collect(shared.mediaStore::leaveOut) }
        appScope.launch { io.sonora.source.server.HomeNetwork.changes.drop(1).collect { shared.imageLoader.networkReturned() } }
        tagEditor?.let { editor ->
            installTags(graph.core.features, graph.core.uiExtensions, editor, graph.core.sources, graph.openDocument, appScope, rootLogger)
        }
        graph.core.features.install<io.sonora.core.spi.SonoraEngineFeature>(silenceEdges)
        if (silenceEdges.active) {
            graph.core.features.install<io.sonora.core.spi.StreamCacheFeature>(streamCache)
            io.sonora.feature.eq.installParametricEq(
                graph.core.features,
                graph.settings,
                appScope,
                io.sonora.player.audioOutputs(this),
                parametricEq::set,
                { parametricEq.crossfeed = it },
                FileSystem.SYSTEM,
                File(cacheDir, "autoeq").toOkioPath(),
                rootLogger,
            )
            val offloadLogger = rootLogger.fork("audio-offload")
            appScope.launch { io.sonora.player.offloadReports(this@YMusicApplication, silenceEdges).collect { offloadLogger.info(it) } }
            // Android does not list a car's projection among the outputs.
            appScope.launch {
                merge(io.sonora.player.audioOutputs(this@YMusicApplication), carConnected(this@YMusicApplication).filter { !it })
                    .collect { silenceEdges.outputChanged() }
            }
        }
        File(applicationInfo.nativeLibraryDir, "libffmpeg.so").takeIf { it.exists() }?.let { bin ->
            installWaveforms(
                graph.core.features,
                graph.settings,
                bin.absolutePath,
                AndroidFfInputResolver(contentResolver),
                FileSystem.SYSTEM,
                File(filesDir, "waveforms").toOkioPath(),
                rootLogger,
            )
        }
        return graph
    }

    /** Whether the document at [uri] is still there. A vanished file, or one under a vanished folder, comes
     *  back as FileNotFoundException / IllegalArgumentException("Missing file for …") / IllegalStateException
     *  ("File has no filepath"), zero rows, or a null cursor (DocumentsProvider.query swallows its
     *  FileNotFoundException) — but null also means the provider is unreachable, which proves nothing. A
     *  document we may no longer read (SecurityException) counts as gone too: its row is cleared either way. */
    private fun documentExists(uri: android.net.Uri): Boolean = try {
        contentResolver.query(uri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.count > 0 }
            ?: (contentResolver.acquireUnstableContentProviderClient(uri)?.also { it.close() } == null)
    } catch (e: java.io.FileNotFoundException) {
        false
    } catch (e: IllegalArgumentException) {
        false
    } catch (e: IllegalStateException) {
        false
    } catch (e: SecurityException) {
        false
    }

    /** Creates, writes and deletes a scratch file in [folder] — the steps a finished download takes. */
    private suspend fun probeDownloadFolder(folder: android.net.Uri): FolderWriteProblem? = withContext(Dispatchers.IO) {
        val log = rootLogger.fork("download-folder-probe", mapOf("folder" to folder.toString()))
        if (folder.scheme == ContentResolver.SCHEME_FILE) {
            return@withContext probeFileFolder(File(checkNotNull(folder.path) { "file uri without a path: $folder" }), log)
        }
        if (checkCallingOrSelfUriPermission(folder, Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            val persisted = contentResolver.persistedUriPermissions.firstOrNull { it.uri == folder }
            log.log(
                Logger.Level.WARN,
                "no write grant (persisted read=${persisted?.isReadPermission} write=${persisted?.isWritePermission})",
            )
            return@withContext FolderWriteProblem.NoPermission
        }
        val parent = if (android.provider.DocumentsContract.isDocumentUri(this@YMusicApplication, folder)) {
            folder
        } else {
            android.provider.DocumentsContract.buildDocumentUriUsingTree(folder, android.provider.DocumentsContract.getTreeDocumentId(folder))
        }
        val probe = try {
            android.provider.DocumentsContract.createDocument(contentResolver, parent, "application/octet-stream", ".ymusic-write-test")
        } catch (e: SecurityException) {
            log.log(Logger.Level.WARN, "test file refused", e)
            return@withContext FolderWriteProblem.NoPermission
        } catch (e: java.io.FileNotFoundException) {
            log.log(Logger.Level.WARN, "folder gone", e)
            return@withContext FolderWriteProblem.Missing
        } catch (e: Exception) {
            log.log(Logger.Level.WARN, "test file not created", e)
            return@withContext FolderWriteProblem.CannotCreateFiles
        } ?: return@withContext FolderWriteProblem.CannotCreateFiles
        try {
            contentResolver.openOutputStream(probe)?.use { it.write(0) } ?: return@withContext FolderWriteProblem.CannotCreateFiles
            null
        } catch (e: SecurityException) {
            log.log(Logger.Level.WARN, "test file not writable", e)
            FolderWriteProblem.NoPermission
        } catch (e: Exception) {
            log.log(Logger.Level.WARN, "test file not writable", e)
            FolderWriteProblem.CannotCreateFiles
        } finally {
            try {
                android.provider.DocumentsContract.deleteDocument(contentResolver, probe)
            } catch (e: Exception) {
                log.log(Logger.Level.WARN, "test file left behind", e)
            }
        }
    }

    @WorkerThread
    private fun probeFileFolder(folder: File, log: Logger): FolderWriteProblem? {
        if (!folder.isDirectory) return FolderWriteProblem.Missing
        // Named as audio: on scoped storage the folder decides which file types it accepts.
        val probe = File(folder, ".ymusic-write-test.m4a")
        return try {
            java.io.FileOutputStream(probe).use { it.write(0) }
            null
        } catch (e: java.io.IOException) {
            log.log(Logger.Level.WARN, "test file not writable", e)
            val errno = (e.cause as? android.system.ErrnoException)?.errno
            if (errno == OsConstants.EACCES || errno == OsConstants.EPERM || errno == OsConstants.EROFS) {
                FolderWriteProblem.NoPermission
            } else {
                FolderWriteProblem.CannotCreateFiles
            }
        } finally {
            if (probe.exists() && !probe.delete()) log.log(Logger.Level.WARN, "test file left behind")
        }
    }

    /** SAF folder pick + full scan into the library; returns how it ended, or null when canceled. */
    private suspend fun scanPickedFolder(library: LocalLibrary, onProgress: (Int) -> Unit): ScanResult? {
        val treeUri = folderPicker?.invoke(false) ?: return null
        return library.scan(listOf(treeUri), onProgress).toScanResult()
    }

    /** Pick a folder and register it as a Library bucket (no media scan — works even when empty),
     *  returning its uri. Used to choose a download location. */
    private suspend fun pickAndRegisterFolder(store: BetterMediaStore): String? {
        val treeUri = folderPicker?.invoke(true) ?: return null
        return registerFolder(store, treeUri)
    }

    /** Applies a picked folder whose caller died with the old process: see [AppGraph.adoptPickedFolder]. */
    fun adoptFolderPick(treeUri: android.net.Uri, writable: Boolean) {
        appScope.launch {
            val graph = graphAsync().await()
            val uri = Uri.parse(treeUri.toString())
            if (writable) {
                val store = graph.mediaStore ?: return@launch
                val registered = registerFolder(store, uri) ?: return@launch
                graph.adoptPickedFolder(registered, asDownloadLocation = true)
            } else {
                graph.adoptPickedFolder(uri.toString(), asDownloadLocation = false)
            }
        }
    }

    /** Registers [treeUri] as a Library bucket (no scan), returning its uri; null when it doesn't read as a folder. */
    private suspend fun registerFolder(store: BetterMediaStore, treeUri: Uri): String? {
        val folder = SafDocumentsProvider(applicationContext).queryDocument(treeUri) as? DocumentInfo.Folder ?: return null
        store.upsertBucket(BucketDraft(uri = folder.uri, name = folder.name))
        return folder.uri.toString()
    }

    /** Soft-deletes each Library root whose SAF tree grant is gone (revoked, or restored from a backup made on
     *  another install); picking the folder again re-grants it and the scan revives its rows. */
    private suspend fun pruneUngrantedFolders(store: BetterMediaStore) {
        val ungranted = withContext(Dispatchers.IO) {
            store.childBuckets(null).filter { bucket ->
                val uri = android.net.Uri.parse(bucket.uri.toString())
                uri.scheme == "content" &&
                    checkCallingOrSelfUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED
            }
        }
        for (bucket in ungranted) {
            rootLogger.fork("library-grants", mapOf("bucket" to bucket.uri.toString()))
                .log(Logger.Level.WARN, "folder grant lost; soft-deleting its library rows")
            store.deleteBucket(bucket.id)
        }
    }

    /** The SAF scanner over the bundled ffmpeg (content:// proxied over ymix). */
    private fun libraryScanner(store: BetterMediaStore): MediaScanner {
        val ffmpeg = File(applicationInfo.nativeLibraryDir, "libffmpeg.so").absolutePath
        return MediaScanner.create(
            store,
            SafDocumentsProvider(applicationContext),
            FfmpegMetadataExtractor(FfmpegMetadataGetter(ffmpeg, AndroidFfInputResolver(contentResolver))),
        )
    }

    /** Deletes a library item's file: a plain file, or a document through the folder's SAF grant. */
    private suspend fun deleteLibraryFile(item: MediaStoreItem) {
        withContext(Dispatchers.IO) {
            val uri = android.net.Uri.parse(item.uri.toString())
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val file = File(checkNotNull(uri.path) { "file uri without a path: $uri" })
                if (!file.delete() && file.exists()) throw TechnicalException("E50009", "could not delete $file")
                return@withContext
            }
            // Rides the persisted tree permission from the folder pick. A file that is already gone
            // (or whose folder is) needs no delete: the caller still clears its library row.
            if (!documentExists(uri)) return@withContext
            var refusal: IllegalStateException? = null
            val deleted = try {
                android.provider.DocumentsContract.deleteDocument(contentResolver, uri)
            } catch (e: java.io.FileNotFoundException) {
                true
            } catch (e: IllegalArgumentException) {
                if (documentExists(uri)) throw e
                true
            } catch (e: IllegalStateException) {
                // The provider's own "Failed to delete" (read-only storage, a file it can't remove).
                refusal = e
                false
            }
            // Before Android 10 deleteDocument swallows the provider's exception into false.
            if (!deleted && documentExists(uri)) {
                throw TechnicalException("E50007", "the document provider refused the delete", cause = refusal)
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val loader = builtImageLoader ?: return
        when {
            // In the background LRU list — decoded thumbnails are pure regenerable weight, drop all.
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> loader.trimMemoryCache(0f)
            // Running but memory is tight (or UI just hidden) — keep the hot half.
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> loader.trimMemoryCache(0.5f)
        }
    }
}

/**
 * Hands the TextureView window to [MsePlayer]. MiniPlayer ↔ Now Playing re-parents the same
 * TextureView; releasing the SurfaceTexture there tears MediaCodec and glitches audio. Keep the
 * producer and restore it after re-attach (`setSurfaceTexture`); only bind MediaCodec once.
 */
private fun showsYoutubeVideo(player: Player): Boolean =
    player.queue.value.currentItem is PlayableItem.YtMedia && showsVideo(player.config.value, player.videoQuality.value)

private class MseSurfaceBridge(private val textureView: TextureView, private val log: Logger) {
    private var player: MsePlayer? = null
    var videoShown: () -> Boolean = { false }
    private var pending: Surface? = null
    private var texture: SurfaceTexture? = null
    private var frames = 0L
    private var watchedFrames = 0L
    private var stalledSinceMs = 0L

    /* Pairs with native "mse-v stats": decoder frames rising while this sees none = a stale consumer. */
    private val watchdog = object : Runnable {
        override fun run() {
            checkFrames()
            textureView.postDelayed(this, WATCH_MS)
        }
    }

    fun attach(p: MsePlayer) {
        player = p
        pending?.let { p.setVideoSurface(MseVideoSurface(it)) }
        textureView.post {
            reportViewport(textureView.width, textureView.height)
            textureView.removeCallbacks(watchdog)
            textureView.postDelayed(watchdog, WATCH_MS)
        }
    }

    fun reattach(tv: TextureView) {
        val st = texture ?: return
        if (tv.surfaceTexture === st) return
        runCatching { tv.setSurfaceTexture(st) }
    }

    /** The video hole in CSS pixels at the device density, which player.js reports after the BotGuard snapshot. */
    private fun reportViewport(width: Int, height: Int) {
        val density = textureView.resources.displayMetrics.density
        if (width <= 0 || height <= 0 || density <= 0f) return
        player?.setViewport((width / density).roundToInt(), (height / density).roundToInt())
    }

    private fun checkFrames() {
        val status = player?.status?.value ?: return
        val prepared = status.state as? PlaybackState.Prepared
        val expectFrames = videoShown() && prepared != null &&
            prepared.playWhenReady && !prepared.buffering && !prepared.ended &&
            textureView.isShown && textureView.windowVisibility == View.VISIBLE
        val delta = frames - watchedFrames
        watchedFrames = frames
        val now = SystemClock.uptimeMillis()
        if (expectFrames && delta == 0L) {
            if (stalledSinceMs != 0L) return
            stalledSinceMs = now - WATCH_MS
            log.log(
                Logger.Level.INFO,
                "no frames for ${WATCH_MS}ms while playing: attached=${textureView.isAttachedToWindow} " +
                    "available=${textureView.isAvailable} ownTexture=${textureView.surfaceTexture === texture} " +
                    "view=${textureView.width}x${textureView.height} video=${status.videoSize}",
            )
        } else if (delta > 0L && stalledSinceMs != 0L) {
            log.log(Logger.Level.INFO, "frames resumed after ${now - stalledSinceMs}ms")
            stalledSinceMs = 0L
        } else if (!expectFrames) {
            stalledSinceMs = 0L
        }
    }

    val listener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
            reportViewport(w, h)
            if (texture == null) {
                texture = st
                pending = Surface(st)
                player?.setVideoSurface(MseVideoSurface(pending))
                return
            }
            if (st !== texture) {
                log.log(Logger.Level.INFO, "new SurfaceTexture on reattach; restoring the bound one")
                texture?.let { kept -> runCatching { textureView.setSurfaceTexture(kept) } }
            }
        }

        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = reportViewport(w, h)

        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            /* false = we own the SurfaceTexture; MediaCodec stays bound across reparent. */
            return false
        }

        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
            frames++
        }
    }

    private companion object {
        const val WATCH_MS = 2000L
    }
}
