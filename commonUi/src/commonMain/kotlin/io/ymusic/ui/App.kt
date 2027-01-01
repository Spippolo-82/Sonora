package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.ShowcaseFactKind
import io.sonora.core.design.SonoraTheme
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.ui.content.ContentType
import io.sonora.ui.content.ContentTypeBarInline
import io.sonora.ui.content.ContentTypePages
import io.sonora.ui.content.LAYOUT_BY_CONTENT
import io.sonora.ui.content.forType
import io.sonora.ui.home.homeBlockOffer
import io.sonora.ui.library.LocalCanonicalOpener
import io.sonora.ui.log.AppLogPage
import io.sonora.ui.log.LocalAppLogOpener
import io.sonora.ui.navigation.AppLayer
import io.sonora.ui.navigation.GoToHandler
import io.sonora.ui.navigation.LayerActions
import io.sonora.ui.navigation.LayerScreen
import io.sonora.ui.navigation.LegacyRouteBridge
import io.sonora.ui.navigation.SonoraNavigator
import io.sonora.ui.nowplaying.pageOfTrack
import io.sonora.ui.search.SearchFanOut
import io.sonora.ui.search.SearchState
import io.sonora.ui.search.UnifiedSearchScreen
import io.sonora.ui.search.mergeLegacyHistory
import io.sonora.ui.server.LocalSourcesOpener
import io.sonora.ui.settings.CheckUpdateSheet
import io.sonora.ui.settings.UpdateSheet
import io.sonora.ui.shell.ShellSourceRoutes
import io.sonora.ui.shell.drawerSources
import io.sonora.ui.shell.rememberCanonicalOpener
import io.sonora.ui.shell.shellLibrarySources
import io.sonora.ui.shell.shellSearchSources
import io.sonora.ui.shell.shellServer
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.sources.isOtherSourceKey
import io.sonora.ui.sources.rememberOtherSources
import io.sonora.ui.widgets.AppPages
import io.sonora.ui.widgets.AppWidgets
import io.sonora.ui.widgets.LocalPlayingItem
import io.sonora.ui.widgets.appColors
import io.ymusic.download.DownloadFormat
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.YtLinkTarget
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractMusicCharts
import io.ymusic.dynamicengine.yt.extractMusicExplore
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.extractMusicNewReleases
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.dynamicengine.yt.extractTrendingMusicFeed
import io.ymusic.dynamicengine.yt.getRecommendedFeed
import io.ymusic.player.PlayableItem
import io.ymusic.player.isEnded
import io.ymusic.player.isPlaying
import io.ymusic.player.showsVideo
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.captcha_verify
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.coming_soon
import io.ymusic.ui.resources.dialog_undo
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.discover_no_anonymous_home
import io.ymusic.ui.resources.discover_no_recommendations
import io.ymusic.ui.resources.discover_no_top_tracks
import io.ymusic.ui.resources.discover_no_trending
import io.ymusic.ui.resources.downloads_now
import io.ymusic.ui.resources.downloads_starts_on_wifi
import io.ymusic.ui.resources.link_open_failed
import io.ymusic.ui.resources.link_queued_last
import io.ymusic.ui.resources.link_queued_next
import io.ymusic.ui.resources.link_unsupported
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_song_not_found
import io.ymusic.ui.resources.search_everywhere_hint
import io.ymusic.ui.resources.search_videos
import io.ymusic.ui.resources.section_connect
import io.ymusic.ui.resources.section_discover
import io.ymusic.ui.resources.section_downloads
import io.ymusic.ui.resources.section_library
import io.ymusic.ui.resources.section_listening_overview
import io.ymusic.ui.resources.section_play_again
import io.ymusic.ui.resources.section_podcasts
import io.ymusic.ui.resources.section_report_problem
import io.ymusic.ui.resources.section_server
import io.ymusic.ui.resources.section_settings
import io.ymusic.ui.resources.section_sources
import io.ymusic.ui.resources.section_telegram
import io.ymusic.ui.resources.settings_search_hint
import io.ymusic.ui.resources.shell_more
import io.ymusic.ui.resources.shell_tab_home
import io.ymusic.ui.resources.shell_tab_library
import io.ymusic.ui.resources.shell_tab_search
import io.ymusic.ui.resources.signin_button
import io.ymusic.ui.resources.tab_account_library
import io.ymusic.ui.resources.tab_music
import io.ymusic.ui.resources.tab_recommended
import io.ymusic.ui.resources.tab_top_tracks
import io.ymusic.ui.resources.yt_playlist_sign_in
import io.ymusic.ui.resources.ytmusic_explore_empty
import io.ymusic.ui.resources.ytmusic_home_empty
import io.ymusic.ui.resources.ytmusic_tab_charts
import io.ymusic.ui.resources.ytmusic_tab_explore
import io.ymusic.ui.resources.ytmusic_tab_new_releases
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** App-level sections — the drawer's three groups (design/final/drawer.html). */
/** [id] is persisted (the section a restart resumes): stable, never reused, independent of entry order. */
/** [key] is what a restart resumes by: fixed, shared with the Rust app, never renamed. */
enum class AppSection(val key: String, val label: StringResource, val icon: ImageVector, val group: Int) {
    Discover("discover", Res.string.section_discover, Symbols.Outlined.OndemandVideo, 0),

    /** The YouTube source's Library: the account's playlists, likes and history. */
    YtLibrary("yt_library", Res.string.tab_account_library, Symbols.Outlined.VideoLibrary, 0),
    Library("library", Res.string.section_library, Symbols.Outlined.LibraryMusic, 0),

    /** The local source's Home; only the source's Home tab opens it, so no list shows it. */
    LocalHome("local_home", Res.string.shell_tab_home, Symbols.Outlined.Home, 0),
    // "navidrome": the key a restart resumes from, saved before the section took every server kind.
    Server("navidrome", Res.string.section_server, Symbols.Outlined.CloudQueue, 0),
    Podcasts("podcasts", Res.string.section_podcasts, Symbols.Outlined.Podcasts, 0),
    Connect("connect", Res.string.section_connect, Symbols.Outlined.Devices, 0),
    PlayAgain("play_again", Res.string.section_play_again, Symbols.Outlined.History, 1),
    ListeningOverview("listening_overview", Res.string.section_listening_overview, Symbols.Outlined.Equalizer, 1),
    Downloads("downloads", Res.string.section_downloads, Symbols.Outlined.FileDownload, 1),
    Settings("settings", Res.string.section_settings, Symbols.Outlined.Settings, 1),

    /** Every source and account; the menu's sources block and Settings open it, so no list shows it. */
    Sources("sources", Res.string.section_sources, Symbols.Default.Tune, 1),
    Telegram("telegram", Res.string.section_telegram, TelegramIcon, 2),
    Feedback("feedback", Res.string.section_report_problem, Symbols.AutoMirrored.Outlined.Chat, 2),

    /** The phone's More tab: the list of every section a source's pages don't open. */
    More("more", Res.string.shell_more, Symbols.Outlined.MoreHoriz, 3),

    /** Search across every active source; only the Search tab opens it. */
    Search("search", Res.string.shell_tab_search, Symbols.Outlined.Search, 3),

    /** The Home of every active source at once; only the Home tab and the All chip open it. */
    MergedHome("home_all", Res.string.shell_tab_home, Symbols.Outlined.Home, 3),

    /** The Library of every active source at once; only the Library tab opens it. */
    MergedLibrary("library_all", Res.string.shell_tab_library, Symbols.Outlined.LibraryMusic, 3),
}

/** Switch the top-level section from within a screen (e.g. Downloads → "Reveal in Library"); no-op
 *  outside the app shell. */
val LocalNavigateToSection = androidx.compose.runtime.compositionLocalOf<(AppSection) -> Unit> { {} }

/** A pending "open this folder in the Library" request (a bucket id), stashed by one screen and
 *  consumed by the Library once it composes — so Downloads' "Reveal in Library" lands on the file's
 *  actual folder, not wherever the Library was left. Null host outside the shell. */
val LocalLibraryFolderReveal =
    androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.MutableState<Long?>?> { null }

/**
 * The app root: drawer navigation + the persistent mini-player + the Now Playing overlay. The shell
 * calls this with a ready [AppGraph] (engines started, player built, surface injected).
 *
 * The UI-language setting is applied here: the default locale is overridden and the whole tree is
 * rebuilt under `key(tag)` so every `stringResource` re-resolves, with the layout direction derived
 * from the effective locale (RTL scripts flip the UI). [section] lives above the `key` so a
 * language switch doesn't navigate away from Settings.
 */
@Composable
fun App(graph: AppGraph) {
    App(graph, rememberStartSection(graph))
}

private val QueueActions = setOf(LinkAction.QUEUE_NEXT, LinkAction.QUEUE_LAST)

private val DownloadActions = setOf(LinkAction.DOWNLOAD, LinkAction.DOWNLOAD_M4A, LinkAction.DOWNLOAD_MP3)

/** The section state a shell hands to [App]: a fresh start opens on Home, which [App] picks once it knows the sources. */
@Composable
fun rememberStartSection(graph: AppGraph): androidx.compose.runtime.MutableState<AppSection> = rememberSaveable {
    mutableStateOf(AppSection.MergedHome)
}

/** [sectionState] hoisted for tests and for shells that deep-link from platform surfaces (a
 *  download notification tap lands on Downloads): flipping it is exactly what a drawer selection
 *  does (on touch platforms the drawer edge-swipes open over ANY screen, which a headless jvm rig
 *  can't drive). */
@Composable
fun App(
    graph: AppGraph,
    sectionState: androidx.compose.runtime.MutableState<AppSection>,
) {
    val tag by graph.uiLanguage.collectAsStateWithLifecycle()
    val palette = appPalette(graph)
    var section by sectionState
    key(tag) {
        val direction = if (isRtlLanguage(Locale.current.language)) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            YMusicTheme(palette) {
                val platformUriHandler = LocalUriHandler.current
                val uriHandler = remember(platformUriHandler) { SafeUriHandler(platformUriHandler, graph.logger?.fork("uri-handler")) }
                val swipeRight by remember(graph) { graph.settings.flow(AppSettings.swipeRight) }.collectAsStateWithLifecycle()
                val swipeLeft by remember(graph) { graph.settings.flow(AppSettings.swipeLeft) }.collectAsStateWithLifecycle()
                val playingItem by remember(graph) { graph.player.queue.map { it.currentItem }.distinctUntilChanged() }.collectAsStateWithLifecycle(null)
                val queueSwipeRight by remember(graph) { graph.settings.flow(AppSettings.queueSwipeRight) }.collectAsStateWithLifecycle()
                val queueSwipeLeft by remember(graph) { graph.settings.flow(AppSettings.queueSwipeLeft) }.collectAsStateWithLifecycle()
                val seekStyle by remember(graph) { graph.settings.flow(AppSettings.playerSeekStyle) }.collectAsStateWithLifecycle()
                val songMenu by remember(graph) { graph.settings.flow(AppSettings.songMenu) }.collectAsStateWithLifecycle()
                val videoMenu by remember(graph) { graph.settings.flow(AppSettings.videoMenu) }.collectAsStateWithLifecycle()
                val syncMode by remember(graph) { graph.settings.flow(AppSettings.syncMode) }.collectAsStateWithLifecycle()
                val syncLast by remember(graph) { graph.settings.flow(AppSettings.syncLast) }.collectAsStateWithLifecycle()
                CompositionLocalProvider(
                    LocalPlayback provides graph.playback,
                    LocalSongMenu provides remember(songMenu) { arrangeToggled(songMenu, SongMenuActions) { it.key } },
                    LocalVideoMenu provides remember(videoMenu) { arrangeToggled(videoMenu, VideoMenuAction.entries) { it.key } },
                    LocalSeekStyle provides SeekStyle.of(seekStyle),
                    io.sonora.ui.nowplaying.LocalWaveforms provides remember(graph) { io.sonora.ui.nowplaying.waveformsOf(graph) },
                    LocalSwipeSetting provides SwipeSetting(SwipeAction.of(swipeRight), SwipeAction.of(swipeLeft)),
                    LocalPlayingItem provides playingItem,
                    LocalQueueSwipeSetting provides SwipeSetting(SwipeAction.of(queueSwipeRight), SwipeAction.of(queueSwipeLeft)),
                    LocalImageLoader provides graph.imageLoader,
                    LocalRefreshRequests provides graph.refreshRequests,
                    LocalSyncPolicy provides remember(syncMode, syncLast) { SyncPolicy(SyncMode.of(syncMode), syncLast.toLongOrNull()) },
                    LocalUriHandler provides uriHandler,
                ) {
                    SonoraTheme(graph.core.uiExtensions, colors = appColors(), widgets = AppWidgets, pages = AppPages) {
                        AppRoot(graph, section, uriFailures = uriHandler.failures, onSectionChange = { section = it })
                    }
                }
            }
        }
    }
}

