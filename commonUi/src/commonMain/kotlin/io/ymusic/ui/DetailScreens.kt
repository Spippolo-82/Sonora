package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.markUri
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.YouTubeSource
import io.sonora.ui.library.youtubePageEntries
import io.sonora.ui.youtube.ExploreFeed
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtFeedPage
import io.ymusic.dynamicengine.yt.YtPageHeader
import io.ymusic.dynamicengine.yt.YtPageTab
import io.ymusic.dynamicengine.yt.extractChannelDetail
import io.ymusic.dynamicengine.yt.extractPlaylistDetail
import io.ymusic.dynamicengine.yt.removeFromPlaylist
import io.ymusic.dynamicengine.yt.savePlaylist
import io.ymusic.dynamicengine.yt.subscribeChannel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_kind_album
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.channel_sign_in_to_subscribe
import io.ymusic.ui.resources.detail_playlist
import io.ymusic.ui.resources.local_playlist_create
import io.ymusic.ui.resources.playlist_removed
import io.ymusic.ui.resources.playlist_save
import io.ymusic.ui.resources.playlist_saved
import io.ymusic.ui.resources.playlist_unsave
import io.ymusic.ui.resources.subscribe
import io.ymusic.ui.resources.subscribed
import io.ymusic.ui.resources.yt_playlist_removed_video
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/**
 * Playlist detail's retained state (feed + scroll), created when the page is pushed. [url] is the
 * engine-composed app link ("/playlist?…"), round-tripped VERBATIM — how it's served (VL browse,
 * Mix watch-panel, seed videos…) is entirely the engine's business. [item] only seeds the header
 * while the page loads.
 */
class PlaylistSession(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    val url: String,
    val item: YtFeedItem,
    parentLog: Logger?,
) {
    internal val log = parentLog?.fork("PlaylistDetail", mapOf("url" to url))

    /** Whether the playlist is in the viewer's library; null while unknown or signed out. Flips once
     *  the server confirms. */
    var saved by mutableStateOf<Boolean?>(null)
        private set
    var saving by mutableStateOf(false)
        private set

    /** A finished save/unsave: the new state on success, or the failure's code — for the screen to
     *  show once and clear. */
    var saveResult by mutableStateOf<Result<Boolean>?>(null)

    val feed = FeedSession(scope, log) { continuation ->
        graph.engines.extractPlaylistDetail(url, continuation = continuation, logger = log).also { page ->
            page.pageHeader?.takeIf { it.savePlaylistId != null }?.let { saved = it.saved }
        }
    }

    init {
        feed.pager.refresh()
    }

    /** A finished removal: the removed video on success, or the failure — shown once and cleared. */
    var removeResult by mutableStateOf<Result<YtFeedItem>?>(null)

    fun removeVideo(item: YtFeedItem) {
        val token = item.removeToken ?: return
        scope.launch {
            removeResult = try {
                graph.engines.removeFromPlaylist(token, log)
                feed.pager.removeItems { it.removeToken == token }
                Result.success(item)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log?.log(Logger.Level.WARN, "remove from playlist failed", error)
                Result.failure(error)
            }
        }
    }

    fun toggleSaved(playlistId: String) {
        val current = saved ?: return
        if (saving) return
        saving = true
        scope.launch {
            try {
                graph.engines.savePlaylist(playlistId, !current, log)
                saved = !current
                saveResult = Result.success(!current)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log?.log(Logger.Level.WARN, "save playlist failed", error)
                saveResult = Result.failure(error)
            } finally {
                saving = false
            }
        }
    }

    fun close() {
        feed.close()
    }
}

/**
 * Playlist detail (design/final/playlist-detail.html): back · "Playlist" · search app bar, then the
 * header (title + meta + actions row + shuffle FAB) scrolling above the video feed. A video tap
 * plays the playlist as the queue from that video; the FAB shuffles it.
 */
