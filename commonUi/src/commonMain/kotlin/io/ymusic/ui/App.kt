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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import io.ymusic.download.DownloadFormat
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.YtLinkTarget
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.dynamicengine.yt.extractHomeFeed
import io.ymusic.dynamicengine.yt.extractMusicBrowse
import io.ymusic.dynamicengine.yt.extractMusicCharts
import io.ymusic.dynamicengine.yt.extractMusicExplore
import io.ymusic.dynamicengine.yt.extractMusicHome
import io.ymusic.dynamicengine.yt.extractMusicNewReleases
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
import io.ymusic.ui.resources.coming_soon
import io.ymusic.ui.resources.dialog_undo
import io.ymusic.ui.resources.discover_for_you
import io.ymusic.ui.resources.discover_no_anonymous_home
import io.ymusic.ui.resources.discover_no_recommendations
import io.ymusic.ui.resources.discover_no_top_tracks
import io.ymusic.ui.resources.discover_no_trending
import io.ymusic.ui.resources.discover_yt_music
import io.ymusic.ui.resources.link_open_failed
import io.ymusic.ui.resources.link_queued_last
import io.ymusic.ui.resources.link_queued_next
import io.ymusic.ui.resources.link_unsupported
import io.ymusic.ui.resources.mixed_playlist_label
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_song_not_found
import io.ymusic.ui.resources.search_everywhere_hint
import io.ymusic.ui.resources.search_videos
import io.ymusic.ui.resources.section_catalogue
import io.ymusic.ui.resources.section_connect
import io.ymusic.ui.resources.section_discover
import io.ymusic.ui.resources.section_donate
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
import io.ymusic.ui.resources.section_yt_music
import io.ymusic.ui.resources.shell_more
import io.ymusic.ui.resources.shell_tab_home
import io.ymusic.ui.resources.shell_tab_library
import io.ymusic.ui.resources.shell_tab_search
import io.ymusic.ui.resources.showcase_radio
import io.ymusic.ui.resources.signin_button
import io.ymusic.ui.resources.smart_desc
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
    YtMusic("ytmusic", Res.string.section_yt_music, Symbols.Default.PlayCircleOutline, 0),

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
    Catalogue("catalogue", Res.string.section_catalogue, Symbols.Outlined.Palette, 1),
    Donate("donate", Res.string.section_donate, Symbols.Outlined.FavoriteBorder, 2),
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
fun App(graph: AppGraph, catalogue: (@Composable () -> Unit)? = null) {
    App(graph, rememberStartSection(graph), catalogue)
}

private val QueueActions = setOf(LinkAction.QUEUE_NEXT, LinkAction.QUEUE_LAST)

private val DownloadActions = setOf(LinkAction.DOWNLOAD, LinkAction.DOWNLOAD_M4A, LinkAction.DOWNLOAD_MP3)

/** The sections a restart resumes; anything else (Settings, Downloads, …) resumes the last of these. */
private val ResumableSections = setOf(
    AppSection.Discover, AppSection.Library, AppSection.YtLibrary, AppSection.LocalHome, AppSection.Server, AppSection.MergedHome, AppSection.MergedLibrary,
)

/** The section state a shell hands to [App]: starts on the last resumable section the user had open. */
@Composable
fun rememberStartSection(graph: AppGraph): androidx.compose.runtime.MutableState<AppSection> = rememberSaveable {
    val saved = graph.settings.flow(AppSettings.lastSection).value
    mutableStateOf(ResumableSections.firstOrNull { it.key == saved } ?: AppSection.Discover)
}

/** [sectionState] hoisted for tests and for shells that deep-link from platform surfaces (a
 *  download notification tap lands on Downloads): flipping it is exactly what a drawer selection
 *  does (on touch platforms the drawer edge-swipes open over ANY screen, which a headless jvm rig
 *  can't drive). [catalogue] is the dev "UI catalogue" screen; shells pass it only in debug builds
 *  so a release binary never references [CatalogueScreen] and the shrinker drops it. */
@Composable
fun App(
    graph: AppGraph,
    sectionState: androidx.compose.runtime.MutableState<AppSection>,
    catalogue: (@Composable () -> Unit)? = null,
) {
    val tag by graph.uiLanguage.collectAsStateWithLifecycle()
    val themePref by remember(graph) { graph.settings.flow(AppSettings.theme) }.collectAsStateWithLifecycle()
    val accentPref by remember(graph) { graph.settings.flow(AppSettings.themeAccent) }.collectAsStateWithLifecycle()
    val presetAccentPref by remember(graph) { graph.settings.flow(AppSettings.themePresetAccent) }.collectAsStateWithLifecycle()
    val fromArtwork by remember(graph) { graph.settings.flow(AppSettings.themeFromArtwork) }.collectAsStateWithLifecycle()
    val fromWallpaper by remember(graph) { graph.settings.flow(AppSettings.themeFromWallpaper) }.collectAsStateWithLifecycle()
    val artworkSeed by rememberArtworkSeed(graph.player, graph.imageLoader, themePref == MaterialYouTheme && fromArtwork, graph.logger?.fork("theme"))
    val wallpaperSeed = remember(graph, fromWallpaper) { if (fromWallpaper) graph.systemAccent?.invoke() else null }
    val palette = animatedPalette(
        designPaletteFor(themePref, androidx.compose.foundation.isSystemInDarkTheme(), accentPref, presetAccentPref, artworkSeed ?: wallpaperSeed),
    )
    var section by sectionState
    LaunchedEffect(graph.settings) {
        snapshotFlow { sectionState.value }
            .filter { it in ResumableSections }
            .collect { graph.settings.put(AppSettings.lastSection, it.key) }
    }
    key(tag) {
        val direction = if (isRtlLanguage(Locale.current.language)) LayoutDirection.Rtl else LayoutDirection.Ltr
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            YMusicTheme(palette) {
                val platformUriHandler = LocalUriHandler.current
                val uriHandler = remember(platformUriHandler) { SafeUriHandler(platformUriHandler, graph.logger?.fork("uri-handler")) }
                val swipeRight by remember(graph) { graph.settings.flow(AppSettings.swipeRight) }.collectAsStateWithLifecycle()
                val swipeLeft by remember(graph) { graph.settings.flow(AppSettings.swipeLeft) }.collectAsStateWithLifecycle()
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
                    LocalSwipeSetting provides SwipeSetting(SwipeAction.of(swipeRight), SwipeAction.of(swipeLeft)),
                    LocalImageLoader provides graph.imageLoader,
                    LocalRefreshRequests provides graph.refreshRequests,
                    LocalSyncPolicy provides remember(syncMode, syncLast) { SyncPolicy(SyncMode.of(syncMode), syncLast.toLongOrNull()) },
                    LocalUriHandler provides uriHandler,
                ) {
                    AppRoot(graph, section, catalogue, uriFailures = uriHandler.failures, onSection = { section = it })
                }
            }
        }
    }
}

