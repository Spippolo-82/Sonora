package io.sonora.ui.sources.pages

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.SourceCapability
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.server.Empty
import io.sonora.ui.server.LoadState
import io.sonora.ui.server.ServerErrorNotice
import io.sonora.ui.server.WIDE_DETAIL
import io.sonora.ui.server.rememberLoad
import io.sonora.ui.widgets.LocalPlayingItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.TrackScroll
import io.ymusic.ui.itemList
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import projectcommon.error.TechnicalException

/** The user's playlists around a page: [version] moves on when one of the source's changed elsewhere, [changed] tells of one this page changed. */
internal class PlaylistChanges(val version: Int = 0, val changed: () -> Unit = {})

/**
 * What the page of any source's album, artist or playlist works on; [open] shows another entity's page over it, and
 * [onEdited] hears of the entity's new state once this page changed it.
 */
internal class SourcePage(
    val graph: AppGraph,
    val coordinator: PlaybackCoordinator,
    val entity: CanonicalEntity,
    val open: (CanonicalEntity) -> Unit,
    val onEdited: (CanonicalEntity) -> Unit,
    val playlists: PlaylistChanges,
    val onBack: () -> Unit,
) {
    private val log = graph.logger?.fork("source-page", mapOf("uri" to entity.uri.toString()))

    val sourceName: String? get() = graph.core.sources.sourceFor(entity.uri)?.displayName

    inline fun <reified T : SourceCapability> offered(): T? = graph.core.sources.offer<T>(entity.uri)

    /** What the entity's source offers as [T], which this page cannot do without. */
    inline fun <reified T : SourceCapability> offer(): T =
        offered<T>() ?: throw TechnicalException("E60102", "the source of ${entity.uri} is gone or does not offer ${T::class.simpleName}")

    /** The entity's songs as [read] lists them, or as they were listed last while its source is out of reach. */
    @Composable
    fun loadTracks(key: String, read: suspend () -> List<CanonicalTrack>): LoadState<List<CanonicalTrack>> = load(key) { savedTracks(graph, entity.uri, log, read) }

    @Composable
    fun <T> load(key: String, read: suspend () -> T): LoadState<T> = rememberLoad(key + entity.uri) {
        try {
            read()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the page's $key failed to load", e)
            throw e
        }
    }
}

/** The page of an album, artist or playlist of any source, read through what the source offers. */
@Composable
internal fun SourceEntityPage(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    entity: CanonicalEntity,
    open: (CanonicalEntity) -> Unit,
    onEdited: (CanonicalEntity) -> Unit,
    onBack: () -> Unit,
    playlists: PlaylistChanges = PlaylistChanges(),
) {
    val page = SourcePage(graph, coordinator, entity, open, onEdited, playlists, onBack)
    when (entity) {
        is CanonicalAlbum -> SourceAlbumPage(page, entity)
        is CanonicalArtist -> SourceArtistPage(page, entity)
        is CanonicalPlaylist -> SourcePlaylistPage(page, entity)
        is CanonicalTrack -> error("a track has no page")
    }
}

/** The frame of these pages: the back arrow and the [menu] over one list, told whether the window is wide and how wide. A [bar] stands in for the first two. */
@Composable
internal fun SourcePageFrame(
    onBack: () -> Unit,
    menu: List<MenuEntry>,
    listState: LazyListState = rememberLazyListState(),
    bar: (@Composable () -> Unit)? = null,
    content: LazyListScope.(wide: Boolean, columnsOf: (tile: Float) -> Int) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        bar?.invoke() ?: DrillDownHeader("", onBack = onBack, trailing = { if (menu.isNotEmpty()) MoreMenu(ItemActions(menu), inFocusableItem = false) })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = maxWidth
            TrackScroll { listState.canScrollBackward }
            LazyColumn(Modifier.fillMaxSize().itemList(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
                content(width >= WIDE_DETAIL) { tile -> ((width - 32.dp).value / tile).toInt() }
            }
        }
    }
}

/** [state]'s list as [rows], or the spinner, the failure with a retry or the empty note in its place. */
internal fun <T> LazyListScope.loadedRows(state: LoadState<List<T>>, rows: LazyListScope.(List<T>) -> Unit) {
    val result = state.result
    val list = result?.getOrNull()
    when {
        result == null -> item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
        list == null -> item { ServerErrorNotice(result.exceptionOrNull()!!, state.retry) }
        list.isEmpty() -> item { Empty() }
        else -> rows(list)
    }
}

/** The track that plays now, a downloaded copy named by the one it is a copy of. */
@Composable
internal fun rememberPlayingTrack(graph: AppGraph): State<MediaUri?> {
    val item = LocalPlayingItem.current
    return produceState<MediaUri?>(null, item) { value = item?.let { graph.tracks.originOf(it) } }
}

/** The tracks of every source kept on the device. */
@Composable
internal fun rememberKeptTracks(graph: AppGraph): State<Set<MediaUri>> = produceState(emptySet(), graph) {
    value = graph.tracks.copies().keys
    graph.downloads?.changes?.collect { value = graph.tracks.copies().keys }
}