@Composable
fun PlaylistDetailScreen(
    coordinator: PlaybackCoordinator,
    session: PlaylistSession,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onDownload: ((title: String, pager: Pager) -> Unit)? = null,
) {
    val s = session
    val item = s.item
    val state by s.feed.pager.state.collectAsStateWithLifecycle()
    val ready = state as? Pager.State.Ready
    val videos = ready?.sections.orEmpty().flatMap { it.items }.filter { it.kind == YtFeedItem.KIND_VIDEO }
    s.saveResult?.let { result ->
        val snackbar = LocalSnackbar.current
        val message = when {
            result.isFailure -> errorMessage(result.exceptionOrNull()?.errorCode() ?: "E20104")
            result.getOrNull() == true -> stringResource(Res.string.playlist_saved)
            else -> stringResource(Res.string.playlist_removed)
        }
        LaunchedEffect(result, message) {
            snackbar(message)
            s.saveResult = null
        }
    }

    s.removeResult?.let { result ->
        val snackbar = LocalSnackbar.current
        val message = result.fold(
            onSuccess = { stringResource(Res.string.yt_playlist_removed_video, it.title) },
            onFailure = { errorMessage(it.errorCode() ?: "E20112") },
        )
        LaunchedEffect(result, message) {
            snackbar(message)
            s.removeResult = null
        }
    }

    val store = coordinator.graph.mediaStore
    var creatingLocal by remember { mutableStateOf<String?>(null) }
    if (store != null) {
        creatingLocal?.let { title -> LocalPlaylistFromDownloadsDialog(store, title, s.feed.pager) { creatingLocal = null } }
    }

    val title = ready?.pageHeader?.title ?: item.title
    val albumUri = item.albumPageUri()
    val page = PlaylistPageActions(
        onDownload = onDownload?.let { open -> { open(title, s.feed.pager) } },
        onCreateLocal = store?.let { { creatingLocal = title } },
        saved = ready?.pageHeader?.savePlaylistId?.let { s.saved },
        onSave = { ready?.pageHeader?.savePlaylistId?.let { s.toggleSaved(it) } },
        onShare = sharePlaylist(item, ready?.pageHeader),
    )

    Column(Modifier.fillMaxSize()) {
        DetailAppBar(stringResource(if (albumUri != null) Res.string.a11y_kind_album else Res.string.detail_playlist), onBack, onSearch, youtubePageEntries(item, page.onDownload) + if (albumUri != null) page.menu() else emptyList())
        CompositionLocalProvider(LocalRemoveFromYtPlaylist provides { s.removeVideo(it) }) {
            ExploreFeed(
                s.feed.pager,
                coordinator,
                onPlayItem = { tapped ->
                    coordinator.playAll(
                        videos,
                        startIndex = videos.indexOfFirst { it.id == tapped.id }.coerceAtLeast(0),
                        source = ready.queueSource(coordinator.graph.engines, s.url, videos, s.log),
                        from = ready?.pageHeader?.title ?: item.title,
                    )
                },
                topContent = {
                    PlaylistHeader(
                        title = title,
                        meta = ready?.pageHeader?.subtitleLine1 ?: item.subtitleLine1,
                        thumbs = ready?.pageHeader?.thumbs?.takeIf { it.isNotEmpty() } ?: item.thumbs,
                        onPlay = if (videos.isEmpty()) {
                            null
                        } else {
                            {
                                coordinator.playAll(
                                    videos,
                                    source = ready.queueSource(coordinator.graph.engines, s.url, videos, s.log),
                                    from = ready?.pageHeader?.title ?: item.title,
                                )
                            }
                        },
                        onShuffle = if (videos.isEmpty()) {
                            null
                        } else {
                            {
                                coordinator.playAll(
                                    videos,
                                    startIndex = videos.indices.random(),
                                    shuffle = true,
                                    source = ready.queueSource(coordinator.graph.engines, s.url, videos, s.log),
                                    from = ready?.pageHeader?.title ?: item.title,
                                )
                            }
                        },
                        actions = page,
                        mark = albumUri?.let { rememberItemMark(coordinator, it) },
                    )
                },
                listState = s.feed.listState,
            )
        }
    }
}

/** The playlist page's Share: its id from the page header, else from the row it was opened from (a
 *  deeplink-seeded page carries the link, not an id, until the header answers). */
@Composable
internal fun sharePlaylist(item: YtFeedItem, header: YtPageHeader?): (() -> Unit)? {
    val share = LocalShareYoutube.current ?: return null
    val playlistId = header?.savePlaylistId ?: item.id.takeIf { item.kind == YtFeedItem.KIND_PLAYLIST && it != item.url } ?: return null
    if (youtubeShareLink(YtFeedItem.KIND_PLAYLIST, playlistId) == null) return null
    return { share(YtFeedItem.KIND_PLAYLIST, playlistId) }
}