/** App-wide reload requests (desktop F5/Cmd+R) — the composed feed surface collects and refetches.
 *  Null outside the app shell. */
internal val LocalRefreshRequests = compositionLocalOf<kotlinx.coroutines.flow.Flow<Boolean>?> { null }

/** Show a transient message in the app's snackbar. No-op outside the app shell (tests, standalone). */
internal val LocalSnackbar = compositionLocalOf<(String) -> Unit> { {} }

/** Shows a message with an Undo action that runs the given block. No-op outside the app shell. */
internal val LocalUndoSnackbar = compositionLocalOf<(String, () -> Unit) -> Unit> { { _, _ -> } }

/** The action that clears YouTube's "captcha" bot challenge: [label] names it, [resolve] runs it and
 *  calls its `retry` once the session is refreshed. */
internal class CaptchaResolver(val label: StringResource, val resolve: (retry: () -> Unit) -> Unit)

/** Null outside the app shell: a captcha error then shows its message with no action. */
internal val LocalCaptchaResolver = compositionLocalOf<CaptchaResolver?> { null }

/** Opens the YouTube sign-in; [signIn]'s `onSignedIn` runs once the gate passed and the session is
 *  re-scraped, never when the user backs out of the browser. */
internal class SignInResolver(val signedIn: Boolean, val signIn: (onSignedIn: () -> Unit) -> Unit)

/** Null outside the app shell: a sign-in-required failure then offers no sign-in action. */
internal val LocalSignInResolver = compositionLocalOf<SignInResolver?> { null }

internal val LocalMiniPlayerInset = io.sonora.core.design.LocalMiniPlayerInset

/** Tells the player whether the picture is on screen. */
@Composable
private fun PictureHidden(graph: AppGraph, hidden: Boolean) {
    SideEffect { graph.pip.pictureHidden.value = hidden }
}