/** App-wide reload requests (desktop F5/Cmd+R) — the composed feed surface collects and refetches.
 *  Null outside the app shell. */
internal val LocalRefreshRequests = compositionLocalOf<kotlinx.coroutines.flow.Flow<Unit>?> { null }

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

/** Height of the mini player overlaid on the screens' bottom edge (0 when hidden or docked below them):
 *  scrolling content adds it as bottom padding so its last rows can scroll clear of the bar. */
internal val LocalMiniPlayerInset = compositionLocalOf { 0.dp }

/**
 * One pushed navigation layer. Each layer OWNS its screen state (loaded feed, scroll position,
 * query…) so lower layers survive intact under pushed ones — back always lands where the user
 * left, e.g. search results stay loaded while a result's detail page is open above them.
 */
private sealed interface AppLayer {
    class Search(val session: SearchSession) : AppLayer

    class LibrarySearch(val session: LibrarySearchSession) : AppLayer

    class Playlist(val session: PlaylistSession) : AppLayer

    class Channel(val session: ChannelSession) : AppLayer

    /** A generic "/feed/…" page (account history / all playlists) — plain feed, no detail chrome. */
    class Feed(val session: FeedDetailSession) : AppLayer

    class MusicBrowse(val session: MusicBrowseSession) : AppLayer

    /** Download a playlist's videos — shares the playlist page's pager, so it owns nothing to close. */
    class PlaylistDownload(val session: PlaylistDownloadSession) : AppLayer

    /** A playlist of songs from any source ([io.ymusic.ui.playhistory.MixedPlaylistStore]). */
    class MixedPlaylist(val id: Long) : AppLayer

    /** A smart playlist over several sources. */
    class SmartPlaylist(val id: Long) : AppLayer

    /** The YouTube sign-in browser. Holds its [LoginWebViewState] so the back gesture can walk the
     *  page's own history (canGoBack) before popping the layer. */
    /** [switchAccount]: the browser opens YouTube's channel switcher instead of sign-in — no cookie
     *  polling; CLOSING the layer is the completion signal (popLayer refreshes session+account). */
    class Login(val state: LoginWebViewState, val switchAccount: Boolean = false) : AppLayer

    /** The in-app browser on YouTube where the user clears a "captcha" bot challenge. No cookie gate:
     *  closing it is completion — popLayer refreshes the session, then runs every caller's [retries]. */
    class Verify(val state: LoginWebViewState, val retries: MutableList<() -> Unit>) : AppLayer
}

/** The layer's scope logger, the parent for anything opened on top of it (null = the root). */
private val AppLayer.log: kmpcommon.log.Logger?
    get() = when (this) {
        is AppLayer.Search -> session.log
        is AppLayer.Playlist -> session.log
        is AppLayer.Channel -> session.log
        is AppLayer.Feed -> session.log
        is AppLayer.MusicBrowse -> session.log
        is AppLayer.LibrarySearch, is AppLayer.Login, is AppLayer.Verify, is AppLayer.PlaylistDownload, is AppLayer.MixedPlaylist, is AppLayer.SmartPlaylist -> null
    }

/** Tells the player whether the picture is on screen. */
@Composable
private fun PictureHidden(graph: AppGraph, hidden: Boolean) {
    SideEffect { graph.pip.pictureHidden.value = hidden }
}