/** What a YouTube playlist or album page does beside playing; a null one is not offered, and [saved] is null where it cannot be saved. */
internal class PlaylistPageActions(
    val onDownload: (() -> Unit)? = null,
    val onCreateLocal: (() -> Unit)? = null,
    val saved: Boolean? = null,
    val onSave: () -> Unit = {},
    val onShare: (() -> Unit)? = null,
) {
    /** The page's ⋮, where the heart and stars take the room of its buttons. */
    @Composable
    fun menu(): List<MenuEntry> = listOfNotNull(
        saved?.let { MenuEntry(saveLabel(), saveIcon(), onSave) },
        onShare?.let { MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share, it) },
        onCreateLocal?.let { MenuEntry(stringResource(Res.string.local_playlist_create), Symbols.Outlined.LibraryAdd, it) },
    )

    @Composable
    fun saveLabel(): String = stringResource(if (saved == true) Res.string.playlist_unsave else Res.string.playlist_save)

    fun saveIcon() = if (saved == true) Symbols.Filled.Bookmark else Symbols.Outlined.Bookmark
}

/**
 * The hero of a YouTube playlist or album: its cover, title and meta, Play and Shuffle. An album has its heart and
 * stars from [mark] and only the download beside them; a playlist has every one of [actions].
 */
@Composable
internal fun PlaylistHeader(
    title: String,
    meta: String?,
    onShuffle: (() -> Unit)?,
    thumbs: List<io.ymusic.dynamicengine.yt.YtThumb> = emptyList(),
    onPlay: (() -> Unit)? = null,
    actions: PlaylistPageActions = PlaylistPageActions(),
    mark: ItemMarkState? = null,
) {
    val download = actions.onDownload?.let { DetailChip(Symbols.Outlined.FileDownload, stringResource(Res.string.cd_download), it) }
    DetailHero(
        title = title,
        cover = { shape -> ThumbImage(thumbs, shape) { ThumbPlaceholder(if (mark != null) Symbols.Outlined.Album else Symbols.AutoMirrored.Outlined.QueueMusic, 64.dp) } },
        art = thumbs.lastOrNull()?.url,
        meta = meta,
        onPlay = onPlay,
        onShuffle = onShuffle,
        liked = mark?.liked,
        onLike = { mark?.toggleLike?.invoke() },
        rating = mark?.rating,
        onRate = { mark?.rate?.invoke(it) },
        chips = if (mark != null) {
            listOfNotNull(download)
        } else {
            listOfNotNull(
                actions.saved?.let { DetailChip(actions.saveIcon(), actions.saveLabel(), actions.onSave) },
                actions.onShare?.let { DetailChip(Symbols.Outlined.Share, stringResource(Res.string.cd_share), it) },
                download,
                actions.onCreateLocal?.let { DetailChip(Symbols.Outlined.LibraryAdd, stringResource(Res.string.local_playlist_create), it) },
            )
        },
    )
}

/** What the heart and stars of the album whose page opened from this item are kept under, by the link alone if need be; null for a playlist. */
internal fun YtFeedItem.albumPageUri(): MediaUri? =
    markUri()?.takeIf { it.entityType == MediaEntityType.Album }
        ?: url?.substringAfter("id=", "")?.substringBefore('&')?.takeIf { it.startsWith("MPRE") }?.let { YouTubeSource.uri(MediaEntityType.Album, it) }

/**
 * A generic feed page's retained state, created when pushed. [url] is an engine/app "/feed/…" link
 * (the account's watch history, its all-playlists grid) served through the same yt/channel command
 * — which decodes the path to its browseId — but rendered WITHOUT channel chrome (no header, no
 * Subscribe): just the app bar and the feed. [title] seeds the bar until the page header answers.
 */
class FeedDetailSession(
    graph: AppGraph,
    scope: CoroutineScope,
    val url: String,
    val title: String?,
    parentLog: Logger?,
) {
    internal val log = parentLog?.fork("FeedDetail", mapOf("url" to url))
    val feed = FeedSession(scope, log) { continuation ->
        graph.engines.extractChannelDetail(url, continuation = continuation, logger = log)
    }

    init {
        feed.pager.refresh()
    }

    fun close() {
        feed.close()
    }
}

/** A generic feed page: back · title · search app bar over the plain feed. Playlist/channel taps
 *  open through [onOpen]; video taps autoplay as usual. */