@Composable
private fun AppRoot(
    graph: AppGraph,
    section: AppSection,
    uriFailures: Flow<String>,
    onSectionChange: (AppSection) -> Unit,
) {
    // Set here, not by the branches below: one branch handing over to the other must not flash a hidden picture.
    DisposableEffect(graph) {
        onDispose { graph.pip.pictureHidden.value = true }
    }
    run {
        val scope = rememberCoroutineScope()
        val coordinator = graph.playback
        val inPip by graph.pip.inPip.collectAsStateWithLifecycle()
        if (inPip) {
            val pipStatus by graph.player.status.collectAsStateWithLifecycle()
            KeepScreenOn(pipStatus.state.isPlaying() && !pipStatus.state.isEnded() && !showsAudioOnly(graph.player))
            PictureHidden(graph, hidden = false)
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                VideoHole(graph.player, graph.playerSurface, Modifier.fillMaxSize())
            }
            return@run
        }
        // A folder-reveal target (bucket id) set by Downloads' "Reveal in Library" and consumed by the
        // Library once it composes. Lives here so it survives the section switch.
        val libraryReveal = remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
        val libraryGroupReveal = remember { androidx.compose.runtime.mutableStateOf<LibraryGroupReveal?>(null) }
        val libraryPlaylistReveal = remember { androidx.compose.runtime.mutableStateOf<Pair<Long, String>?>(null) }
        val serverPlaylists = remember(graph) { io.ymusic.ui.server.ServerPlaylists(graph.logger?.fork("server-playlists")) }
        // Signed-in state, derived from the engine's cookie gate. Bumps loginEpoch on sign-in/out.
        val accountController = graph.account
        val signedIn by accountController.signedIn.collectAsStateWithLifecycle()
        val account by accountController.account.collectAsStateWithLifecycle()
        val profileReady by accountController.profileReady.collectAsStateWithLifecycle()
        val loginEpoch by accountController.loginEpoch.collectAsStateWithLifecycle()
        // The phone shell: a bottom bar over the picked source's pages.
        val serverAccountFlow = remember(graph) { graph.servers.accountFlow() }
        val serverAccount by serverAccountFlow.collectAsStateWithLifecycle(graph.servers.account())
        val serversFlow = remember(graph) { graph.servers.accountsFlow() }
        val servers by serversFlow.collectAsStateWithLifecycle(graph.servers.accounts())
        var reportingProblem by rememberSaveable { mutableStateOf(false) }
        var readingLog by rememberSaveable { mutableStateOf(false) }
        val openAppLog: (() -> Unit)? = if (graph.logStore != null) ({ readingLog = true }) else null
        var searchingSettings by rememberSaveable { mutableStateOf(false) }
        var settingsHighlight by remember { mutableStateOf<io.sonora.core.design.SettingsHighlight?>(null) }
        val settingsRequest = remember { mutableStateOf<io.sonora.ui.settings.search.SettingsTarget?>(null) }
        var touring by rememberSaveable { mutableStateOf(graph.firstRunIntro && io.sonora.ui.intro.introPending(graph.settings)) }
        LaunchedEffect(graph) { if (graph.firstRunIntro) io.sonora.ui.intro.recordIntroDecision(graph.settings) }
        val openIntro: () -> Unit = { touring = true }
        val closeIntro: () -> Unit = {
            touring = false
            scope.launch { io.sonora.ui.intro.finishIntro(graph.settings) }
        }
        LaunchedEffect(graph) { graph.servers.migrate() }
        val sourceKey by remember(graph) { graph.settings.flow(AppSettings.source) }.collectAsStateWithLifecycle()
        val podcasts by remember(graph) { graph.core.features.observe<PodcastFeature>() }.collectAsStateWithLifecycle(graph.core.features.get<PodcastFeature>())
        val libraryTabs by graph.core.uiExtensions.collectSlots<LibraryTabSlot>()
        val podcastsTab = libraryTabs.firstOrNull { it.id == PODCASTS_TAB }?.takeIf { podcasts != null }
        val source = AppSource.of(sourceKey)
            ?.takeIf { it != AppSource.Local || graph.mediaStore != null }
            ?.takeIf { it != AppSource.Podcasts || podcastsTab != null }
            ?: if (serverAccount != null) AppSource.Server else AppSource.YouTube
        var serverPage by rememberSaveable { mutableStateOf(ServerPage.Home) }
        var podcastPage by rememberSaveable { mutableStateOf(LibraryPage.Home) }
        var pickingSource by remember { mutableStateOf(false) }
        var pendingSearch by remember { mutableStateOf(false) }
        // App-level so a scan started in Library keeps running (and still notifies) across sections.
        val scanController = graph.scans
        val drawer = rememberDrawerState(DrawerValue.Closed)
        var railToggled by rememberSaveable {
            mutableStateOf(graph.settings.flow(AppSettings.railExpanded).value.toBooleanStrictOrNull())
        }
        var usesRail by remember { mutableStateOf(false) }
        // Held above the shell: a TV drops the shell under Now Playing, and Back must find the rail as it was left.
        val tvRailFocused = remember { mutableStateOf(false) }
        val discoverTabs = remember(graph) { discoverTabsFor(graph) }
        var discoverTab by rememberSaveable {
            val saved = graph.settings.flow(AppSettings.lastDiscoverTab).value
            // Trending music on a fresh install — Home stays empty until YouTube has watch history.
            mutableStateOf(discoverTabs.firstOrNull { it.key == saved } ?: DiscoverTab.Music)
        }
        LaunchedEffect(discoverTab) { graph.settings.put(AppSettings.lastDiscoverTab, discoverTab.key) }
        val nowPlayingOpen by graph.pip.nowPlayingOpen.collectAsStateWithLifecycle()
        var nowPlayingPeeking by remember { mutableStateOf(false) }
        val snackbarHostState = remember { SnackbarHostState() }
        // Snackbars sit above the mini player, which is drawn deep in the shell.
        var miniHeightPx by remember { mutableIntStateOf(0) }
        val showSnackbar: (String) -> Unit = { message ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }
        val waitsForWifi = stringResource(Res.string.downloads_starts_on_wifi)
        val downloadNow = stringResource(Res.string.downloads_now)
        LaunchedEffect(graph) {
            val wifiOnly = graph.wifiOnlyDownloads ?: return@LaunchedEffect
            wifiOnly.heldBack.collect {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(waitsForWifi, actionLabel = downloadNow, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) wifiOnly.downloadNow()
            }
        }
        val undoLabel = stringResource(Res.string.dialog_undo)
        val showUndoSnackbar: (String, () -> Unit) -> Unit = { message, undo ->
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) undo()
            }
        }
        val favoriteBadge by remember(graph) { graph.settings.flow(AppSettings.coverFavoriteBadge) }.collectAsStateWithLifecycle()
        val ratingStars by remember(graph) { graph.settings.flow(AppSettings.coverRatingStars) }.collectAsStateWithLifecycle()
        val coverBadges = remember(favoriteBadge, ratingStars) { CoverBadges(favoriteBadge, ratingStars) }
        val shelfLog = remember(graph) { graph.logger?.fork("shelves") }
        io.ymusic.ui.cast.CastFailureReporter(coordinator, showSnackbar)
        DisposableEffect(snackbarHostState) {
            GlobalShortcutActions.showMessage = showSnackbar
            onDispose { GlobalShortcutActions.showMessage = {} }
        }
        LaunchedEffect(uriFailures) {
            uriFailures.collect { uri -> showSnackbar(getString(Res.string.link_open_failed, uri)) }
        }
        // Download entry points (any video menu, Now Playing) set these; the hosts below show the options
        // dialog / run a Quick download. Hoisted to the root so Now Playing — drawn over the shell — has
        // them too. Null launcher when there is no download service.
        var pendingDownload by remember { mutableStateOf<io.ymusic.dynamicengine.yt.YtFeedItem?>(null) }
        var pendingQuickDownload by remember { mutableStateOf<io.ymusic.dynamicengine.yt.YtFeedItem?>(null) }
        // A shared link's "M4A/MP3 download": a Quick download in that format.
        var pendingFormatDownload by remember { mutableStateOf<Pair<io.ymusic.dynamicengine.yt.YtFeedItem, DownloadFormat>?>(null) }
        val downloadLauncher = remember(graph) {
            graph.downloads?.let {
                object : DownloadLauncher {
                    override fun launch(video: io.ymusic.dynamicengine.yt.YtFeedItem) {
                        pendingDownload = video
                    }

                    override val quickPreset = graph.quickDownload

                    override fun quickLaunch(video: io.ymusic.dynamicengine.yt.YtFeedItem) {
                        pendingQuickDownload = video
                    }
                }
            }
        }
        val availableOffline = rememberAvailableOffline(graph)
        // Add-to-playlist / save-queue entry points (video menus, Now Playing) set this; the host below
        // shows the dialog. Hoisted to the root for the same reason as the download launcher.
        var ytPlaylistRequest by remember { mutableStateOf<YtPlaylistRequest?>(null) }
        val ytPlaylistSignIn = stringResource(Res.string.yt_playlist_sign_in)
        val ytPlaylistActions = remember(signedIn, ytPlaylistSignIn) {
            YtPlaylistActions(
                addToPlaylist = { videoId ->
                    if (signedIn) ytPlaylistRequest = YtPlaylistRequest.Add(videoId) else showSnackbar(ytPlaylistSignIn)
                },
                saveAsPlaylist = { videoIds ->
                    if (signedIn) {
                        ytPlaylistRequest = YtPlaylistRequest.Create(videoIds, fromQueue = true)
                    } else {
                        showSnackbar(ytPlaylistSignIn)
                    }
                },
            )
        }
        // Scan results are notification-class: shown on whatever screen is open — collected at the root,
        // since the shell (and anything inside it) is torn down while desktop Now Playing covers it.
        LaunchedEffect(scanController) {
            scanController.summaries.collect { showSnackbar(it) }
        }
        LaunchedEffect(coordinator) {
            coordinator.player.queue.collect {
                if (it.items.isEmpty()) {
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                }
            }
        }
        // Discover feeds cache per browseId — switching tab or navigating away and back must show
        // the already-loaded feed at its old scroll position, not reload it.
        val discoverSessions = remember { mutableMapOf<String, FeedSession>() }
        // The content locale decides what every feed CONTAINS and the language of its
        // server-composed text — but it lives in the ENGINE, so the app only hears "it changed"
        // ([AppGraph.localeEpoch], bumped by the Settings pickers) and throws the cached pages
        // away. It lives here, not in DiscoverFeed: that composable is disposed while a search or
        // detail layer is open, and a remember there would re-clear the cache on every return.
        val localeEpoch by graph.localeEpoch.collectAsStateWithLifecycle()
        // A sign-in/out changes what every feed CONTAINS (personalized vs anonymous), same as a
        // locale change — so it clears the caches too, and the feeds refetch under the new identity.
        remember(localeEpoch, loginEpoch) {
            discoverSessions.values.forEach { it.close() }
            discoverSessions.clear()
        }
        // Each section retains its OWN layer stack: the drawer switches sections laterally — no
        // push, no clear — so a section's pages survive a trip elsewhere and are exactly where the
        // user left them on return.
        val navigator = remember { SonoraNavigator(section) }
        val routes = remember(navigator) { LegacyRouteBridge(graph, scope, navigator) }
        SideEffect { navigator.switchSection(section) }
        DisposableEffect(navigator) { onDispose(graph.core.attach(navigator)) }
        val onSection: (AppSection) -> Unit = {
            navigator.switchSection(it)
            onSectionChange(it)
        }
        val navigation by navigator.state.collectAsStateWithLifecycle()
        val layers = navigation.stack(section)
        val sectionStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        val openItem: (io.ymusic.dynamicengine.yt.YtFeedItem) -> Unit = routes::openItem
        val removeFromWatchHistory: (io.ymusic.dynamicengine.yt.YtFeedItem) -> Unit = remember(graph, routes) {
            { video -> scope.launch { showSnackbar(graph.removeFromWatchHistory(video) { discoverSessions.values + routes.openFeeds() }) } }
        }
        val openDeeplink: (String, String?) -> Unit = { link, title -> routes.openDeeplink(link, title) }
        val search = remember(graph, scope) { SearchState(graph, scope) }
        DisposableEffect(search) { onDispose { search.close() } }
        LaunchedEffect(graph) { mergeLegacyHistory(graph.settings) }
        var searchReturn by remember { mutableStateOf<AppSection?>(null) }
        val activeSourcesStored by remember(graph) { graph.settings.flow(AppSettings.activeSources) }.collectAsStateWithLifecycle()
        val otherSources = rememberOtherSources(graph)
        val allSourceKeys = ActiveSources.offered(graph.core.queries, podcasts = podcastsTab != null, servers, otherSources.map { it.key })
        val active = ActiveSources.of(activeSourcesStored, allSourceKeys)
        // Where a search meant for the web goes: YouTube, or YouTube Music while the videos are off.
        val onlineSource = if (active.youtube || !active.youtubeMusic) AppSource.YouTube else AppSource.YouTubeMusic
        fun openUnifiedSearch(query: String?, only: AppSource?, voice: Boolean = false) {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            if (section != AppSection.Search) searchReturn = section
            navigator.popToRoot(AppSection.Search)
            onSection(AppSection.Search)
            search.open(query, only?.key, voice)
        }
        val openSearch: () -> Unit = { openUnifiedSearch(null, onlineSource) }
        DisposableEffect(drawer, scope) {
            GlobalShortcutActions.toggleNavDrawer = {
                scope.launch { if (drawer.isOpen) drawer.close() else drawer.open() }
            }
            GlobalShortcutActions.closeNavDrawerIfOpen = {
                if (drawer.isOpen) { scope.launch { drawer.close() }; true } else false
            }
            onDispose {
                GlobalShortcutActions.toggleNavDrawer = {}
                GlobalShortcutActions.closeNavDrawerIfOpen = { false }
            }
        }
        // One section shows both pages: picking the other source leaves the first one's tab and what was open over it.
        LaunchedEffect(source) {
            val music = source == AppSource.YouTubeMusic
            if ((music || source == AppSource.YouTube) && discoverTab.music != music) {
                discoverTab = if (music) DiscoverTab.MusicHome else DiscoverTab.Home
                navigator.popToRoot(AppSection.Discover)
            }
        }
        val pageTabs = discoverTabs.filter { it.music == discoverTab.music }
        // Only while the tab row shows: a pushed page or Now Playing covers it.
        if (section == AppSection.Discover && layers.isEmpty() && !nowPlayingOpen) {
            DisposableEffect(pageTabs) {
                val remove = GlobalShortcutActions.pushTabHandler { i ->
                    pageTabs.getOrNull(i - 1)?.let { discoverTab = it; true } ?: false
                }
                onDispose { remove() }
            }
        }
        val openMusicSearch: () -> Unit = routes::openMusicSearch
        val openPlaylistDownload: ((title: String, pager: Pager) -> Unit)? = graph.downloads?.let { routes::openPlaylistDownload }
        // What a SignInResolver caller resumes after the sign-in browser's gate passes.
        var afterSignIn by remember { mutableStateOf<(() -> Unit)?>(null) }
        val popLayer: () -> Unit = popLayer@{
            val top = routes.pop() ?: return@popLayer
            if (top is AppLayer.Login) afterSignIn = null
            // Closing the account-switcher browser IS its completion (no cookie gate flips while
            // switching): refresh session + account + feeds under whatever identity was picked.
            if (top is AppLayer.Login && top.switchAccount) accountController.onLoginComplete()
            if (top is AppLayer.Verify) {
                val retries = top.retries.toList()
                accountController.onCaptchaVerified { retries.forEach { it() } }
            }
        }
        val openLogin: () -> Unit = { routes.openLogin() }
        val openSwitchAccount: () -> Unit = { routes.openLogin(switchAccount = true) }
        val signInResolver = SignInResolver(signedIn) { onSignedIn ->
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            afterSignIn = onSignedIn
            openLogin()
        }
        // A "captcha" failure's action: the in-app browser where a shell has one, else sign-in (the
        // desktop has no WebView; onLoginComplete refreshes the session and retries what failed).
        val captchaResolver = if (graph.loginBrowser != null) {
            CaptchaResolver(Res.string.captcha_verify) { retry ->
                graph.pip.nowPlayingOpen.value = false
                nowPlayingPeeking = false
                routes.openVerify(retry)
            }
        } else {
            CaptchaResolver(Res.string.signin_button) { _ ->
                graph.pip.nowPlayingOpen.value = false
                nowPlayingPeeking = false
                openLogin()
            }
        }
        val openLibrarySearch: () -> Unit = routes::openLibrarySearch
        val phoneShell = !usesRail
        val sourceSearch: (() -> Unit)? = when (source) {
            AppSource.YouTube -> openSearch
            AppSource.YouTubeMusic -> ({ openUnifiedSearch(null, AppSource.YouTubeMusic) })
            AppSource.Local -> if (graph.mediaStore != null) openLibrarySearch else null
            AppSource.Server, AppSource.Podcasts -> null
        }
        val latestSourceSearch by rememberUpdatedState(sourceSearch)
        LaunchedEffect(pendingSearch, section) {
            if (pendingSearch) {
                pendingSearch = false
                latestSourceSearch?.invoke()
            }
        }
        val uiLayout by remember(graph) { graph.settings.flow(AppSettings.uiLayout) }.collectAsStateWithLifecycle()
        val byContent = uiLayout == LAYOUT_BY_CONTENT
        val mergedHome = active.merged || byContent
        val sourceHome = if (mergedHome) AppSection.MergedHome else homeSection(source, graph.guest)
        val highlightedTab: ShellTab = when {
            section == AppSection.Search -> ShellTab.Search
            section == AppSection.MergedHome -> ShellTab.Home
            section == AppSection.MergedLibrary -> ShellTab.Library
            layers.lastOrNull().let { it is AppLayer.Search || it is AppLayer.LibrarySearch } -> ShellTab.Search
            section == AppSection.Server && source == AppSource.Server -> when (serverPage) {
                ServerPage.Home -> ShellTab.Home
                ServerPage.Library -> ShellTab.Library
            }
            section == AppSection.Podcasts && source == AppSource.Podcasts -> when (podcastPage) {
                LibraryPage.Home -> ShellTab.Home
                LibraryPage.Library -> ShellTab.Library
                LibraryPage.Search -> ShellTab.Search
            }
            section == sourceHome -> ShellTab.Home
            mergedHome && section == homeSection(source, graph.guest) -> ShellTab.Home
            section == librarySection(source) -> ShellTab.Library
            else -> ShellTab.More
        }
        // The "Search "q" online" hand-off: jump to Discover and run q as a YouTube search there,
        // reusing Discover's single search layer (its stack, not Library's).
        val searchOnline: (String) -> Unit = { q -> openUnifiedSearch(q, onlineSource) }
        // Outside links (youtube.com / youtu.be / the app's own scheme): the engine says what each
        // opens; pages land on Discover's stack, a video starts playing in Now Playing.
        val linkUnsupported = stringResource(Res.string.link_unsupported)
        val linkQueuedNext = stringResource(Res.string.link_queued_next)
        val linkQueuedLast = stringResource(Res.string.link_queued_last)
        val latestOnSection by androidx.compose.runtime.rememberUpdatedState(onSection)
        fun openPage(link: String) {
            graph.pip.nowPlayingOpen.value = false
            latestOnSection(AppSection.Discover)
            routes.openDeeplink(link, null, AppSection.Discover)
        }
        LaunchedEffect(graph, coordinator) {
            IncomingLinks.links.collect { (url, action) ->
                val log = graph.logger?.fork("IncomingLink", mapOf("action" to action.name))
                val target = when (val resolved = resolveIncomingLink(graph, url, log)) {
                    is LinkResolution.Failed -> {
                        showSnackbar(linkFailureMessage(resolved.code))
                        return@collect
                    }
                    is LinkResolution.Resolved -> resolved.target
                }
                when (target) {
                    is YtLinkTarget.Video -> {
                        val video = target.item
                        val queueEmpty = coordinator.player.queue.value.items.isEmpty()
                        val downloads = graph.downloads
                        val quickFormat = downloads?.let { action.quickDownloadFormat(it) }
                        when {
                            action == LinkAction.PLAY_SINGLE || (queueEmpty && action in QueueActions) ->
                                coordinator.player.setQueue(
                                    listOf(video.toYtMedia()),
                                    startPositionMs = target.startMs ?: 0L,
                                    origin = io.ymusic.player.QueueOrigin.Link,
                                )
                            action in QueueActions && coordinator.player.queueLocked.value -> Unit
                            action == LinkAction.QUEUE_NEXT -> {
                                coordinator.playNext(video)
                                showSnackbar(linkQueuedNext)
                            }
                            action == LinkAction.QUEUE_LAST -> {
                                coordinator.playLater(video)
                                showSnackbar(linkQueuedLast)
                            }
                            quickFormat != null -> pendingFormatDownload = video to quickFormat
                            action in DownloadActions && downloads != null -> pendingDownload = video
                            else -> {
                                val playlist = target.playlistUrl
                                coordinator.player.setQueue(
                                    listOf(video.toYtMedia()),
                                    startPositionMs = target.startMs ?: 0L,
                                    source = if (playlist != null) {
                                        NextQueueSource.playlist(graph.engines, playlist, listOf(video), null, log?.fork("queue-source"))
                                    } else {
                                        NextQueueSource.radio(graph.engines, video.id, log?.fork("queue-source"))
                                    },
                                    origin = io.ymusic.player.QueueOrigin.Link,
                                )
                                graph.pip.nowPlayingOpen.value = true
                            }
                        }
                    }
                    is YtLinkTarget.Search -> {
                        graph.pip.nowPlayingOpen.value = false
                        searchOnline(target.query)
                    }
                    is YtLinkTarget.Playlist -> openPage(target.url)
                    is YtLinkTarget.Channel -> openPage(target.url)
                    is YtLinkTarget.MusicBrowse -> openPage(target.url)
                    null -> showSnackbar(linkUnsupported)
                }
            }
        }

        // "Check for update" from the drawer; a found update bumps [updateRecheck] so the prompt
        // shows it even after an earlier "Ask later".
        val uriHandler = LocalUriHandler.current
        val config by remember(graph) { graph.remoteConfig ?: emptyFlow() }.collectAsStateWithLifecycle(initialValue = null)
        var checkingUpdate by remember { mutableStateOf(false) }
        val closeSearch: () -> Unit = { onSection(searchReturn ?: sourceHome) }
        var sourcesReturn by remember { mutableStateOf<AppSection?>(null) }
        // The merged Home or Library a source was opened from in the drawer: back from the source returns there,
        // however many sources the drawer went through in between.
        var sourceReturn by remember { mutableStateOf<AppSection?>(null) }
        // The merged page a source's album, artist or playlist was opened from: back from it returns there in one step.
        var revealedFrom by remember { mutableStateOf<AppSection?>(null) }
        var libraryAsk by remember { mutableStateOf<LibraryAsk?>(null) }
        // The one source the Library lists, by its menu key; null lists them all.
        var libraryOnly by rememberSaveable { mutableStateOf<String?>(null) }
        var sourcesOpenAdd by remember { mutableStateOf(false) }
        val openSources: () -> Unit = {
            if (section != AppSection.Sources) sourcesReturn = section
            onSection(AppSection.Sources)
        }
        fun openTab(tab: ShellTab, from: AppSource, merged: Boolean = mergedHome) {
            revealedFrom = null
            when (tab) {
                ShellTab.Home, ShellTab.Library -> {
                    val target = when {
                        tab == ShellTab.Library -> if (merged) AppSection.MergedLibrary else librarySection(from)
                        merged -> AppSection.MergedHome
                        else -> homeSection(from, graph.guest)
                    }
                    if (from == AppSource.Server) {
                        if (section == AppSection.Server && highlightedTab == tab) coordinator.serverReveal.value = ServerReveal.Root
                        serverPage = if (tab == ShellTab.Home) ServerPage.Home else ServerPage.Library
                    }
                    if (from == AppSource.Podcasts) podcastPage = if (tab == ShellTab.Home) LibraryPage.Home else LibraryPage.Library
                    if (target == AppSection.MergedHome || target == AppSection.MergedLibrary) sourceReturn = null
                    if (target == section && highlightedTab == tab) {
                        navigator.popToRoot(target)
                        if (target == AppSection.MergedLibrary) libraryOnly = null
                    }
                    onSection(target)
                }
                ShellTab.Search -> {
                    if (section != AppSection.Search) searchReturn = section
                    onSection(AppSection.Search)
                }
                ShellTab.More -> onSection(AppSection.More)
            }
        }
        fun openLibraryList(ask: LibraryAsk, only: String?) {
            navigator.popToRoot(AppSection.MergedLibrary)
            libraryOnly = only
            libraryAsk = ask
            if (byContent) scope.launch { graph.settings.put(AppSettings.libraryContentType, ContentType.Music.key) }
            sourceReturn = null
            revealedFrom = null
            onSection(AppSection.MergedLibrary)
        }
        // A source with no pages of its own is the Library listing it alone.
        fun pickOtherSource(key: String) {
            pickingSource = false
            navigator.popToRoot(AppSection.MergedLibrary)
            libraryOnly = key
            if (byContent) scope.launch { graph.settings.put(AppSettings.libraryContentType, ContentType.Music.key) }
            sourceReturn = null
            revealedFrom = null
            onSection(AppSection.MergedLibrary)
        }
        // From the Library of several sources, a source is its filter: the Library stays, listing that source alone.
        fun pickSourceAs(picked: AppSource, key: String?) {
            pickingSource = false
            val filtersLibrary = mergedHome && highlightedTab == ShellTab.Library && key != null && (!AppSource.onYouTubeAccount(picked.key) || signedIn)
            if (!filtersLibrary && (section == AppSection.MergedHome || section == AppSection.MergedLibrary)) sourceReturn = section
            scope.launch {
                graph.settings.put(AppSettings.source, picked.key)
            }
            if (filtersLibrary) {
                openTab(ShellTab.Library, picked, merged = true)
                libraryOnly = key
            } else {
                openTab(if (highlightedTab == ShellTab.Library) ShellTab.Library else ShellTab.Home, picked, merged = false)
            }
        }
        val pickSource: (AppSource) -> Unit = { picked ->
            pickSourceAs(picked, if (picked == AppSource.Server) serverAccount?.let(::serverSourceKey) else picked.key)
        }
        // The hotkey lands in the input even over submitted results (the results bar takes no typing).
        val hotkeySearch: () -> Unit = { openUnifiedSearch(null, null) }
        val voiceSearch: () -> Unit = {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            openUnifiedSearch(null, onlineSource, voice = true)
        }
        val latestHotkeySearch by rememberUpdatedState(hotkeySearch)
        val latestVoiceSearch by rememberUpdatedState(voiceSearch)
        DisposableEffect(Unit) {
            GlobalShortcutActions.openSearch = { latestHotkeySearch() }
            GlobalShortcutActions.voiceSearch = { latestVoiceSearch() }
            onDispose {
                GlobalShortcutActions.openSearch = {}
                GlobalShortcutActions.voiceSearch = {}
            }
        }
        // The song menus' cross-screen jumps land on the Library's root, over Now Playing and any search layer.
        fun openLibraryRoot() {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            navigator.popToRoot(AppSection.Library)
            onSection(AppSection.Library)
        }
        fun goToLibraryGroup(kind: LibraryGroupKind, song: io.ymusic.mediastore.model.MediaStoreItem) {
            val name = when (kind) {
                LibraryGroupKind.Artist -> song.artist
                LibraryGroupKind.Album -> song.album
                LibraryGroupKind.Genre -> song.genre
            }
            libraryGroupReveal.value = LibraryGroupReveal(kind, name.orEmpty())
            openLibraryRoot()
        }
        val songActions = rememberSongActions(
            graph,
            showSnackbar,
            reveal = { song ->
                libraryReveal.value = song.bucketId
                openLibraryRoot()
            },
            goToGroup = ::goToLibraryGroup,
        )
        // With the merged Home, Home is everyone's: a source's own Home lights up the source, not the Home tab.
        val onSourcePages = section != AppSection.MergedHome && section != AppSection.MergedLibrary &&
            (highlightedTab == ShellTab.Home || highlightedTab == ShellTab.Library)
        val browsingSource = mergedHome && onSourcePages
        val shownTab: ShellTab? = if (browsingSource && sourceReturn != AppSection.MergedLibrary) null else highlightedTab
        val currentSourceKey = (if (source == AppSource.Server) serverAccount?.let(::serverSourceKey) else source.key).takeIf { onSourcePages }
        val listedOther = libraryOnly?.takeIf { section == AppSection.MergedLibrary && isOtherSourceKey(it) }
        val drawerSources = drawerSources(active, servers, signedIn, account, otherSources, currentSourceKey ?: listedOther)
        val inSettings = section == AppSection.Settings || section == AppSection.Sources
        fun pickDrawerSource(key: String) {
            if (!active.isOn(key)) {
                scope.launch { graph.settings.put(AppSettings.activeSources, toggledSources(activeSourcesStored, allSourceKeys, key)) }
            }
            val account = servers.firstOrNull { serverSourceKey(it) == key }
            if (isOtherSourceKey(key)) {
                pickOtherSource(key)
            } else if (account != null) {
                scope.launch { graph.servers.setActive(account.id) }
                pickSourceAs(AppSource.Server, key)
            } else {
                AppSource.of(key)?.let { pickSourceAs(it, key) }
            }
        }
        // A source's own Library page, opened from the Library: back returns there.
        fun openSourceLibrary(key: String) {
            val picked = if (servers.any { serverSourceKey(it) == key }) AppSource.Server else AppSource.of(key) ?: return
            sourceReturn = AppSection.MergedLibrary
            scope.launch { graph.settings.put(AppSettings.source, picked.key) }
            openTab(ShellTab.Library, picked, merged = false)
        }
        fun toggleDrawerSource(key: String) {
            val next = toggledSources(activeSourcesStored, allSourceKeys, key)
            scope.launch { graph.settings.put(AppSettings.activeSources, next) }
            val nextActive = activeSourceKeys(next).ifEmpty { allSourceKeys.toSet() }
            if (key == currentSourceKey && key !in nextActive) allSourceKeys.firstOrNull { it in nextActive }?.let(::pickDrawerSource)
        }
        val drawerPlaylists = rememberDrawerPlaylists(
            graph,
            coordinator,
            serverAccount?.takeIf(active::isOn),
            local = active.local,
            reloadKey = serverPlaylists.version to drawer.isOpen,
            onOpenServer = {
                scope.launch { drawer.close() }
                pickSource(AppSource.Server)
                navigator.popToRoot(AppSection.Server)
            },
            onOpenLocal = { id, name ->
                scope.launch { drawer.close() }
                libraryPlaylistReveal.value = id to name
                scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                navigator.popToRoot(AppSection.Library)
                onSection(AppSection.Library)
            },
        )
        val searchServer = remember(serverAccount) { serverAccount?.let { graph.servers.create(it) } }
        fun markRevealed() {
            revealedFrom = section.takeIf { it == AppSection.MergedHome || it == AppSection.MergedLibrary }
            if (section == AppSection.MergedLibrary) sourceReturn = section
        }
        fun revealServer(reveal: ServerReveal) {
            markRevealed()
            coordinator.serverReveal.value = reveal
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Server.key) }
            navigator.popToRoot(AppSection.Server)
            onSection(AppSection.Server)
        }
        fun showPodcasts(page: LibraryPage) {
            if (section == AppSection.MergedLibrary) sourceReturn = section
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Podcasts.key) }
            podcastPage = page
            onSection(AppSection.Podcasts)
        }
        val revealPodcast: (Podcast) -> Unit = { podcast -> podcasts?.open(podcast) }
        val openedPodcast by remember(podcasts) { podcasts?.opened ?: MutableStateFlow<Podcast?>(null) }.collectAsStateWithLifecycle()
        LaunchedEffect(openedPodcast) { if (openedPodcast != null) showPodcasts(LibraryPage.Home) }
        fun goToLocalGroup(kind: LibraryGroupKind, song: io.ymusic.mediastore.model.MediaStoreItem) {
            markRevealed()
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
            goToLibraryGroup(kind, song)
        }
        fun openDevicePlaylist(id: Long, name: String) {
            markRevealed()
            libraryPlaylistReveal.value = id to name
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
            navigator.popToRoot(AppSection.Library)
            onSection(AppSection.Library)
        }
        fun openDeviceFolder(bucketId: Long) {
            markRevealed()
            libraryReveal.value = bucketId
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
            navigator.popToRoot(AppSection.Library)
            onSection(AppSection.Library)
        }
        val sourceRoutes = ShellSourceRoutes(
            revealServer = ::revealServer,
            goToLocalGroup = ::goToLocalGroup,
            openDevicePlaylist = ::openDevicePlaylist,
            openDeviceFolder = ::openDeviceFolder,
            openMixedPlaylist = routes::openMixedPlaylist,
            openSmartPlaylist = routes::openSmartPlaylist,
            openEntity = routes::openSourceEntity,
            openItem = openItem,
            downloadPlaylist = openPlaylistDownload?.let { open ->
                { item -> item.url?.let { url -> open(item.title, Pager(scope, logger = graph.logger) { next -> graph.engines.extractPlaylistDetail(url, next) }) } }
            },
            revealPodcast = revealPodcast,
            showPodcasts = ::showPodcasts,
        )
        val shellServer = shellServer(searchServer, servers)
        val canonicalOpener = rememberCanonicalOpener(graph, coordinator, scope, servers, sourceRoutes)
        val closeNowPlaying = {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
        }
        val openerFromPlayer = rememberCanonicalOpener(graph, coordinator, scope, servers, sourceRoutes.leaving(closeNowPlaying))
        GoToHandler(coordinator.goTo) { request ->
            when (request) {
                is GoToRequest.LibraryGroup -> goToLibraryGroup(request.kind, request.song)
                GoToRequest.Devices -> {
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                    onSection(AppSection.Connect)
                }
                is GoToRequest.Channel -> {
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                    openItem(
                        io.ymusic.dynamicengine.yt.YtFeedItem(
                            kind = io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL,
                            id = request.url,
                            title = request.title,
                            channelId = request.url,
                            url = request.url,
                        ),
                    )
                }
                is GoToRequest.SmartPlaylist -> routes.openSmartPlaylist(request.id)
                is GoToRequest.SourceTrack -> scope.launch {
                    val page = try {
                        pageOfTrack(graph, request.track, request.artist)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("go-to")?.log(Logger.Level.WARN, "source track lookup failed", e)
                        showSnackbar(io.ymusic.ui.server.errorText(e).load())
                        return@launch
                    }
                    if (page == null) {
                        showSnackbar(getString(Res.string.nd_song_not_found))
                        return@launch
                    }
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                    canonicalOpener.open(page)
                }
                is GoToRequest.ServerSong -> scope.launch {
                    val reveal = try {
                        serverReveal(coordinator, request)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("go-to")?.log(Logger.Level.WARN, "server song lookup failed", e)
                        showSnackbar(io.ymusic.ui.server.errorText(e).load())
                        return@launch
                    }
                    if (reveal == null) {
                        showSnackbar(getString(Res.string.nd_song_not_found))
                        return@launch
                    }
                    coordinator.serverReveal.value = reveal
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                    graph.settings.put(AppSettings.source, AppSource.Server.key)
                    navigator.popToRoot(AppSection.Server)
                    onSection(AppSection.Server)
                }
            }
        }
        val searchSources = shellSearchSources(graph, coordinator, active, servers, otherSources, podcasts, sourceRoutes)
        val searchFanOut = remember(canonicalOpener) { SearchFanOut(graph.core.queries, servers, canonicalOpener, graph.logger) }
        val homeTypes = if (!byContent) {
            emptyList()
        } else {
            ContentType.entries.filter {
                when (it) {
                    ContentType.Music -> active.without(AppSource.YouTube.key, AppSource.Podcasts.key).on.isNotEmpty()
                    ContentType.Video -> active.youtube
                    ContentType.Podcasts -> active.podcasts && podcastsTab != null
                }
            }
        }
        val librarySources = shellLibrarySources(graph, coordinator, scope, active, otherSources, shellServer, signedIn, podcasts, podcastsTab, sourceRoutes, canonicalOpener)
        val libraryTypes = if (!byContent) {
            emptyList()
        } else {
            ContentType.entries.filter { type -> (type == ContentType.Video && active.youtube && !graph.guest) || librarySources.any { it.forType(type) != null } }
        }
        val shortcut by io.sonora.ui.shortcuts.AppShortcuts.pending.collectAsStateWithLifecycle()
        LaunchedEffect(shortcut, librarySources.map { it.key }) {
            when (val asked = shortcut) {
                null -> Unit
                io.sonora.ui.shortcuts.AppShortcut.Search -> {
                    io.sonora.ui.shortcuts.AppShortcuts.done(asked)
                    GlobalShortcutActions.openSearch()
                }
                else -> {
                    libraryOnly = null
                    if (byContent) graph.settings.put(AppSettings.libraryContentType, ContentType.Music.key)
                    graph.pip.nowPlayingOpen.value = false
                    nowPlayingPeeking = false
                    onSection(AppSection.MergedLibrary)
                }
            }
        }
        val premium by graph.premium.collectAsStateWithLifecycle()
        // The start section stands for Home until the sources are known; a section a shell opened directly stays.
        var startedHome by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (startedHome) return@LaunchedEffect
            startedHome = true
            if (section == AppSection.MergedHome && sourceHome != AppSection.MergedHome) onSection(sourceHome)
        }
        var updateRecheck by remember { mutableStateOf(0) }
        // The system back gesture/button walks the same path as the in-app back arrows: overlays
        // close first (drawer, Now Playing); the search input steps back to its results; then one
        // layer of the CURRENT section's stack pops; then the section's own drill-down (a Library
        // folder, playlist or album) steps up one level. A lateral section with nothing left to unwind
        // steps back to Discover — which restores its own retained stack — and only from Discover's
        // root is back left to the OS to exit the app.
        val nestedBack = remember { NestedBackStack() }
        val rootSection = sourceHome
        val atServerSubPage = section == AppSection.Server && serverPage != ServerPage.Home
        val atPodcastSubPage = section == AppSection.Podcasts && source == AppSource.Podcasts && podcastPage != LibraryPage.Home
        val backEnabled = drawer.isOpen || nowPlayingOpen || layers.isNotEmpty() || nestedBack.active ||
            section != rootSection || atServerSubPage || atPodcastSubPage
        val onBack: () -> Unit = {
            val top = navigator.top()
            val returnTo = sourceReturn?.takeIf { mergedHome && it != section }
            when {
                drawer.isOpen -> scope.launch { drawer.close() }
                nowPlayingOpen -> graph.pip.nowPlayingOpen.value = false
                top is AppLayer.Search && top.session.editing && top.session.submitted != null ->
                    top.session.editing = false
                top is AppLayer.LibrarySearch && top.session.drill != null -> top.session.drill = null
                // In the sign-in browser, back walks the page's own history first, then leaves.
                top is AppLayer.Login && top.state.canGoBack -> top.state.goBack()
                top is AppLayer.Verify && top.state.canGoBack -> top.state.goBack()
                top != null -> popLayer()
                nestedBack.active -> {
                    val origin = revealedFrom?.takeIf { mergedHome && it != section && nestedBack.atLastStep }
                    nestedBack.back()
                    if (origin != null) {
                        onSection(origin)
                        revealedFrom = null
                        sourceReturn = null
                    }
                }
                returnTo != null -> {
                    onSection(returnTo)
                    sourceReturn = null
                }
                atServerSubPage -> serverPage = ServerPage.Home
                atPodcastSubPage -> podcastPage = LibraryPage.Home
                section == AppSection.Search -> closeSearch()
                section == AppSection.Sources -> onSection(sourcesReturn ?: rootSection)
                else -> {
                    onSection(rootSection)
                    sourceReturn = null
                }
            }
        }
        PlatformBackHandler(enabled = backEnabled, onBack = onBack)
        val layerActions = LayerActions(
            graph,
            coordinator,
            routes,
            onBack = popLayer,
            onPlaylistDownload = openPlaylistDownload,
            onSearchOnline = searchOnline,
            onSearch = openSearch,
            onLoginComplete = {
                val resume = afterSignIn
                popLayer()
                accountController.onLoginComplete(resume)
            },
        )
        val latestBack by rememberUpdatedState(onBack.takeIf { backEnabled })
        DisposableEffect(Unit) {
            GlobalShortcutActions.back = { latestBack?.let { it(); true } ?: false }
            onDispose { GlobalShortcutActions.back = { false } }
        }

        // Keep the shared video surface hosted while a YouTube item or a pictured local item is
        // current. Now Playing hosts it while open; otherwise the mini player's art tile does, so
        // playback keeps going (the same single container re-parents, which the engines tolerate).
        val queue by graph.player.queue.collectAsStateWithLifecycle()
        val playbackConfig by graph.player.config.collectAsStateWithLifecycle()
        val quality by graph.player.videoQuality.collectAsStateWithLifecycle()
        val needsSurface = queue.currentItem is PlayableItem.YtMedia ||
            (queue.currentItem != null && showsVideo(playbackConfig, quality))
        // The mini player shows the picture too, while the app is on screen.
        val shellLifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val onScreen = shellLifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        PictureHidden(graph, hidden = !nowPlayingOpen && !(onScreen && queue.currentItem != null))

        // Without touch, nothing peeks at the shell under Now Playing: drop it so focus can't land behind.
        val shellHidden = nowPlayingOpen && (desktopLayoutHole || !platformUsesTouch)
        // The shell owns app-bar elevation: content reports its scroll via TrackScroll into this host, and the
        // bar, the rail and the status-bar strip read it. (Content never touches them directly.)
        val scrollHost = remember { ScrollHost() }
        val appBarSlot = remember { AppBarSlot() }
        Box(
            Modifier.fillMaxSize()
                .then(if (desktopLayoutHole) Modifier else Modifier.background(DesignColors.Surface))
                // Every screen that shows the drawer's Menu button (nothing pushed) takes the edge swipe.
                .drawerEdgeGestureExclusion(false),
        ) {
            // The strip under the status bar is chrome too: it lifts with the app bar and rail beneath it.
            if (!desktopLayoutHole) {
                Box(
                    Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.safeDrawing)
                        .background(chromeTone(scrollHost.scrolled, scrollHost.tint)),
                )
                val barTint = scrollHost.tint?.takeUnless { scrollHost.scrolled }
                SyncSystemBars(barTint?.let { it.luminance() < 0.5f } ?: LocalDesignColors.current.isDark)
            }
            BoxWithConstraints(
                Modifier.fillMaxSize().safeDrawingPadding(),
            ) {
                // The keyboard must not switch the layout: that re-composes the content and drops its state.
                val layoutHeight = maxHeight + keyboardOverlap()
                val railWindow = windowUsesRail(maxWidth, layoutHeight)
                // Without the rail, desktop keeps the phone's mini player.
                val playerBar = desktopLayoutHole && railWindow
                val railStartsOpen = windowStartsRailOpen(maxWidth)
                val railExpanded = railToggled ?: railStartsOpen
                SideEffect { usesRail = railWindow }
                var railStartsOpenSeen by remember { mutableStateOf(railStartsOpen) }
                LaunchedEffect(railStartsOpen) {
                    if (railStartsOpen != railStartsOpenSeen) {
                        railStartsOpenSeen = railStartsOpen
                        railToggled = null
                    }
                }
                // design/final/home.html: landscape (or any window this wide) puts the tab row inline in the app bar.
                val shellWidth = if (railWindow) maxWidth - DesignSpacing.RailExpandedWidth else maxWidth
                val wide = shellWidth > layoutHeight && shellWidth >= 600.dp || shellWidth >= 650.dp
                // Fully covering Now Playing is opaque: skip drawing the feed/mini-player under it
                // (4× GPU overdraw). Draw them again as soon as the sheet peeks so dismiss reveals.
                val drawShell = !nowPlayingOpen || nowPlayingPeeking
                Box(
                    Modifier.fillMaxSize()
                        .drawWithContent { if (drawShell) drawContent() }
                        // Not with the hole open (the box is empty then): desktop's a11y point
                        // hit-test returns the first child containing the point, so even an empty
                        // cleared node here would shadow Now Playing.
                        .then(if (nowPlayingOpen && !shellHidden) Modifier.clearAndSetSemantics {} else Modifier),
                ) {
                    val selectSection: (AppSection) -> Unit = { selected ->
                        // Telegram and reporting a problem are actions, not screens.
                        when (selected) {
                            AppSection.Telegram -> uriHandler.openUri(AppLinks(config).telegram)
                            AppSection.Feedback -> if (graph.shareLog != null || graph.saveLog != null) {
                                reportingProblem = true
                            } else {
                                uriHandler.openUri(reportProblemUrl(graph, AppLinks(config).feedbackIssue))
                            }
                            else -> onSection(selected)
                        }
                        scope.launch { drawer.close() }
                    }
                    val onCheckUpdate: (() -> Unit)? = graph.updates?.let {
                        {
                            checkingUpdate = true
                            scope.launch { drawer.close() }
                        }
                    }
                    val drawerPref by remember(graph) { graph.settings.flow(AppSettings.drawerLayout) }.collectAsStateWithLifecycle()
                    val connectPage = featurePage(graph, CONNECT_PAGE)
                    val allMenuSections = moreSections(listedSections(graph.guest, connectPage != null))
                    val menuSections = arrangedSections(drawerPref, allMenuSections)
                    val sourcesOpen by remember(graph) { graph.settings.flow(AppSettings.drawerSourcesOpen) }.collectAsStateWithLifecycle()
                    val onSourcesOpen: (Boolean) -> Unit = { scope.launch { graph.settings.put(AppSettings.drawerSourcesOpen, it) } }
                    val navFrame: @Composable (@Composable () -> Unit) -> Unit = if (railWindow) {
                        { shell ->
                            AppRail(
                                rail = RailContent(
                                    section = section,
                                    sections = menuSections,
                                    appVersion = graph.appVersion,
                                    premium = premium,
                                    updateWaiting = graph.updates?.status?.collectAsStateWithLifecycle()?.value is AppUpdateStatus.Offered,
                                    onCheckUpdate = onCheckUpdate,
                                    websiteUrl = AppLinks(config).website,
                                    onSelect = selectSection,
                                    source = RailSource(
                                        sources = drawerSources,
                                        onSource = { pickDrawerSource(it.key) },
                                        onToggleSource = { toggleDrawerSource(it.key) },
                                        onManageSources = openSources,
                                        sourcesOpen = sourcesOpen,
                                        onSourcesOpen = onSourcesOpen,
                                        tab = shownTab.takeIf { it != ShellTab.More },
                                        onTab = { openTab(it, source) },
                                    ),
                                ),
                                expanded = railExpanded,
                                tvRailFocused = tvRailFocused,
                                onToggle = {
                                    val expanded = !railExpanded
                                    railToggled = expanded
                                    scope.launch { graph.settings.put(AppSettings.railExpanded, expanded.toString()) }
                                },
                                coordinator = coordinator,
                                surface = if (needsSurface && !nowPlayingOpen) graph.playerSurface else null,
                                onExpandPlayer = {
                                    graph.pip.nowPlayingOpen.value = true
                                },
                                chromeElevated = scrollHost.scrolled,
                                content = shell,
                            )
                        }
                    } else if (phoneShell) {
                        { shell ->
                            AppNavigationDrawer(
                                drawerState = drawer,
                                drawerContent = {
                                    SourceDrawer(
                                        sources = drawerSources,
                                        onPick = { picked ->
                                            scope.launch { drawer.close() }
                                            pickDrawerSource(picked.key)
                                        },
                                        onToggle = { toggled -> toggleDrawerSource(toggled.key) },
                                        onManageSources = {
                                            scope.launch { drawer.close() }
                                            openSources()
                                        },
                                        sourcesOpen = sourcesOpen,
                                        onSourcesOpen = onSourcesOpen,
                                        playlists = drawerPlaylists,
                                        sections = menuSections,
                                        order = drawerOrder(drawerPref, allMenuSections),
                                        section = section,
                                        onSection = selectSection,
                                        onCheckUpdate = onCheckUpdate,
                                    )
                                },
                            ) {
                                Column(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxWidth()) { shell() }
                                    val bottomBarStored by remember(graph) { graph.settings.flow(AppSettings.bottomBarPage) }.collectAsStateWithLifecycle()
                                    val third = bottomBarSection(bottomBarStored, allMenuSections)
                                    ShellBottomBar(
                                        selected = shownTab,
                                        onSelect = { openTab(it, source) },
                                        third = third,
                                        thirdSelected = third != null && section == third,
                                        onThird = { target ->
                                            if (section == target) navigator.popToRoot(target)
                                            onSection(target)
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        { shell ->
                            AppNavigationDrawer(
                                drawerState = drawer,
                                drawerContent = {
                                    AppDrawer(
                                        section = section,
                                        appVersion = graph.appVersion,
                                        guest = graph.guest,
                                        onSelect = selectSection,
                                        premium = premium,
                                        showConnect = connectPage != null,
                                        websiteUrl = AppLinks(config).website,
                                        updates = graph.updates,
                                        onCheckUpdate = onCheckUpdate,
                                        open = drawer.isOpen,
                                        startInset = WindowInsets.safeDrawing.asPaddingValues()
                                            .calculateStartPadding(LocalLayoutDirection.current),
                                    )
                                },
                                content = shell,
                            )
                        }
                    }
                    // Desktop docks the player as a bar under the rail and the content, on the rail's plane.
                    val shellFrame: @Composable (@Composable () -> Unit) -> Unit = if (playerBar) {
                        { shell ->
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val miniMode = if (queue.currentItem != null) MiniPlayer.of(maxWidth, maxHeight) else MiniPlayer.Off
                                val playerSurface = if (needsSurface && !nowPlayingOpen) graph.playerSurface else null
                                Column(Modifier.fillMaxSize()) {
                                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                                        val panel = sidePanelOf(graph.settings)
                                        val panelScope = rememberCoroutineScope()
                                        val panelFits = maxWidth >= SidePanelFrom
                                        Row(Modifier.fillMaxSize()) {
                                            Box(Modifier.weight(1f).fillMaxHeight()) { navFrame(shell) }
                                            if (queue.currentItem != null && panel != SidePanel.Off && panelFits) {
                                                VerticalDivider(color = DesignColors.Divider)
                                                DesktopSidePanel(coordinator, panel, onSelect = { next ->
                                                    panelScope.launch { graph.settings.setSidePanel(next) }
                                                })
                                            }
                                        }
                                    }
                                    if (queue.currentItem != null && miniMode == MiniPlayer.Off) {
                                        DisposableEffect(Unit) { onDispose { miniHeightPx = 0 } }
                                        DesktopPlayerBar(
                                            coordinator,
                                            surface = playerSurface,
                                            background = chromeTone(scrollHost.scrolled),
                                            onExpand = { graph.pip.nowPlayingOpen.value = true },
                                            modifier = Modifier.onSizeChanged { miniHeightPx = it.height },
                                        )
                                    }
                                }
                                // The pages stay composed underneath, so they come back as they were.
                                if (miniMode != MiniPlayer.Off) {
                                    DesktopMiniPlayer(
                                        coordinator,
                                        miniMode,
                                        surface = playerSurface,
                                        onExpand = { graph.pip.nowPlayingOpen.value = true },
                                    )
                                }
                            }
                        }
                    } else if (railWindow) {
                        { shell ->
                            BoxWithConstraints(Modifier.fillMaxSize()) {
                                val panel = sidePanelOf(graph.settings)
                                val panelScope = rememberCoroutineScope()
                                val panelFits = maxWidth >= TouchSidePanelFrom
                                Row(Modifier.fillMaxSize()) {
                                    Box(Modifier.weight(1f).fillMaxHeight()) { navFrame(shell) }
                                    if (queue.currentItem != null && panel != SidePanel.Off && panelFits) {
                                        VerticalDivider(color = DesignColors.Divider)
                                        DesktopSidePanel(
                                            coordinator,
                                            panel,
                                            onSelect = { next -> panelScope.launch { graph.settings.setSidePanel(next) } },
                                            modifier = Modifier.windowInsetsPadding(
                                                WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End),
                                            ),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        navFrame
                    }
                    val shellContent: @Composable () -> Unit = {
                        // Touch platforms scroll the toolbar row away (enter-always) while the tab row
                        // stays pinned; with the tabs inline (wide) the bar carries them, so it stays put.
                        // Only the tabbed sections collapse: without a tab row below, a vanishing toolbar
                        // reads as lost context, not gained space.
                        val collapsible = platformUsesTouch && !wide &&
                            (section == AppSection.Discover || section == AppSection.Library)
                        var toolbarHeightPx by remember { mutableStateOf(0) }
                        var toolbarOffsetPx by remember { mutableStateOf(0f) }
                        LaunchedEffect(section, discoverTab, layers.isEmpty(), collapsible) {
                            toolbarOffsetPx = 0f
                        }
                        val collapseConnection = remember(collapsible) {
                            object : NestedScrollConnection {
                                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                    if (!collapsible) return Offset.Zero
                                    val previous = toolbarOffsetPx
                                    toolbarOffsetPx = (previous + available.y).coerceIn(-toolbarHeightPx.toFloat(), 0f)
                                    return Offset(0f, toolbarOffsetPx - previous)
                                }
                            }
                        }
                        CompositionLocalProvider(
                            LocalScrollHost provides scrollHost,
                            LocalCanonicalOpener provides canonicalOpener,
                            LocalAppBarSlot provides appBarSlot,
                            LocalSnackbar provides showSnackbar,
                            LocalUndoSnackbar provides showUndoSnackbar,
                            LocalCoverBadges provides coverBadges,
                            LocalScreenCache provides graph.playHistory?.screenCache,
                            LocalShelfLog provides shelfLog,
                            LocalScanController provides scanController,
                            LocalSourcesOpener provides openSources,
                            LocalTrackActionSlots provides labelledTrackActions(graph),
                            LocalAppLogOpener provides openAppLog,
                            io.sonora.core.design.LocalSettingsHighlight provides settingsHighlight,
                            io.sonora.ui.intro.LocalIntroOpener provides openIntro,
                            LocalOpenNavDrawer provides null,
                            LocalDownloadLauncher provides downloadLauncher,
                            LocalYtPlaylistActions provides ytPlaylistActions,
                            LocalRemoveFromWatchHistory provides removeFromWatchHistory,
                            LocalAvailableOffline provides availableOffline,
                            LocalNavigateToSection provides { onSection(it) },
                            LocalLibraryFolderReveal provides libraryReveal,
                            LocalLibraryGroupReveal provides libraryGroupReveal,
                            LocalLibraryPlaylistReveal provides libraryPlaylistReveal,
                            io.ymusic.ui.server.LocalServerPlaylists provides serverPlaylists,
                            *songActions.provided(),
                            LocalCaptchaResolver provides captchaResolver,
                            LocalSignInResolver provides signInResolver,
                        ) {
                            DefaultDownloadLocationPrompt(graph)
                            Scaffold(
                                modifier = Modifier.nestedScroll(collapseConnection),
                                containerColor = Color.Transparent,
                                // The shell box above already pads safeDrawing; the Scaffold adds no insets.
                                contentWindowInsets = WindowInsets(0),
                                topBar = {
                                    // Search and the detail pages carry their own app bars.
                                    val replacementBar = appBarSlot.replacement
                                    if (layers.isEmpty() && replacementBar != null) {
                                        ElevatedBarColumn { replacementBar() }
                                    } else if (layers.isEmpty() && section != AppSection.Search) {
                                        // Library's tab row lives in its own body (it needs the loaded state),
                                        // so the shell bar drops its shadow there and lets that row cast it —
                                        // keeping bar + tabs one continuous elevated surface.
                                        ElevatedBarColumn(bottomShadow = section != AppSection.Library) {
                                            Box(
                                                Modifier.clipToBounds().layout { measurable, constraints ->
                                                    val placeable = measurable.measure(constraints)
                                                    toolbarHeightPx = placeable.height
                                                    val height = (placeable.height + toolbarOffsetPx).roundToInt().coerceAtLeast(0)
                                                    layout(placeable.width, height) {
                                                        placeable.place(0, toolbarOffsetPx.roundToInt())
                                                    }
                                                },
                                            ) {
                                                DesignAppBar(
                                                    title = if (browsingSource) {
                                                        sourceTitle(source, serverAccount, servers)
                                                    } else {
                                                        stringResource(
                                                            when {
                                                                (railWindow || phoneShell) && highlightedTab != ShellTab.More -> highlightedTab.label
                                                                section == AppSection.Discover -> discoverTab.label
                                                                else -> section.label
                                                            },
                                                        )
                                                    },
                                                    onMenu = if (phoneShell) ({ scope.launch { drawer.open() } }) else null,
                                                    onSearch = when {
                                                        inSettings -> ({ searchingSettings = true })
                                                        phoneShell || highlightedTab != ShellTab.More -> ({ openTab(ShellTab.Search, source) })
                                                        else -> null
                                                    },
                                                    searchHint = when {
                                                        !phoneShell && platformUsesTouch -> null
                                                        inSettings -> stringResource(Res.string.settings_search_hint)
                                                        else -> stringResource(Res.string.search_everywhere_hint)
                                                    },
                                                    // With a rail the source picker sits in it; on a phone the menu and the source chips pick it.
                                                    titleContent = if (highlightedTab != ShellTab.More && section != AppSection.MergedHome && section != AppSection.MergedLibrary && !railWindow && !phoneShell) {
                                                        {
                                                            SourceTitle(source, serverAccount, servers) {
                                                                if (phoneShell) scope.launch { drawer.open() } else pickingSource = true
                                                            }
                                                        }
                                                    } else {
                                                        null
                                                    },
                                                    inlineContent = when {
                                                        !railWindow -> null
                                                        section == AppSection.MergedHome && homeTypes.size > 1 ->
                                                            ({ ContentTypeBarInline(graph.settings, AppSettings.homeContentType, homeTypes) })
                                                        section == AppSection.MergedLibrary && libraryTypes.size > 1 ->
                                                            ({ ContentTypeBarInline(graph.settings, AppSettings.libraryContentType, libraryTypes) })
                                                        else -> null
                                                    },
                                                )
                                            }
                                            if (section == AppSection.Discover) {
                                                if (pageTabs.size > 1) DiscoverTabRow(discoverTab, tabs = pageTabs) { discoverTab = it }
                                                if (scrollHost.tint == null || scrollHost.scrolled) HorizontalDivider(color = DesignColors.Divider)
                                            }
                                        }
                                    }
                                },
                            ) { padding ->
                                val discoverFeed = @Composable {
                                    SwipeTabSwitcher(
                                        discoverTab,
                                        pageTabs,
                                        onSelect = { discoverTab = it },
                                        leadingEdgeReserve = NavDrawerEdgeReserve,
                                        onLeadingEdgeSwipe = null,
                                    ) { current ->
                                        DiscoverFeed(
                                            graph,
                                            coordinator,
                                            current,
                                            localeEpoch,
                                            loginEpoch,
                                            discoverSessions,
                                            scope,
                                            onOpen = openItem,
                                            onDeeplink = openDeeplink,
                                            onSearch = openSearch,
                                        )
                                    }
                                }
                                val youtubeLibrary = @Composable { music: Boolean ->
                                    YtLibraryScreen(
                                        music,
                                        graph,
                                        coordinator,
                                        discoverSessions,
                                        localeEpoch,
                                        loginEpoch,
                                        scope,
                                        signedIn = signedIn,
                                        profileReady = profileReady,
                                        account = account,
                                        onLogin = openLogin,
                                        onSignOut = { accountController.signOut() },
                                        onSwitchAccount = openSwitchAccount,
                                        onOpen = openItem,
                                        onDeeplink = openDeeplink,
                                    )
                                }
                                val screens = @Composable {
                                    PageSlide(layers.lastOrNull(), layers.size) {
                                        when (val top = layers.lastOrNull() as? AppLayer) {
                                            is AppLayer -> LayerScreen(top, layerActions)
                                            // Saveable state (tab picks, folder crumbs, scroll positions) is
                                            // kept per section while its content is out of composition —
                                            // Library must come back on the tab and folder it was left on.
                                            null -> sectionStateHolder.SaveableStateProvider(section.name) {
                                                when (section) {
                                                    AppSection.Discover -> discoverFeed()
                                                    AppSection.YtLibrary -> youtubeLibrary(source == AppSource.YouTubeMusic)
                                                    AppSection.Library -> LibraryScreen(graph, coordinator)
                                                    AppSection.Server -> io.ymusic.ui.server.ServerScreen(
                                                        graph,
                                                        coordinator,
                                                        page = serverPage,
                                                    )
                                                    AppSection.More -> MoreScreen(
                                                        menuSections,
                                                        onSelect = selectSection,
                                                        onCheckUpdate = onCheckUpdate,
                                                    )
                                                    AppSection.Podcasts -> podcastsTab?.Content(
                                                        if (source == AppSource.Podcasts) podcastPage else LibraryPage.Home,
                                                    )
                                                    AppSection.Connect -> connectPage?.Content(onBack = {})
                                                    AppSection.PlayAgain -> PlayAgainScreen(graph, coordinator)
                                                    AppSection.ListeningOverview -> ListeningOverviewScreen(graph, coordinator)
                                                    AppSection.LocalHome -> LocalHomeScreen(graph, coordinator) { ask -> openLibraryList(ask, AppSource.Local.key) }
                                                    AppSection.MergedHome -> ContentTypePages(graph.settings, AppSettings.homeContentType, homeTypes, inBar = railWindow) { type ->
                                                        when (type) {
                                                            ContentType.Video -> io.sonora.ui.youtube.VideoHome(
                                                                graph,
                                                                coordinator,
                                                                signedIn,
                                                                localeEpoch,
                                                                loginEpoch,
                                                                discoverSessions,
                                                                scope,
                                                                onOpen = openItem,
                                                                onDeeplink = openDeeplink,
                                                                onSearch = openSearch,
                                                            )
                                                            ContentType.Podcasts -> podcastsTab?.Content(LibraryPage.Home)
                                                            else -> {
                                                                // Typed, the videos and the podcasts have a Home of their own.
                                                                val shown = if (type == null) active else active.without(AppSource.Podcasts.key, AppSource.YouTube.key)
                                                                MergedHomeScreen(
                                                                    graph,
                                                                    coordinator,
                                                                    sources = drawerSources.filter { it.active && shown.isOn(it.key) }.map {
                                                                        MergedHomeSource(it.key, it.icon, it.title)
                                                                    },
                                                                    active = shown,
                                                                    server = searchServer,
                                                                    youtubeTabs = discoverTabs,
                                                                    onOpenSource = ::pickDrawerSource,
                                                                    onServerAlbum = { album -> revealServer(ServerReveal.Album(album)) },
                                                                    onLocalAlbum = { album -> goToLocalGroup(LibraryGroupKind.Album, album.songs.first()) },
                                                                    onPodcast = revealPodcast,
                                                                    onYouTubeTab = { tab ->
                                                                        discoverTab = tab
                                                                        scope.launch { graph.settings.put(AppSettings.source, (if (tab.music) AppSource.YouTubeMusic else AppSource.YouTube).key) }
                                                                        navigator.popToRoot(AppSection.Discover)
                                                                        onSection(AppSection.Discover)
                                                                    },
                                                                    onYouTubeItem = openItem,
                                                                    onServerArtist = { artist -> revealServer(ServerReveal.Artist(artist)) },
                                                                    onLocalArtist = { song -> goToLocalGroup(LibraryGroupKind.Artist, song) },
                                                                    onSearchOnline = searchOnline,
                                                                    onSmartPlaylist = routes::openSmartPlaylist,
                                                                    onMixedPlaylist = routes::openMixedPlaylist,
                                                                    onDevicePlaylist = ::openDevicePlaylist,
                                                                    onPlaylists = { openLibraryList(LibraryAsk(SearchKind.Playlists), null) },
                                                                    onSeeAll = { key, ask -> openLibraryList(ask, key) },
                                                                    onOpenSources = openSources,
                                                                    onAddServer = {
                                                                        sourcesOpenAdd = true
                                                                        openSources()
                                                                    },
                                                                    onPickFolder = { if (!active.local) toggleDrawerSource(AppSource.Local.key) },
                                                                    servers = servers,
                                                                    opener = canonicalOpener,
                                                                )
                                                            }
                                                        }
                                                    }
                                                    AppSection.MergedLibrary -> ContentTypePages(graph.settings, AppSettings.libraryContentType, libraryTypes, inBar = railWindow) { type ->
                                                        val listed = if (type == null) librarySources else librarySources.mapNotNull { it.forType(type) }
                                                        if (type == ContentType.Video && listed.isEmpty()) {
                                                            youtubeLibrary(false)
                                                        } else {
                                                            MergedLibraryScreen(
                                                                graph,
                                                                coordinator,
                                                                listed,
                                                                only = libraryOnly?.takeIf { key -> listed.any { it.key == key } },
                                                                onOnly = { libraryOnly = it },
                                                                ask = libraryAsk,
                                                                onAsked = { libraryAsk = null },
                                                                onSourcePage = ::openSourceLibrary,
                                                                onMixedPlaylist = routes::openMixedPlaylist,
                                                                onPlaylistImport = routes::openPlaylistImport,
                                                            )
                                                        }
                                                    }
                                                    AppSection.Search -> UnifiedSearchScreen(
                                                        graph,
                                                        search,
                                                        searchSources,
                                                        searchFanOut,
                                                        coordinator,
                                                        canonicalOpener,
                                                        onYouTubeItem = openItem,
                                                        onDeeplink = openDeeplink,
                                                        onClose = closeSearch,
                                                        autoFocus = phoneShell,
                                                    )
                                                    AppSection.Downloads -> DownloadsScreen(graph, coordinator)
                                                    AppSection.Settings -> SettingsScreen(
                                                        graph,
                                                        homeBlocks = {
                                                            val shown = drawerSources.filter { it.active && active.isOn(it.key) }.map { MergedHomeSource(it.key, it.icon, it.title) }
                                                            homeBlockOffer(graph, shown, active, searchServer, discoverTabs, coordinator.podcasts != null)
                                                        },
                                                        onManageSources = openSources,
                                                        request = settingsRequest,
                                                    )
                                                    AppSection.Sources -> SourcesScreen(
                                                        graph,
                                                        sources = drawerSources,
                                                        servers = servers,
                                                        youtube = if (graph.guest) {
                                                            null
                                                        } else {
                                                            YouTubeAccountControls(
                                                                signedIn = signedIn,
                                                                account = account,
                                                                onSignIn = openLogin,
                                                                onSwitch = openSwitchAccount,
                                                                onSignOut = { accountController.signOut() },
                                                            )
                                                        },
                                                        onToggle = ::toggleDrawerSource,
                                                        onOpen = ::pickDrawerSource,
                                                        openAdd = sourcesOpenAdd,
                                                        onAddOpened = { sourcesOpenAdd = false },
                                                        request = settingsRequest,
                                                        onServerAdded = { added ->
                                                            val key = serverSourceKey(added)
                                                            val stored = activeSourceKeys(activeSourcesStored)
                                                            if (stored.isNotEmpty() && key !in stored) {
                                                                scope.launch { graph.settings.put(AppSettings.activeSources, toggledSources(activeSourcesStored, allSourceKeys + key, key)) }
                                                            }
                                                        },
                                                    )
                                                    else -> ComingSoon(section)
                                                }
                                            }
                                        }
                                    }
                                }
                                val mini: @Composable (Modifier) -> Unit = { mod ->
                                    DisposableEffect(Unit) { onDispose { miniHeightPx = 0 } }
                                    MiniPlayer(
                                        coordinator,
                                        surface = if (needsSurface && !nowPlayingOpen) graph.playerSurface else null,
                                        onExpand = { graph.pip.nowPlayingOpen.value = true },
                                        modifier = mod.onSizeChanged { miniHeightPx = it.height },
                                    )
                                }
                                if (desktopLayoutHole) {
                                    Column(Modifier.fillMaxSize()) {
                                        Column(
                                            Modifier.weight(1f).fillMaxWidth().padding(padding)
                                                .background(DesignColors.Surface),
                                        ) { CompositionLocalProvider(LocalNestedBack provides nestedBack) { screens() } }
                                        if (!railWindow) mini(Modifier.fillMaxWidth().background(DesignColors.Surface))
                                    }
                                } else {
                                    val miniVisible = !railWindow && coordinator.player.queue.collectAsStateWithLifecycle().value.currentItem != null
                                    val miniInset = if (miniVisible) with(LocalDensity.current) { miniHeightPx.toDp() } else 0.dp
                                    // A screen reader takes a row painted over by the bar as visible, focusing it without
                                    // scrolling and skipping its ⋮; with one on, the content ends above the bar instead.
                                    val contentEndsAboveMini = rememberTouchExplorationEnabled()
                                    Box(Modifier.fillMaxSize()) {
                                        Column(
                                            Modifier.fillMaxSize().padding(padding)
                                                .padding(bottom = if (contentEndsAboveMini) miniInset else 0.dp),
                                        ) {
                                            CompositionLocalProvider(
                                                LocalMiniPlayerInset provides if (contentEndsAboveMini) 0.dp else miniInset,
                                                LocalNestedBack provides nestedBack,
                                            ) { screens() }
                                        }
                                        if (!railWindow) mini(
                                            Modifier.align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .navigationBarsPadding(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // The rail and the drawer host the content at different tree positions: movable content
                    // carries its remembered state across a switch instead of re-creating it.
                    val latestShellContent by rememberUpdatedState(shellContent)
                    val movableShell = remember { movableContentOf { latestShellContent() } }
                    if (!shellHidden) shellFrame(movableShell)
                }
                UpdateSheet(graph, recheck = updateRecheck)
                if (reportingProblem) {
                    ReportProblemDialog(
                        graph,
                        onOpenReport = { uriHandler.openUri(reportProblemUrl(graph, AppLinks(config).feedbackIssue)) },
                        onReadLog = openAppLog,
                        onDismiss = { reportingProblem = false },
                    )
                }
                val logStore = graph.logStore
                if (readingLog && logStore != null) {
                    PlatformBackHandler(enabled = true) { readingLog = false }
                    AppLogPage(graph, logStore) { readingLog = false }
                }
                if (searchingSettings) {
                    PlatformBackHandler(enabled = true) { searchingSettings = false }
                    io.sonora.ui.settings.search.SettingsSearchPage(
                        graph,
                        sources = drawerSources,
                        servers = servers,
                        onOpen = { target ->
                            searchingSettings = false
                            settingsHighlight = target.highlight?.let { io.sonora.core.design.SettingsHighlight(it) }
                            settingsRequest.value = target
                            if (target is io.sonora.ui.settings.search.SettingsTarget.Page) onSection(AppSection.Settings) else openSources()
                        },
                        onSearchMusic = { words ->
                            searchingSettings = false
                            openUnifiedSearch(words, onlineSource)
                        },
                        onClose = { searchingSettings = false },
                    )
                }
                if (touring) {
                    PlatformBackHandler(enabled = true, onBack = closeIntro)
                    io.sonora.ui.intro.AppIntro(onDone = closeIntro)
                }
                if (pickingSource) {
                    SourcePickerSheet(
                        current = source,
                        servers = servers,
                        activeServer = serverAccount,
                        showLocal = graph.mediaStore != null,
                        showPodcasts = podcastsTab != null,
                        onPick = pickSource,
                        onPickServer = { picked ->
                            scope.launch { graph.servers.setActive(picked.id) }
                            pickSource(AppSource.Server)
                        },
                        onManageSources = {
                            pickingSource = false
                            openSources()
                        },
                        onDismiss = { pickingSource = false },
                        others = otherSources,
                        onPickOther = { pickDrawerSource(it.key) },
                    )
                }
                UpgradeSnackbar(graph, snackbarHostState)
                if (checkingUpdate) {
                    CheckUpdateSheet(graph) { found ->
                        checkingUpdate = false
                        if (found) updateRecheck++
                    }
                }
            }
            CompositionLocalProvider(
                LocalCanonicalOpener provides openerFromPlayer,
                LocalSnackbar provides showSnackbar,
                LocalUndoSnackbar provides showUndoSnackbar,
                LocalCoverBadges provides coverBadges,
                LocalScreenCache provides graph.playHistory?.screenCache,
                LocalShelfLog provides shelfLog,
                LocalScanController provides scanController,
                LocalDownloadLauncher provides downloadLauncher,
                LocalAvailableOffline provides availableOffline,
                LocalYtPlaylistActions provides ytPlaylistActions,
                LocalCaptchaResolver provides captchaResolver,
                LocalSignInResolver provides signInResolver,
                *songActions.provided(),
            ) {
                if (nowPlayingOpen) {
                    NowPlayingScreen(
                        graph,
                        coordinator,
                        onClose = closeNowPlaying,
                        onPeek = { nowPlayingPeeking = it > 0.5f },
                        onLogin = {
                            graph.pip.nowPlayingOpen.value = false
                            nowPlayingPeeking = false
                            openLogin()
                        },
                        onOpenChannel = { url, title ->
                            graph.pip.nowPlayingOpen.value = false
                            nowPlayingPeeking = false
                            openItem(
                                io.ymusic.dynamicengine.yt.YtFeedItem(
                                    kind = io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL,
                                    id = url,
                                    title = title,
                                    channelId = url,
                                    url = url,
                                ),
                            )
                        },
                    )
                }
                songActions.Dialogs()
                io.ymusic.ui.server.ServerAddToPlaylistHost(serverPlaylists)
                DownloadDialogHost(graph, pendingDownload) { pendingDownload = null }
                QuickDownloadHost(graph, pendingQuickDownload) { pendingQuickDownload = null }
                QuickDownloadHost(graph, pendingFormatDownload?.first, pendingFormatDownload?.second) { pendingFormatDownload = null }
                YtPlaylistHost(graph, ytPlaylistRequest) { ytPlaylistRequest = null }
            }
            // Last, so messages land over everything — the shell, Now Playing — whichever screen is up.
            Box(Modifier.fillMaxSize()) {
                val snackbarLift = if (nowPlayingOpen) 0.dp else with(LocalDensity.current) { miniHeightPx.toDp() }
                SnackbarHost(
                    snackbarHostState,
                    Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = snackbarLift),
                ) { data -> SwipeableSnackbar(data) }
            }
        }
    }
}

/** A snackbar the user can swipe away, either direction. */
@Composable
private fun SwipeableSnackbar(data: SnackbarData) {
    key(data) {
        val swipeState = rememberSwipeToDismissBoxState()
        LaunchedEffect(swipeState.currentValue) {
            if (swipeState.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
        }
        SwipeToDismissBox(swipeState, backgroundContent = {}) { Snackbar(data) }
    }
}

/** The pages' chips: YouTube's one feed of videos, then YouTube Music's ([music]), with Recommended and Top tracks
 *  built from local play. [key] is what a restart resumes by: fixed, shared with the Rust app, never renamed. */
enum class DiscoverTab(val key: String, val label: StringResource, val music: Boolean = true) {
    Home("home", Res.string.discover_for_you, music = false),
    MusicHome("music_home", Res.string.discover_for_you),
    Explore("explore", Res.string.ytmusic_tab_explore),
    NewReleases("new_releases", Res.string.ytmusic_tab_new_releases),
    Charts("charts", Res.string.ytmusic_tab_charts),
    Music("music", Res.string.tab_music),
    Recommended("recommended", Res.string.tab_recommended),
    TopTracks("top_tracks", Res.string.tab_top_tracks),
}

/** A guest keeps no YouTube play history: no Top tracks. */
internal fun discoverTabsFor(graph: AppGraph): List<DiscoverTab> =
    DiscoverTab.entries.filter { !graph.guest || it != DiscoverTab.TopTracks }

/** The Home chips, scrolling sideways; the picked one scrolls into view. */
@Composable
internal fun DiscoverTabRow(
    selected: DiscoverTab,
    tabs: List<DiscoverTab> = DiscoverTab.entries,
    onSelect: (DiscoverTab) -> Unit,
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(selected) {
        val i = tabs.indexOf(selected)
        if (i >= 0) listState.animateScrollToItem((i - 1).coerceAtLeast(0))
    }
    androidx.compose.foundation.lazy.LazyRow(
        Modifier.fillMaxWidth().chromeTinted(LocalScrollHost.current).listKeyboardNavigation(ListOrientation.Horizontal),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs.size) { i ->
            val t = tabs[i]
            io.sonora.core.design.TabPill(stringResource(t.label), selected = t == selected) { onSelect(t) }
        }
    }
}

@Composable
private fun DiscoverFeed(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    tab: DiscoverTab,
    localeEpoch: Int,
    loginEpoch: Int,
    sessions: MutableMap<String, FeedSession>,
    scope: kotlinx.coroutines.CoroutineScope,
    onOpen: ((io.ymusic.dynamicengine.yt.YtFeedItem) -> Unit)? = null,
    onDeeplink: ((link: String, title: String?) -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
) {
    run {
        // Recommended and Top tracks cost no network and grow as the user plays, so they rebuild
        // on every visit on a scope that dies with the tab instead of freezing the first read.
        val localScope = rememberCoroutineScope()
        val localFeed = tab == DiscoverTab.Recommended || tab == DiscoverTab.TopTracks
        // Cached per tab (and on the app scope): coming back to the tab — or back from
        // search / a detail page — shows the feed as it was, no reload. Re-keyed on loginEpoch so a
        // sign-in/out rebuilds the feed under the new (personalized/anonymous) identity.
        val session = remember(tab, localeEpoch, loginEpoch) {
            if (localFeed) {
                FeedSession(localScope, graph.logger?.fork(tab.name)) {
                    when (tab) {
                        DiscoverTab.TopTracks -> YtFeedPage(
                            sections = listOf(
                                YtSection(items = graph.playHistory?.youtubeTopChart().orEmpty()),
                            ),
                        )
                        else -> graph.engines.getRecommendedFeed()
                    }
                }.also { it.pager.refresh() }
            } else {
                sessions.getOrPut(tab.name) {
                    val log = graph.logger?.fork(tab.name)
                    val home: suspend (String?, Boolean) -> YtFeedPage = { continuation, refresh ->
                        val page = graph.engines.extractHomeFeed(continuation = continuation, logger = log, refresh = refresh)
                        // Home is a music app's front door: music first (per section —
                        // reordering across sections would tear headers off their items).
                        page.copy(sections = page.sections.map { it.copy(items = rankMusicFirst(it.items)) })
                    }
                    FeedSession(
                        scope,
                        log,
                        reloadFetch = { continuation ->
                            when (tab) {
                                DiscoverTab.Music -> graph.engines.extractTrendingMusicFeed(logger = log, refresh = true)
                                DiscoverTab.Home -> home(continuation, true)
                                DiscoverTab.MusicHome -> graph.engines.extractMusicHome(continuation, log, refresh = true)
                                else -> musicFeed(graph, tab, continuation, log)
                            }
                        },
                    ) { continuation ->
                        when (tab) {
                            // The region's music charts — one page, no continuation ever arrives.
                            // Fresh each session: the engine's day-long copy outlives YouTube's signed art URLs.
                            DiscoverTab.Music -> graph.engines.extractTrendingMusicFeed(logger = log, refresh = true)
                            DiscoverTab.Home -> home(continuation, false)
                            else -> musicFeed(graph, tab, continuation, log)
                        }
                    }.also { it.pager.refresh() }
                }
            }
        }
        val removeFromTopTracks: ((YtFeedItem) -> Unit)? =
            if (tab == DiscoverTab.TopTracks) {
                { item ->
                    localScope.launch {
                        graph.playHistory?.deleteYoutube(item.id)
                        session.pager.reload()
                    }
                }
            } else {
                null
            }
        CompositionLocalProvider(LocalRemoveFromTopTracks provides removeFromTopTracks) {
            io.sonora.ui.youtube.ExploreFeed(
                session.pager,
                coordinator,
                emptyMessage = stringResource(
                    when (tab) {
                        DiscoverTab.Music -> Res.string.discover_no_trending
                        DiscoverTab.Recommended -> Res.string.discover_no_recommendations
                        DiscoverTab.TopTracks -> Res.string.discover_no_top_tracks
                        DiscoverTab.Explore -> Res.string.ytmusic_explore_empty
                        DiscoverTab.MusicHome, DiscoverTab.NewReleases, DiscoverTab.Charts -> Res.string.ytmusic_home_empty
                        DiscoverTab.Home -> Res.string.discover_no_anonymous_home
                    },
                ),
                emptyAction = if (tab == DiscoverTab.Home && onSearch != null) {
                    EmptyAction(stringResource(Res.string.search_videos), onSearch)
                } else {
                    null
                },
                onOpen = onOpen,
                onPlayItem = if (tab == DiscoverTab.TopTracks) {
                    { tapped ->
                        val videos = (session.pager.state.value as? Pager.State.Ready)
                            ?.sections.orEmpty()
                            .flatMap { it.items }
                            .filter { it.kind == YtFeedItem.KIND_VIDEO }
                        coordinator.playAll(
                            videos,
                            startIndex = videos.indexOfFirst { it.id == tapped.id }.coerceAtLeast(0),
                        )
                    }
                } else {
                    null
                },
                topContent = if (tab == DiscoverTab.Home || tab == DiscoverTab.MusicHome || tab == DiscoverTab.Music) {
                    { YtShowcase(session.pager, coordinator, onOpen = onOpen) }
                } else {
                    null
                },
                listState = session.listState,
                onDeeplink = onDeeplink,
            )
        }
    }
}

/** A YouTube Music feed among the Home chips. */
internal suspend fun musicFeed(graph: AppGraph, tab: DiscoverTab, continuation: String?, log: kmpcommon.log.Logger?): YtFeedPage = when (tab) {
    DiscoverTab.Explore -> graph.engines.extractMusicExplore(continuation, log)
    DiscoverTab.NewReleases -> graph.engines.extractMusicNewReleases(continuation, log)
    DiscoverTab.Charts -> graph.engines.extractMusicCharts(continuation, log)
    else -> graph.engines.extractMusicHome(continuation, log)
}

/** A fact line without the [byline] it opens with, which the slide already shows; null when nothing else is left. */
private fun String.withoutByline(byline: String?): String? =
    (if (byline != null && startsWith(byline)) removePrefix(byline).trimStart(' ', '·', '•') else this).takeIf { it.isNotBlank() }

/** The videos a feed's showcase of [count] shows. */
internal fun showcaseVideos(sections: List<YtSection>, count: Int): List<YtFeedItem> =
    sections.flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO }.distinctBy { it.id }.take(count)

/** The feed's [Showcase]: its first [count] videos, Play keeping them as the queue, Share and the heart. */
@Composable
internal fun YtShowcase(pager: Pager, coordinator: PlaybackCoordinator, count: Int = 10, onOpen: ((YtFeedItem) -> Unit)?) {
    val state by pager.state.collectAsStateWithLifecycle()
    val ready = state as? Pager.State.Ready ?: return
    val videos = remember(ready.sections, count) { showcaseVideos(ready.sections, count) }
    val share = LocalShareYoutube.current
    Showcase(videos, busy = false, atTop = true) { video ->
        val byline = video.channelTitle ?: video.subtitleLine1
        val mark = rememberItemMark(coordinator, video.id.takeIf { it.isNotEmpty() }?.let(io.sonora.core.spi.YouTubeSource::trackUri))
        ShowcaseSlide(
            title = video.title,
            subtitle = byline,
            facts = listOfNotNull(
                video.subtitleLine1.takeIf { it != byline }?.let { ShowcaseFact(it) },
                video.subtitleLine2?.withoutByline(byline)?.let { ShowcaseFact(it) },
                video.duration?.let { ShowcaseFact(it, ShowcaseFactKind.Duration) },
            ),
            onOpen = { onOpen?.invoke(video) ?: coordinator.playNow(video) },
            primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = {
                coordinator.playAll(videos, videos.indexOf(video))
            }),
            secondary = share?.let { s -> ShowcaseAction(Symbols.Outlined.Share, stringResource(Res.string.cd_share), onClick = { s(YtFeedItem.KIND_VIDEO, video.id) }) },
            favorite = mark.liked?.let { ShowcaseFavorite(it, mark.toggleLike) },
            art = video.thumbs.lastOrNull()?.url,
            wide = true,
        ) { ThumbImage(video.thumbs, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.OndemandVideo, 48.dp) } }
    }
}

@Composable
private fun ComingSoon(section: AppSection) {
    CenteredBox {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(section.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(Res.string.coming_soon, stringResource(section.label)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Takes no height and shows nothing while [hide], yet stays composed: the mini player keeps its video surface. */
private fun Modifier.hidden(hide: Boolean): Modifier = if (!hide) {
    this
} else {
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, 0) {}
    }
}

/** The on-screen keyboard is up, or on its way. */
@Composable
internal fun keyboardOpen(): Boolean {
    val ime = WindowInsets.ime
    val density = LocalDensity.current
    val open by remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }
    return open
}

/** The part of [WindowInsets.safeDrawing]'s bottom that only the keyboard takes. */
@Composable
private fun keyboardOverlap(): Dp {
    val density = LocalDensity.current
    val withKeyboard = WindowInsets.safeDrawing.getBottom(density)
    val withoutKeyboard = WindowInsets.systemBars.union(WindowInsets.displayCutout).getBottom(density)
    return with(density) { (withKeyboard - withoutKeyboard).coerceAtLeast(0).toDp() }
}