@Composable
private fun AppRoot(
    graph: AppGraph,
    section: AppSection,
    catalogue: (@Composable () -> Unit)?,
    uriFailures: Flow<String>,
    onSection: (AppSection) -> Unit,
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
        val serverAccountFlow = remember(graph) { io.ymusic.ui.server.ServerSettings.accountFlow(graph.settings) }
        val serverAccount by serverAccountFlow.collectAsStateWithLifecycle(io.ymusic.ui.server.ServerSettings.account(graph.settings))
        val serversFlow = remember(graph) { io.ymusic.ui.server.ServerSettings.accountsFlow(graph.settings) }
        val servers by serversFlow.collectAsStateWithLifecycle(io.ymusic.ui.server.ServerSettings.accounts(graph.settings))
        var reportingProblem by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(graph) { io.ymusic.ui.server.ServerSettings.migrate(graph.settings) }
        val sourceKey by remember(graph) { graph.settings.flow(AppSettings.source) }.collectAsStateWithLifecycle()
        val source = AppSource.of(sourceKey)?.takeIf { it != AppSource.Local || graph.mediaStore != null }
            ?: if (serverAccount != null) AppSource.Server else AppSource.YouTube
        var serverPage by rememberSaveable { mutableStateOf(ServerPage.Home) }
        var podcastPage by rememberSaveable { mutableStateOf(PodcastTab.Home) }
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
        if (catalogue == null) {
            LaunchedEffect(section) {
                if (section == AppSection.Catalogue) onSection(AppSection.Discover)
            }
        }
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
        // YT Music's per-tab feed cache — same lifetime/locale rules as Discover's above.
        val ytMusicSessions = remember { mutableMapOf<YtMusicTab, FeedSession>() }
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
            ytMusicSessions.values.forEach { it.close() }
            ytMusicSessions.clear()
        }
        // Each section retains its OWN layer stack: the drawer switches sections laterally — no
        // push, no clear — so Discover's search/results/detail pages survive a trip through
        // Library and are exactly where the user left them on return. The stacks never mix:
        // AppLayer.Search is YouTube search and only ever lives in Discover's stack (Library's
        // future search is a different, local-files flow).
        val sectionLayers = remember { mutableMapOf<AppSection, androidx.compose.runtime.snapshots.SnapshotStateList<AppLayer>>() }
        val layers = sectionLayers.getOrPut(section) { mutableStateListOf() }
        val sectionStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        // Navigation is url-driven: every openable target carries an engine-composed app link
        // (item.url / tab.url / a shelf CTA's deeplink) that the app routes on and round-trips
        // verbatim — the tapped item itself only seeds the header while the page loads.
        // The parent trail for a newly opened layer: the layer it was opened FROM, else the root.
        // Resolved per open (the stack top changes between opens), never captured once.
        fun parentLog() = layers.lastOrNull()?.log ?: graph.logger
        val openItem: (io.ymusic.dynamicengine.yt.YtFeedItem) -> Unit = { item ->
            val url = item.url
            if (url != null) {
                // Music album/artist/playlist cards carry an engine-composed "/ytmusic/browse?…" link
                // served by the WEB_REMIX music client — a different surface from the WEB
                // playlist/channel pages, so it routes to its own detail layer.
                if (url.startsWith(MusicBrowsePrefix)) {
                    // A music artist reuses the YouTube channel screen (no tab row — a music browse
                    // returns no pageTabs), fetching via ytmusic/browse; albums/playlists get the
                    // playlist-style music detail.
                    if (item.kind == io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL) {
                        layers.add(
                            AppLayer.Channel(
                                ChannelSession(graph, scope, item, initialUrl = url, parentLog = parentLog()) { u, c, l ->
                                    graph.engines.extractMusicBrowse(u, c, logger = l)
                                },
                            ),
                        )
                    } else {
                        layers.add(AppLayer.MusicBrowse(MusicBrowseSession(graph, scope, url, item, parentLog())))
                    }
                } else {
                    when (item.kind) {
                        io.ymusic.dynamicengine.yt.YtFeedItem.KIND_PLAYLIST ->
                            layers.add(AppLayer.Playlist(PlaylistSession(graph, scope, url, item, parentLog())))
                        io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL ->
                            layers.add(AppLayer.Channel(ChannelSession(graph, scope, item, initialUrl = url, parentLog = parentLog())))
                    }
                }
            }
        }
        // Engine-composed deeplinks (a shelf's "View all"): the link decides the surface, the
        // header title seeds the page while it loads.
        fun openDeeplinkIn(stack: MutableList<AppLayer>, link: String, title: String?) {
            val seed = { kind: String ->
                io.ymusic.dynamicengine.yt.YtFeedItem(kind = kind, id = link, title = title.orEmpty(), url = link)
            }
            if (link.startsWith(MusicBrowsePrefix)) {
                stack.add(
                    AppLayer.MusicBrowse(
                        MusicBrowseSession(graph, scope, link, seed(io.ymusic.dynamicengine.yt.YtFeedItem.KIND_PLAYLIST), parentLog()),
                    ),
                )
            } else when (val target = parseDeeplink(link)) {
                is Deeplink.Playlist -> stack.add(
                    AppLayer.Playlist(
                        PlaylistSession(graph, scope, target.url, seed(io.ymusic.dynamicengine.yt.YtFeedItem.KIND_PLAYLIST), parentLog()),
                    ),
                )
                is Deeplink.Channel -> stack.add(
                    AppLayer.Channel(
                        ChannelSession(
                            graph,
                            scope,
                            seed(io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL),
                            initialUrl = target.url,
                            parentLog = parentLog(),
                        ),
                    ),
                )
                is Deeplink.Feed -> stack.add(
                    AppLayer.Feed(FeedDetailSession(graph, scope, target.url, title, parentLog())),
                )
                null -> Unit // an older app meeting a newer bundle's scheme — the CTA is inert
            }
        }
        val openDeeplink: (String, String?) -> Unit = { link, title -> openDeeplinkIn(layers, link, title) }
        // Search is single-instance (Android's SINGLE_TOP + BRING_TO_FRONT): reopening search from
        // anywhere raises the existing layer — with its query, results and scroll — to the top
        // instead of stacking a fresh one.
        val openSearch: () -> Unit = {
            val existing = layers.indexOfFirst { it is AppLayer.Search }
            when {
                existing >= 0 && existing == layers.lastIndex -> Unit // already on top
                existing >= 0 -> layers.add(layers.removeAt(existing))
                else -> layers.add(AppLayer.Search(SearchSession.youtube(graph, scope)))
            }
        }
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
        // Only while the tab row shows: a pushed page or Now Playing covers it.
        if (section == AppSection.Discover && layers.isEmpty() && !nowPlayingOpen) {
            DisposableEffect(discoverTabs) {
                val remove = GlobalShortcutActions.pushTabHandler { i ->
                    discoverTabs.getOrNull(i - 1)?.let { discoverTab = it; true } ?: false
                }
                onDispose { remove() }
            }
        }
        // YT Music's search (its own stack): a music SearchSession over ytmusic/search, single-instance
        // the same way.
        val openMusicSearch: () -> Unit = {
            val existing = layers.indexOfFirst { it is AppLayer.Search }
            when {
                existing >= 0 && existing == layers.lastIndex -> Unit
                existing >= 0 -> layers.add(layers.removeAt(existing))
                else -> layers.add(AppLayer.Search(SearchSession.music(graph, scope)))
            }
        }
        // A playlist's download page, over its pager; null where there is no download service.
        val openPlaylistDownload: ((title: String, pager: Pager) -> Unit)? = graph.downloads?.let {
            { title, pager -> layers.add(AppLayer.PlaylistDownload(PlaylistDownloadSession(title, pager, graph.quickDownload.value))) }
        }
        // What a SignInResolver caller resumes after the sign-in browser's gate passes.
        var afterSignIn by remember { mutableStateOf<(() -> Unit)?>(null) }
        val popLayer: () -> Unit = popLayer@{
            val top = layers.removeLastOrNull() ?: return@popLayer
            when (top) {
                is AppLayer.Search -> top.session.close()
                is AppLayer.Playlist -> top.session.close()
                is AppLayer.Channel -> top.session.close()
                is AppLayer.Feed -> top.session.close()
                is AppLayer.MusicBrowse -> top.session.close()
                is AppLayer.LibrarySearch, is AppLayer.Login, is AppLayer.Verify, is AppLayer.PlaylistDownload, is AppLayer.MixedPlaylist, is AppLayer.SmartPlaylist -> Unit
            }
            if (top is AppLayer.Login) afterSignIn = null
            // Closing the account-switcher browser IS its completion (no cookie gate flips while
            // switching): refresh session + account + feeds under whatever identity was picked.
            if (top is AppLayer.Login && top.switchAccount) accountController.onLoginComplete()
            if (top is AppLayer.Verify) {
                val retries = top.retries.toList()
                accountController.onCaptchaVerified { retries.forEach { it() } }
            }
        }
        // The YouTube sign-in browser — single-instance like search: reopening (from the Account tab
        // preface or a future gated action like Subscribe) raises the existing layer.
        val openLogin: () -> Unit = {
            val existing = layers.indexOfFirst { it is AppLayer.Login }
            when {
                existing >= 0 && existing == layers.lastIndex -> Unit
                existing >= 0 -> layers.add(layers.removeAt(existing))
                else -> layers.add(AppLayer.Login(LoginWebViewState()))
            }
        }
        // The account switcher — same single Login slot (login and switcher never stack).
        val openSwitchAccount: () -> Unit = {
            val existing = layers.indexOfFirst { it is AppLayer.Login }
            when {
                existing >= 0 && existing == layers.lastIndex -> Unit
                existing >= 0 -> layers.add(layers.removeAt(existing))
                else -> layers.add(AppLayer.Login(LoginWebViewState(), switchAccount = true))
            }
        }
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
                val existing = layers.indexOfFirst { it is AppLayer.Verify }
                when {
                    existing >= 0 -> {
                        (layers[existing] as AppLayer.Verify).retries += retry
                        if (existing != layers.lastIndex) layers.add(layers.removeAt(existing))
                    }
                    else -> layers.add(AppLayer.Verify(LoginWebViewState(), mutableListOf(retry)))
                }
            }
        } else {
            CaptchaResolver(Res.string.signin_button) { _ ->
                graph.pip.nowPlayingOpen.value = false
                nowPlayingPeeking = false
                openLogin()
            }
        }
        // Library's own search flow (local files, filter-as-you-type) — a different surface from
        // YouTube search, single-instance within Library's stack the same way.
        val openLibrarySearch: () -> Unit = {
            val store = graph.mediaStore
            if (store != null) {
                val existing = layers.indexOfFirst { it is AppLayer.LibrarySearch }
                when {
                    existing >= 0 && existing == layers.lastIndex -> Unit
                    existing >= 0 -> layers.add(layers.removeAt(existing))
                    else -> layers.add(AppLayer.LibrarySearch(LibrarySearchSession(store)))
                }
            }
        }
        val phoneShell = !usesRail
        val sourceSearch: (() -> Unit)? = when (source) {
            AppSource.YouTube -> openSearch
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
        val activeSourcesStored by remember(graph) { graph.settings.flow(AppSettings.activeSources) }.collectAsStateWithLifecycle()
        val allSourceKeys = buildList {
            add(AppSource.YouTube.key)
            if (graph.mediaStore != null) add(AppSource.Local.key)
            add(AppSource.Podcasts.key)
            servers.forEach { add(serverSourceKey(it)) }
        }
        val activeKeys = activeSourceKeys(activeSourcesStored).filter { it in allSourceKeys }.ifEmpty { allSourceKeys }.toSet()
        val mergedHome = activeKeys.size > 1
        val sourceHome = if (mergedHome) AppSection.MergedHome else homeSection(source, graph.guest)
        val highlightedTab: ShellTab = when {
            section == AppSection.Search -> ShellTab.Search
            section == AppSection.MergedHome -> ShellTab.Home
            section == AppSection.MergedLibrary -> ShellTab.Library
            layers.lastOrNull().let { it is AppLayer.Search || it is AppLayer.LibrarySearch } -> ShellTab.Search
            section == AppSection.Server && source == AppSource.Server -> when (serverPage) {
                ServerPage.Home -> ShellTab.Home
                ServerPage.Library -> ShellTab.Library
                ServerPage.Search -> ShellTab.Search
            }
            section == AppSection.Podcasts && source == AppSource.Podcasts -> when (podcastPage) {
                PodcastTab.Home -> ShellTab.Home
                PodcastTab.Library -> ShellTab.Library
                PodcastTab.Search -> ShellTab.Search
            }
            section == sourceHome -> ShellTab.Home
            mergedHome && section == homeSection(source, graph.guest) -> ShellTab.Home
            section == librarySection(source) -> ShellTab.Library
            else -> ShellTab.More
        }
        // The "Search "q" online" hand-off: jump to Discover and run q as a YouTube search there,
        // reusing Discover's single search layer (its stack, not Library's).
        val searchOnline: (String) -> Unit = { q ->
            onSection(AppSection.Discover)
            val discover = sectionLayers.getOrPut(AppSection.Discover) { mutableStateListOf() }
            val existing = discover.indexOfFirst { it is AppLayer.Search }
            val layer = if (existing >= 0) {
                discover.removeAt(existing) as AppLayer.Search
            } else {
                AppLayer.Search(SearchSession.youtube(graph, scope))
            }
            layer.session.apply {
                field = androidx.compose.ui.text.input.TextFieldValue(q)
                submitted = q
                editing = false
                filterParams = null
                pager.refresh()
            }
            discover.add(layer)
        }
        // Outside links (youtube.com / youtu.be / the app's own scheme): the engine says what each
        // opens; pages land on Discover's stack, a video starts playing in Now Playing.
        val linkUnsupported = stringResource(Res.string.link_unsupported)
        val linkQueuedNext = stringResource(Res.string.link_queued_next)
        val linkQueuedLast = stringResource(Res.string.link_queued_last)
        val latestOnSection by androidx.compose.runtime.rememberUpdatedState(onSection)
        fun openPage(link: String) {
            graph.pip.nowPlayingOpen.value = false
            latestOnSection(AppSection.Discover)
            openDeeplinkIn(sectionLayers.getOrPut(AppSection.Discover) { mutableStateListOf() }, link, null)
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
        var searchReturn by remember { mutableStateOf<AppSection?>(null) }
        val closeSearch: () -> Unit = { onSection(searchReturn ?: sourceHome) }
        var sourcesReturn by remember { mutableStateOf<AppSection?>(null) }
        val openSources: () -> Unit = {
            if (section != AppSection.Sources) sourcesReturn = section
            onSection(AppSection.Sources)
        }
        fun openTab(tab: ShellTab, from: AppSource, merged: Boolean = mergedHome) {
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
                    if (from == AppSource.Podcasts) podcastPage = if (tab == ShellTab.Home) PodcastTab.Home else PodcastTab.Library
                    if (target == section && highlightedTab == tab) sectionLayers[target]?.clear()
                    onSection(target)
                }
                ShellTab.Search -> {
                    if (section != AppSection.Search) searchReturn = section
                    onSection(AppSection.Search)
                }
                ShellTab.More -> onSection(AppSection.More)
            }
        }
        val pickSource: (AppSource) -> Unit = { picked ->
            pickingSource = false
            scope.launch {
                graph.settings.put(AppSettings.source, picked.key)
            }
            openTab(if (highlightedTab == ShellTab.Library) ShellTab.Library else ShellTab.Home, picked, merged = false)
        }
        // The hotkey lands in the input even over submitted results (the results bar takes no typing).
        val hotkeySearch: () -> Unit = {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            openTab(ShellTab.Search, source)
            (layers.lastOrNull() as? AppLayer.Search)?.session?.editing = true
        }
        // YT Music keeps its own search; every other section hands voice to Discover's YouTube search.
        val voiceSearch: () -> Unit = {
            graph.pip.nowPlayingOpen.value = false
            nowPlayingPeeking = false
            val target = if (section == AppSection.YtMusic) AppSection.YtMusic else AppSection.Discover
            onSection(target)
            val stack = sectionLayers.getOrPut(target) { mutableStateListOf() }
            val existing = stack.indexOfFirst { it is AppLayer.Search }
            val layer = if (existing >= 0) {
                stack.removeAt(existing) as AppLayer.Search
            } else if (target == AppSection.YtMusic) {
                AppLayer.Search(SearchSession.music(graph, scope))
            } else {
                AppLayer.Search(SearchSession.youtube(graph, scope))
            }
            layer.session.editing = true
            layer.session.voicePending = true
            stack.add(layer)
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
            sectionLayers[AppSection.Library]?.clear()
            onSection(AppSection.Library)
        }
        fun goToLibraryGroup(kind: LibraryGroupKind, song: io.ymusic.mediastore.model.MediaStoreItem) {
            val name = when (kind) {
                LibraryGroupKind.Artist -> song.artist
                LibraryGroupKind.Album -> song.album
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
        val latestOpenItem by rememberUpdatedState(openItem)
        val latestLayers by rememberUpdatedState(layers)
        LaunchedEffect(coordinator) {
            coordinator.goTo.collect { request ->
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
                        latestOpenItem(
                            io.ymusic.dynamicengine.yt.YtFeedItem(
                                kind = io.ymusic.dynamicengine.yt.YtFeedItem.KIND_CHANNEL,
                                id = request.url,
                                title = request.title,
                                channelId = request.url,
                                url = request.url,
                            ),
                        )
                    }
                    is GoToRequest.SmartPlaylist -> latestLayers.add(AppLayer.SmartPlaylist(request.id))
                    is GoToRequest.ServerSong -> scope.launch {
                        val reveal = try {
                            serverReveal(coordinator, request)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            graph.logger?.fork("go-to")?.log(Logger.Level.WARN, "server song lookup failed", e)
                            showSnackbar(getString(io.ymusic.ui.server.errorText(e)))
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
                        if (serverPage == ServerPage.Search) serverPage = ServerPage.Home
                        sectionLayers[AppSection.Server]?.clear()
                        onSection(AppSection.Server)
                    }
                }
            }
        }
        // With the merged Home, Home is everyone's: a source's own Home lights up the source, not the Home tab.
        val onSourcePages = section != AppSection.MergedHome && section != AppSection.MergedLibrary &&
            (highlightedTab == ShellTab.Home || highlightedTab == ShellTab.Library)
        val browsingSource = mergedHome && onSourcePages
        val shownTab: ShellTab? = if (browsingSource) null else highlightedTab
        val currentSourceKey = (if (source == AppSource.Server) serverAccount?.let(::serverSourceKey) else source.key).takeIf { onSourcePages }
        val drawerSources = buildList {
            listOfNotNull(AppSource.YouTube, AppSource.Local.takeIf { graph.mediaStore != null }, AppSource.Podcasts).forEach { entry ->
                val subtitle = if (entry == AppSource.YouTube && signedIn) account?.let { it.name ?: it.handle ?: it.email } else null
                add(DrawerSource(entry.key, entry.icon, stringResource(entry.label), subtitle, entry.key in activeKeys, entry.key == currentSourceKey))
            }
            servers.forEach { account ->
                val key = serverSourceKey(account)
                add(
                    DrawerSource(
                        key, account.kind.icon, sourceTitle(AppSource.Server, account, servers),
                        listOfNotNull(account.kind.label, account.username).joinToString(" · "),
                        key in activeKeys, key == currentSourceKey,
                    ),
                )
            }
        }
        fun pickDrawerSource(key: String) {
            if (key !in activeKeys) {
                scope.launch { graph.settings.put(AppSettings.activeSources, toggledSources(activeSourcesStored, allSourceKeys, key)) }
            }
            val account = servers.firstOrNull { serverSourceKey(it) == key }
            if (account != null) {
                scope.launch { io.ymusic.ui.server.ServerSettings.setActive(graph.settings, account.id) }
                pickSource(AppSource.Server)
            } else {
                AppSource.of(key)?.let(pickSource)
            }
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
            serverAccount?.takeIf { serverSourceKey(it) in activeKeys },
            local = AppSource.Local.key in activeKeys,
            reloadKey = serverPlaylists.version to drawer.isOpen,
            onOpenServer = {
                scope.launch { drawer.close() }
                pickSource(AppSource.Server)
                sectionLayers[AppSection.Server]?.clear()
                if (serverPage == ServerPage.Search) serverPage = ServerPage.Home
            },
            onOpenLocal = { id, name ->
                scope.launch { drawer.close() }
                libraryPlaylistReveal.value = id to name
                scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                sectionLayers[AppSection.Library]?.clear()
                onSection(AppSection.Library)
            },
        )
        val searchServer = remember(serverAccount) { serverAccount?.let { io.ymusic.ui.server.MusicServer.create(it, graph.settings) } }
        val serverLabel = serverAccount?.let { sourceTitle(AppSource.Server, it, servers) }
        val localLabel = stringResource(AppSource.Local.label)
        val mixedLabel = stringResource(Res.string.mixed_playlist_label)
        val smartLabel = stringResource(Res.string.smart_desc)
        val podcastsLabel = stringResource(AppSource.Podcasts.label)
        val youtubeLabel = stringResource(AppSource.YouTube.label)
        fun revealServer(reveal: ServerReveal) {
            coordinator.serverReveal.value = reveal
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Server.key) }
            if (serverPage == ServerPage.Search) serverPage = ServerPage.Home
            sectionLayers[AppSection.Server]?.clear()
            onSection(AppSection.Server)
        }
        val revealPodcast: (io.ymusic.ui.podcast.Podcast) -> Unit = { podcast ->
            coordinator.podcastReveal.value = podcast
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Podcasts.key) }
            podcastPage = PodcastTab.Home
            onSection(AppSection.Podcasts)
        }
        val addPodcast: () -> Unit = {
            scope.launch { graph.settings.put(AppSettings.source, AppSource.Podcasts.key) }
            podcastPage = PodcastTab.Search
            onSection(AppSection.Podcasts)
        }
        val searchSources = buildList {
            val server = searchServer
            if (server != null && serverLabel != null && serverSourceKey(server.account) in activeKeys) {
                add(
                    serverSearchSource(serverSourceKey(server.account), serverLabel, server, graph, coordinator, scope, ::revealServer),
                )
            }
            if (AppSource.Local.key in activeKeys) {
                localSearchSource(localLabel, graph, coordinator) { kind, song ->
                    scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                    goToLibraryGroup(kind, song)
                }?.let(::add)
            }
            if (AppSource.Podcasts.key in activeKeys) {
                add(
                    podcastSearchSource(podcastsLabel, coordinator, revealPodcast),
                )
            }
            if (AppSource.YouTube.key in activeKeys) add(youtubeSearchSource(youtubeLabel, graph, coordinator, openItem))
        }
        val librarySources = buildList {
            val server = searchServer
            if (server != null && serverLabel != null && serverSourceKey(server.account) in activeKeys) {
                add(serverLibrarySource(serverSourceKey(server.account), serverLabel, server, graph, coordinator, scope, ::revealServer))
            }
            val store = graph.mediaStore
            if (store != null && AppSource.Local.key in activeKeys) {
                add(
                    localLibrarySource(
                        localLabel,
                        store,
                        coordinator,
                        mixed = graph.playHistory?.mixedPlaylists,
                        mixedLabel = mixedLabel,
                        onMixed = { id -> layers.add(AppLayer.MixedPlaylist(id)) },
                        settings = graph.settings,
                        smartLabel = smartLabel,
                        onSmart = { id -> layers.add(AppLayer.SmartPlaylist(id)) },
                        onPlaylist = { id, name ->
                            libraryPlaylistReveal.value = id to name
                            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                            sectionLayers[AppSection.Library]?.clear()
                            onSection(AppSection.Library)
                        },
                        onGroup = { kind, song ->
                            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                            goToLibraryGroup(kind, song)
                        },
                    ),
                )
            }
            if (AppSource.YouTube.key in activeKeys && signedIn) add(youtubeLibrarySource(youtubeLabel, graph, openItem))
            if (AppSource.Podcasts.key in activeKeys) add(podcastLibrarySource(graph, podcastsLabel, coordinator, addPodcast, revealPodcast))
        }
        val premium by graph.premium.collectAsStateWithLifecycle()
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
        val atPodcastSubPage = section == AppSection.Podcasts && source == AppSource.Podcasts && podcastPage != PodcastTab.Home
        val backEnabled = drawer.isOpen || nowPlayingOpen || layers.isNotEmpty() || nestedBack.active ||
            section != rootSection || atServerSubPage || atPodcastSubPage
        val onBack: () -> Unit = {
            val top = layers.lastOrNull()
            when {
                drawer.isOpen -> scope.launch { drawer.close() }
                nowPlayingOpen -> graph.pip.nowPlayingOpen.value = false
                top is AppLayer.Search && top.session.editing && top.session.submitted != null ->
                    top.session.editing = false
                top is AppLayer.LibrarySearch && top.session.drill != null -> top.session.drill = null
                // In the sign-in browser, back walks the page's own history first, then leaves.
                top is AppLayer.Login && top.state.canGoBack -> top.state.goBack()
                top is AppLayer.Verify && top.state.canGoBack -> top.state.goBack()
                layers.isNotEmpty() -> popLayer()
                nestedBack.active -> nestedBack.back()
                atServerSubPage -> serverPage = ServerPage.Home
                atPodcastSubPage -> podcastPage = PodcastTab.Home
                section == AppSection.Search -> closeSearch()
                section == AppSection.Sources -> onSection(sourcesReturn ?: rootSection)
                else -> onSection(rootSection)
            }
        }
        PlatformBackHandler(enabled = backEnabled, onBack = onBack)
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
                        .background(chromeTone(scrollHost.scrolled)),
                )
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
                        // Donate, Telegram and reporting a problem are actions, not screens.
                        when (selected) {
                            AppSection.Donate -> graph.openDonation?.invoke()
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
                    val allMenuSections = moreSections(listedSections(catalogue != null, graph.guest, graph.openDonation != null, graph.connectTransport != null))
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
                                            if (section == target) sectionLayers[target]?.clear()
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
                                        showCatalogue = catalogue != null,
                                        onSelect = selectSection,
                                        premium = premium,
                                        showDonate = graph.openDonation != null,
                                        showConnect = graph.connectTransport != null,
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
                            (section == AppSection.Discover || section == AppSection.YtMusic || section == AppSection.Library)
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
                            LocalAppBarSlot provides appBarSlot,
                            LocalSnackbar provides showSnackbar,
                            LocalUndoSnackbar provides showUndoSnackbar,
                            LocalCoverBadges provides coverBadges,
                            LocalScreenCache provides graph.playHistory?.screenCache,
                            LocalShelfLog provides shelfLog,
                            LocalScanController provides scanController,
                            LocalOpenNavDrawer provides null,
                            LocalDownloadLauncher provides downloadLauncher,
                            LocalYtPlaylistActions provides ytPlaylistActions,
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
                                        ElevatedBarColumn(bottomShadow = section != AppSection.Library && section != AppSection.YtMusic) {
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
                                                    onSearch = if (phoneShell || highlightedTab != ShellTab.More) ({ openTab(ShellTab.Search, source) }) else null,
                                                    searchHint = if (phoneShell || !platformUsesTouch) stringResource(Res.string.search_everywhere_hint) else null,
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
                                                    // Inline tabs sit right after the title, so the slot
                                                    // reserves the widest tab label — the tabs must not
                                                    // shift when switching tabs re-titles the bar.
                                                )
                                            }
                                            if (section == AppSection.Discover) {
                                                DiscoverTabRow(discoverTab, tabs = discoverTabs) { discoverTab = it }
                                                HorizontalDivider(color = DesignColors.Divider)
                                            }
                                        }
                                    }
                                },
                            ) { padding ->
                                val screens = @Composable {
                                    PageSlide(layers.lastOrNull(), layers.size) {
                                        when (val top = layers.lastOrNull()) {
                                            is AppLayer.Search -> key(top) {
                                                SearchScreen(
                                                    graph,
                                                    coordinator,
                                                    onBack = popLayer,
                                                    onOpen = openItem,
                                                    session = top.session,
                                                    onDeeplink = openDeeplink,
                                                )
                                            }
                                            is AppLayer.LibrarySearch -> key(top) {
                                                LibrarySearchScreen(
                                                    top.session,
                                                    coordinator,
                                                    onBack = popLayer,
                                                    onSearchOnline = searchOnline,
                                                )
                                            }
                                            is AppLayer.Playlist -> key(top) {
                                                PlaylistDetailScreen(
                                                    coordinator,
                                                    top.session,
                                                    onBack = popLayer,
                                                    onSearch = openSearch,
                                                    onDownload = openPlaylistDownload,
                                                )
                                            }
                                            is AppLayer.MixedPlaylist -> key(top) {
                                                MixedPlaylistScreen(graph, coordinator, top.id, onBack = popLayer)
                                            }
                                            is AppLayer.SmartPlaylist -> key(top) {
                                                SmartPlaylistScreen(graph, coordinator, top.id, onBack = popLayer)
                                            }
                                            is AppLayer.PlaylistDownload -> key(top) {
                                                PlaylistDownloadScreen(graph, top.session, onBack = popLayer)
                                            }
                                            is AppLayer.Channel -> key(top) {
                                                ChannelDetailScreen(
                                                    coordinator,
                                                    top.session,
                                                    onBack = popLayer,
                                                    // A music artist page's search is music search, not YouTube.
                                                    onSearch = if (top.session.url.startsWith(MusicBrowsePrefix)) openMusicSearch else openSearch,
                                                    onOpen = openItem,
                                                    onDeeplink = openDeeplink,
                                                )
                                            }
                                            is AppLayer.Feed -> key(top) {
                                                FeedDetailScreen(
                                                    coordinator,
                                                    top.session,
                                                    onBack = popLayer,
                                                    onSearch = openSearch,
                                                    onOpen = openItem,
                                                    onDeeplink = openDeeplink,
                                                )
                                            }
                                            is AppLayer.MusicBrowse -> key(top) {
                                                MusicDetailScreen(
                                                    coordinator,
                                                    top.session,
                                                    onBack = popLayer,
                                                    onSearch = openMusicSearch,
                                                    onOpen = openItem,
                                                    onDeeplink = openDeeplink,
                                                    onDownload = openPlaylistDownload,
                                                )
                                            }
                                            is AppLayer.Login -> key(top) {
                                                YtLoginScreen(
                                                    graph,
                                                    top.state,
                                                    onBack = popLayer,
                                                    // Gate passed: drop the browser, then let the controller pull
                                                    // the account card, reload feeds, and stale the player page.
                                                    // (The switcher never fires this — popLayer is its signal.)
                                                    onComplete = {
                                                        val resume = afterSignIn
                                                        popLayer()
                                                        accountController.onLoginComplete(resume)
                                                    },
                                                    switchAccount = top.switchAccount,
                                                )
                                            }
                                            is AppLayer.Verify -> key(top) {
                                                YtVerifyScreen(graph, top.state, onDone = popLayer)
                                            }
                                            // Saveable state (tab picks, folder crumbs, scroll positions) is
                                            // kept per section while its content is out of composition —
                                            // Library must come back on the tab and folder it was left on.
                                            null -> sectionStateHolder.SaveableStateProvider(section.name) {
                                                when (section) {
                                                    AppSection.Discover -> SwipeTabSwitcher(
                                                        discoverTab,
                                                        discoverTabs,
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
                                                    AppSection.YtLibrary -> YtLibraryScreen(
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
                                                    AppSection.YtMusic -> YtMusicScreen(
                                                        graph,
                                                        coordinator,
                                                        ytMusicSessions,
                                                        localeEpoch + loginEpoch,
                                                        scope,
                                                        signedIn = signedIn,
                                                        onLogin = openLogin,
                                                        onOpen = openItem,
                                                        onDeeplink = openDeeplink,
                                                    )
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
                                                    AppSection.Podcasts -> io.ymusic.ui.podcast.PodcastScreen(
                                                        graph,
                                                        coordinator,
                                                        page = if (source == AppSource.Podcasts) podcastPage else null,
                                                    )
                                                    AppSection.Connect -> io.ymusic.ui.connect.ConnectScreen(graph)
                                                    AppSection.PlayAgain -> PlayAgainScreen(graph, coordinator)
                                                    AppSection.ListeningOverview -> ListeningOverviewScreen(graph, coordinator)
                                                    AppSection.LocalHome -> LocalHomeScreen(graph, coordinator)
                                                    AppSection.MergedHome -> MergedHomeScreen(
                                                        graph,
                                                        coordinator,
                                                        sources = drawerSources.filter { it.active }.map { MergedHomeSource(it.key, it.icon, it.title) },
                                                        server = searchServer,
                                                        youtubeTabs = discoverTabs,
                                                        onOpenSource = ::pickDrawerSource,
                                                        onServerAlbum = { album -> revealServer(ServerReveal.Album(album)) },
                                                        onLocalAlbum = { album ->
                                                            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                                                            goToLibraryGroup(LibraryGroupKind.Album, album.songs.first())
                                                        },
                                                        onPodcast = revealPodcast,
                                                        onYouTubeTab = { tab ->
                                                            discoverTab = tab
                                                            scope.launch { graph.settings.put(AppSettings.source, AppSource.YouTube.key) }
                                                            sectionLayers[AppSection.Discover]?.clear()
                                                            onSection(AppSection.Discover)
                                                        },
                                                        onYouTubeItem = openItem,
                                                        onServerArtist = { artist -> revealServer(ServerReveal.Artist(artist)) },
                                                        onLocalArtist = { song ->
                                                            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                                                            goToLibraryGroup(LibraryGroupKind.Artist, song)
                                                        },
                                                        onSearchOnline = searchOnline,
                                                        onSmartPlaylist = { id -> layers.add(AppLayer.SmartPlaylist(id)) },
                                                        onMixedPlaylist = { id -> layers.add(AppLayer.MixedPlaylist(id)) },
                                                        onDevicePlaylist = { id, name ->
                                                            libraryPlaylistReveal.value = id to name
                                                            scope.launch { graph.settings.put(AppSettings.source, AppSource.Local.key) }
                                                            sectionLayers[AppSection.Library]?.clear()
                                                            onSection(AppSection.Library)
                                                        },
                                                        onPlaylists = { openTab(ShellTab.Library, AppSource.Local, merged = true) },
                                                    )
                                                    AppSection.MergedLibrary -> MergedLibraryScreen(graph, librarySources) { id -> layers.add(AppLayer.MixedPlaylist(id)) }
                                                    AppSection.Search -> UnifiedSearchScreen(graph, searchSources, onSearchYouTube = searchOnline.takeIf { AppSource.YouTube.key in activeKeys }, onClose = closeSearch, autoFocus = phoneShell)
                                                    AppSection.Downloads -> DownloadsScreen(graph, coordinator)
                                                    AppSection.Settings -> SettingsScreen(graph, onManageSources = openSources)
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
                                                        onServerAdded = { added ->
                                                            val key = serverSourceKey(added)
                                                            val stored = activeSourceKeys(activeSourcesStored)
                                                            if (stored.isNotEmpty() && key !in stored) {
                                                                scope.launch { graph.settings.put(AppSettings.activeSources, toggledSources(activeSourcesStored, allSourceKeys + key, key)) }
                                                            }
                                                        },
                                                    )
                                                    AppSection.Catalogue ->
                                                        if (catalogue != null) catalogue() else ComingSoon(section)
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
                                        if (!railWindow) mini(Modifier.fillMaxWidth())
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
                UpdateDialog(graph, recheck = updateRecheck)
                if (reportingProblem) {
                    ReportProblemDialog(
                        graph,
                        onOpenReport = { uriHandler.openUri(reportProblemUrl(graph, AppLinks(config).feedbackIssue)) },
                        onDismiss = { reportingProblem = false },
                    )
                }
                io.ymusic.ui.connect.ConnectPairingHost(graph)
                if (pickingSource) {
                    SourcePickerSheet(
                        current = source,
                        servers = servers,
                        activeServer = serverAccount,
                        showLocal = graph.mediaStore != null,
                        onPick = pickSource,
                        onPickServer = { picked ->
                            scope.launch { io.ymusic.ui.server.ServerSettings.setActive(graph.settings, picked.id) }
                            pickSource(AppSource.Server)
                        },
                        onManageSources = {
                            pickingSource = false
                            openSources()
                        },
                        onDismiss = { pickingSource = false },
                    )
                }
                UpgradeSnackbar(graph, snackbarHostState)
                if (checkingUpdate) {
                    CheckUpdateDialog(graph) { found ->
                        checkingUpdate = false
                        if (found) updateRecheck++
                    }
                }
            }
            CompositionLocalProvider(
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
                        onClose = {
                            graph.pip.nowPlayingOpen.value = false
                            nowPlayingPeeking = false
                        },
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

/** The YouTube source's Home chips: the YouTube and YouTube Music feeds, then Recommended and Top tracks, built
 *  from local play. [key] is what a restart resumes by: fixed, shared with the Rust app, never renamed. */
enum class DiscoverTab(val key: String, val label: StringResource) {
    Home("home", Res.string.discover_for_you),
    Music("music", Res.string.tab_music),
    MusicHome("music_home", Res.string.discover_yt_music),
    Explore("explore", Res.string.ytmusic_tab_explore),
    NewReleases("new_releases", Res.string.ytmusic_tab_new_releases),
    Charts("charts", Res.string.ytmusic_tab_charts),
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
        Modifier.fillMaxWidth().listKeyboardNavigation(ListOrientation.Horizontal),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs.size) { i ->
            val t = tabs[i]
            FeedChip(stringResource(t.label), selected = t == selected) { onSelect(t) }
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
                            DiscoverTab.Music -> graph.engines.extractTrendingMusicFeed(logger = log)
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
            FeedList(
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
                topContent = if (tab == DiscoverTab.Home || tab == DiscoverTab.Music) {
                    { YtShowcase(session.pager, coordinator, onOpen) }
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

/** The feed's [Showcase]: its first videos, Play keeping them as the queue, Radio starting the video's Mix. */
@Composable
private fun YtShowcase(pager: Pager, coordinator: PlaybackCoordinator, onOpen: ((YtFeedItem) -> Unit)?) {
    val state by pager.state.collectAsStateWithLifecycle()
    val ready = state as? Pager.State.Ready ?: return
    val videos = remember(ready.sections) {
        ready.sections.flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO }.distinctBy { it.id }.take(10)
    }
    Showcase(videos, busy = false) { video ->
        val byline = video.channelTitle ?: video.subtitleLine1
        ShowcaseSlide(
            title = video.title,
            subtitle = byline,
            facts = listOfNotNull(video.subtitleLine1.takeIf { it != byline }, video.subtitleLine2, video.duration).joinToString(" · "),
            onOpen = { onOpen?.invoke(video) ?: coordinator.playNow(video) },
            primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = {
                coordinator.playAll(videos, videos.indexOf(video))
            }),
            secondary = ShowcaseAction(Symbols.Outlined.Radio, stringResource(Res.string.showcase_radio), onClick = { coordinator.playNow(video) }),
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

/** The part of [WindowInsets.safeDrawing]'s bottom that only the keyboard takes. */
@Composable
private fun keyboardOverlap(): Dp {
    val density = LocalDensity.current
    val withKeyboard = WindowInsets.safeDrawing.getBottom(density)
    val withoutKeyboard = WindowInsets.systemBars.union(WindowInsets.displayCutout).getBottom(density)
    return with(density) { (withKeyboard - withoutKeyboard).coerceAtLeast(0).toDp() }
}