@Composable
fun FeedDetailScreen(
    coordinator: PlaybackCoordinator,
    session: FeedDetailSession,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onOpen: ((YtFeedItem) -> Unit)? = null,
    onDeeplink: ((link: String, title: String?) -> Unit)? = null,
) {
    val state by session.feed.pager.state.collectAsStateWithLifecycle()
    val ready = state as? Pager.State.Ready
    Column(Modifier.fillMaxSize()) {
        DetailAppBar(ready?.pageHeader?.title ?: session.title.orEmpty(), onBack, onSearch)
        ExploreFeed(
            session.feed.pager,
            coordinator,
            onOpen = onOpen,
            listState = session.feed.listState,
            onDeeplink = onDeeplink,
        )
    }
}

/**
 * Channel detail's retained state (feed + scroll + the picked tab), created when pushed. [url] is
 * the engine-composed app link ("/channel/…", possibly pinned to a server tab), round-tripped
 * VERBATIM; a tab switch just swaps in that tab's own engine link and refetches. [item] only seeds
 * the header while the page loads.
 */
class ChannelSession(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    val item: YtFeedItem,
    initialUrl: String,
    parentLog: Logger?,
    // Defaults to the WEB channel page; a YT Music artist reuses this whole screen but fetches its
    // page via ytmusic/browse instead (it returns no pageTabs, so the tab row simply never shows).
    fetch: suspend (url: String, continuation: String?, log: Logger?) -> YtFeedPage = { url, continuation, log ->
        graph.engines.extractChannelDetail(url, continuation = continuation, logger = log)
    },
) {
    internal val log = parentLog?.fork("ChannelDetail", mapOf("url" to initialUrl))

    var url by mutableStateOf(initialUrl)

    /** The last non-empty tab row — survives a tab-switch reload (Loading has no page yet). */
    var tabs by mutableStateOf(listOf<YtPageTab>())
    // A channel tab's own videos carry no byline; they are this channel's, so they take its name as
    // the player's artist line. A deeplink seed's title is a shelf header, not the channel name.
    private var channelName: String? = item.title.takeIf { item.channelId == item.id }

    /** The viewer's subscription; null while unknown or signed out. Flips once the server confirms. */
    var subscribed by mutableStateOf<Boolean?>(null)
        private set
    var subscribing by mutableStateOf(false)
        private set

    /** A failed subscribe/unsubscribe, for the screen to show once and clear. */
    var subscribeErrorCode by mutableStateOf<String?>(null)

    val feed = FeedSession(scope, log) { continuation ->
        val page = fetch(url, continuation, log)
        page.pageHeader?.title?.let { channelName = it }
        page.pageHeader?.takeIf { it.channelId != null }?.let { subscribed = it.subscribed }
        val name = channelName ?: return@FeedSession page
        page.copy(
            sections = page.sections.map { section ->
                section.copy(
                    items = section.items.map {
                        if (it.kind == YtFeedItem.KIND_VIDEO && it.channelTitle == null) it.copy(channelTitle = name) else it
                    },
                )
            },
        )
    }

    init {
        feed.pager.refresh()
    }

    fun toggleSubscription(channelId: String) {
        val current = subscribed ?: return
        if (subscribing) return
        subscribing = true
        scope.launch {
            try {
                graph.engines.subscribeChannel(channelId, !current, log)
                subscribed = !current
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                log?.log(Logger.Level.WARN, "subscribe failed", error)
                subscribeErrorCode = error.errorCode() ?: "E20103"
            } finally {
                subscribing = false
            }
        }
    }

    fun close() {
        feed.close()
    }
}

/**
 * Channel detail (design/final/channel-detail.html): back · name · search app bar, the pinned text
 * tab row (server tabs: Home / Videos / …), then banner + avatar header scrolling above the tab's
 * feed. Playlist taps open through [onOpen] (playlist detail); video taps autoplay as usual.
 */
@Composable
fun ChannelDetailScreen(
    coordinator: PlaybackCoordinator,
    session: ChannelSession,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onOpen: ((YtFeedItem) -> Unit)? = null,
    onDeeplink: ((link: String, title: String?) -> Unit)? = null,
) {
    val s = session
    val item = s.item
    val state by s.feed.pager.state.collectAsStateWithLifecycle()
    val ready = state as? Pager.State.Ready

    LaunchedEffect(ready?.pageTabs) {
        ready?.pageTabs?.takeIf { it.isNotEmpty() }?.let { s.tabs = it }
    }
    DisposableEffect(s.tabs) {
        val remove = GlobalShortcutActions.pushTabHandler { i ->
            s.tabs.getOrNull(i - 1)?.url?.let { url ->
                s.url = url
                s.feed.pager.refresh()
                true
            } ?: false
        }
        onDispose { remove() }
    }
    s.subscribeErrorCode?.let { code ->
        val snackbar = LocalSnackbar.current
        val message = errorMessage(code)
        LaunchedEffect(code, message) {
            snackbar(message)
            s.subscribeErrorCode = null
        }
    }

    Column(Modifier.fillMaxSize()) {
        DetailAppBar(ready?.pageHeader?.title ?: item.title, onBack, onSearch, youtubePageEntries(item, download = null)) {
            if (s.tabs.isNotEmpty()) {
                ChannelTabRow(s.tabs, activeUrl = s.url) { tab ->
                    tab.url?.let {
                        s.url = it
                        s.feed.pager.refresh()
                    }
                }
            }
        }
        // The channel header (banner · avatar · Subscribe) belongs to the FRONT tab only — content
        // tabs (Videos / Shorts / …) start directly at their feed. Before tabs load, the page IS
        // the front tab.
        val onHomeTab = s.tabs.firstOrNull { it.url == s.url }?.home ?: true
        ExploreFeed(
            s.feed.pager,
            coordinator,
            onOpen = onOpen,
            // Loading is a bare spinner — the header waits for the page instead of rendering from the tapped item.
            topContent = if (onHomeTab && ready != null) {
                { ChannelHeader(coordinator, ready?.pageHeader, fallback = item, s.subscribed, s.subscribing) { s.toggleSubscription(it) } }
            } else {
                null
            },
            listState = s.feed.listState,
            onDeeplink = onDeeplink,
        )
    }
}

/** Avatar · name/meta, then the heart and stars, kept in Sonora, and the Subscribe button — shown when the
 *  page names its channel; signed out ([subscribed] null), a tap explains that subscribing needs sign-in. */
@Composable
private fun ChannelHeader(
    coordinator: PlaybackCoordinator,
    header: YtPageHeader?,
    fallback: YtFeedItem,
    subscribed: Boolean?,
    subscribing: Boolean,
    onToggleSubscription: (channelId: String) -> Unit,
) {
    val mark = rememberItemMark(coordinator, remember(fallback, header) { fallback.markUri() ?: header?.channelId?.let { YouTubeSource.uri(MediaEntityType.Artist, it) } })
    DetailHero(
        title = header?.title ?: fallback.title,
        cover = { shape -> ThumbImage(header?.thumbs ?: fallback.thumbs, shape) { ThumbPlaceholder(Symbols.Outlined.Person, 64.dp, DesignColors.PlaceholderDim) } },
        art = (header?.thumbs ?: fallback.thumbs).lastOrNull()?.url,
        meta = header?.subtitleLine2 ?: header?.subtitleLine1 ?: fallback.subtitleLine1,
        round = true,
        coverSize = 180.dp,
        liked = mark.liked,
        onLike = mark.toggleLike,
        rating = mark.rating,
        onRate = mark.rate,
        wide = header?.channelId?.let { channelId ->
            { modifier -> SubscribeButton(subscribed, subscribing, modifier) { onToggleSubscription(channelId) } }
        },
    )
}

/** "Subscribe" filled, or the quieter outlined "Subscribed" once subscribed; a spinner replaces the icon while
 *  [subscribing]. Signed out ([subscribed] null), a tap explains that subscribing needs sign-in. */
@Composable
private fun SubscribeButton(subscribed: Boolean?, subscribing: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val snackbar = LocalSnackbar.current
    val signIn = stringResource(Res.string.channel_sign_in_to_subscribe)
    val onClick = { if (subscribed == null) snackbar(signIn) else onToggle() }
    val content: @Composable RowScope.() -> Unit = {
        if (subscribing) {
            PageLoadingIndicator(Modifier.size(18.dp), color = LocalContentColor.current)
        } else {
            Icon(
                if (subscribed == true) Symbols.Default.Check else Symbols.Default.Add,
                null,
                Modifier.size(ButtonDefaults.IconSize),
            )
        }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(if (subscribed == true) Res.string.subscribed else Res.string.subscribe))
    }
    if (subscribed == true) {
        OutlinedButton(onClick = onClick, modifier = modifier, enabled = !subscribing, content = content)
    } else {
        Button(onClick = onClick, modifier = modifier, enabled = !subscribing, content = content)
    }
}
