package io.sonora.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowHeader
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.marks.CoverMark
import io.sonora.core.model.CanonicalTrack
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.server.playingSongId
import io.sonora.ui.sources.pages.rememberPlayingTrack
import io.sonora.ui.sources.pages.rememberSourceActions
import io.sonora.ui.sources.pages.rememberSourceSongMenu
import io.sonora.ui.widgets.LocalPlayingItem
import io.sonora.ui.widgets.PlayingBandPadding
import io.sonora.ui.widgets.playingBand
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CardTextInset
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.DesignColors
import io.ymusic.ui.EmptyState
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MoreMenuHitSize
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SelectionCheck
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icon
import io.ymusic.ui.itemList
import io.ymusic.ui.itemPress
import io.ymusic.ui.multiSelectGesture
import io.ymusic.ui.refreshMotion
import io.ymusic.ui.rememberTrackActions
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_source_failed
import io.ymusic.ui.selectedItemFill
import org.jetbrains.compose.resources.stringResource

/**
 * What the Library lists of one kind, under [header]: the hits as rows or tiles, then a spinner while more load or the
 * empty state; a failed source is told above them.
 */
@Composable
internal fun MergedLibraryResults(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    hits: List<SearchHit>,
    kind: SearchKind,
    loading: Boolean,
    failed: List<LibrarySource>,
    grid: Boolean,
    wide: Boolean,
    stale: Boolean,
    refresh: ShelfRefresh,
    icons: Map<String, ImageVector>,
    labels: Map<String, String>,
    /** The heart and stars of each hit, drawn on its cover; null until they are read. */
    marks: LibraryMarks?,
    onReload: () -> Unit,
    onOpen: (index: Int, hit: SearchHit) -> Unit,
    /** The sort in use, for what a row shows at its end; null for a list in its own order. */
    sortIndex: Int? = null,
    /** Picks songs together with a long press; null where the list offers none. */
    selection: MultiSelection<String>? = null,
    /** Stands in for the plain empty state, such as the call to pick a folder. */
    empty: (@Composable () -> Unit)? = null,
    header: @Composable () -> Unit,
) {
    val state = rememberLazyGridState()
    val tools = rememberLibraryServerTools(graph, coordinator, hits)
    val side = if (!grid) 0.dp else if (wide) 24.dp else 12.dp
    val gap = if (!grid) 0.dp else if (wide) 16.dp else 12.dp
    val columns = if (grid || !wide || hits.isEmpty()) null else rememberLibraryColumns(kind, hits, labels)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = if (grid) GridCells.Adaptive(if (wide) 144.dp else 112.dp) else GridCells.Fixed(1),
            // Rows as wide as a big window leave their cells too far apart to read across.
            modifier = Modifier.fillMaxHeight().then(if (grid) Modifier.fillMaxWidth() else Modifier.widthIn(max = LibraryListMaxWidth).fillMaxWidth()).itemList(),
            state = state,
            contentPadding = PaddingValues(start = side, end = side, bottom = LocalMiniPlayerInset.current),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
            if (stale) item(key = "stale", span = full, contentType = "notice") { StaleShelvesNotice(refresh) }
            item(key = "header", span = full, contentType = "header") { Box(if (grid) Modifier.bleedGridPadding(side) else Modifier) { header() } }
            items(failed, key = { "failed:" + it.key }, span = { GridItemSpan(maxLineSpan) }, contentType = { "failed" }) { source ->
                Text(
                    stringResource(Res.string.library_source_failed, source.label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onReload).padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            columns?.let {
                item(key = "columns", span = full, contentType = "columns") { MediaRowHeader(it.title, it.names, it.duration, MoreMenuHitSize) }
            }
            itemsIndexed(hits, key = { _, hit -> hit.key }, contentType = { _, _ -> "hit" }) { index, hit ->
                Box(refreshMotion()) {
                    if (grid) {
                        HitTile(hitActions(graph, coordinator, hit, tools, null), hit, icons[hit.source], marks?.of(hit) ?: NoMark, selection?.takeIf { hit.track != null }) { onOpen(index, hit) }
                    } else {
                        LibraryHitRow(graph, coordinator, hit, icons[hit.source], marks?.of(hit) ?: NoMark, columns, sortIndex, tools, selection?.takeIf { hit.track != null }) { onOpen(index, hit) }
                    }
                }
            }
            when {
                loading -> item(key = "loading", span = full, contentType = "loading") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                }
                hits.isEmpty() && failed.isEmpty() -> item(key = "empty", span = full, contentType = "empty") {
                    Box(Modifier.fillMaxWidth().height(320.dp)) { empty?.invoke() ?: EmptyState(stringResource(Res.string.library_empty_kind), icon = kind.icon, onReload = null) }
                }
            }
        }
        ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(bottom = LocalMiniPlayerInset.current))
    }
}

internal val LibraryListMaxWidth = 1120.dp

private val NoMark = CoverMark()

/** A library item as a row with its menu: a device song's own, any other track's from the features. */
@Composable
private fun LibraryHitRow(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    hit: SearchHit,
    sourceIcon: ImageVector?,
    mark: CoverMark,
    columns: LibraryColumns?,
    sortIndex: Int?,
    tools: Map<String, LibraryServerTools>,
    selection: MultiSelection<String>?,
    onClick: () -> Unit,
) {
    val track = hit.track
    val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val actions = hitActions(graph, coordinator, hit, tools, selection?.let { { it.startKeepingFocus(hit.key, keyboardMode) } })
    val selecting = selection?.active == true
    val selected = selection != null && hit.key in selection.selected
    val playing = when (track) {
        is LibraryTrack.Local -> (LocalPlayingItem.current as? PlayableItem.LocalMedia)?.mediaId == track.song.id
        is LibraryTrack.Server -> playingSongId(track.server) == track.song.id
        is LibraryTrack.Source -> rememberPlayingTrack(graph).value == track.track.uri
        null -> false
    }
    SwipeActionsRow(actions.takeIf { !selecting && (hit.kind == SearchKind.Songs || hit.kind == SearchKind.Videos) }) {
        MediaRow(
            title = hit.title,
            modifier = if (selection == null) {
                Modifier.playingBand(playing).itemContextClick().itemPress(onClick, actions)
            } else {
                Modifier.playingBand(playing && !selected).then(if (selected) Modifier.background(selectedItemFill()) else Modifier.itemContextClick())
                    .multiSelectGesture(
                        selecting = selecting,
                        selected = selected,
                        shape = RectangleShape,
                        requestFocus = selection.focusTarget == hit.key,
                        onFocusRequested = selection::focusHandled,
                        onToggle = { selection.toggle(hit.key) },
                        onStartSelection = { selection.start(hit.key) },
                        onClick = onClick,
                    )
            },
            subtitle = hit.subtitle?.takeIf { it.isNotBlank() },
            lead = MediaRowLead.Art(round = hit.round, marks = { RowBadgeMarks(mark, hit.round) }) { shape -> ArtImage(hit.art, shape) { ThumbPlaceholder(hit.icon ?: hit.kind.icon, 22.dp) } },
            sourceIcon = sourceIcon.takeIf { columns?.sources != true },
            badge = keptBadge(graph, hit),
            playing = playing,
            duration = columns?.duration?.let { formatDuration(hit.durationMs).orEmpty() } ?: sortIndex?.let { sortNote(hit, it) },
            columns = columns?.cells(hit).orEmpty(),
            contentPadding = if (playing) PlayingBandPadding else MediaRowPadding,
        ) {
            when {
                selecting -> SelectionCheck(selected)
                columns != null -> Box(Modifier.size(MoreMenuHitSize)) { if (actions != null) MoreMenu(actions) }
                actions != null -> MoreMenu(actions)
            }
        }
    }
}

/** The item's menu: an album's, artist's or playlist's own, a device song's, any other track's from the features. */
@Composable
private fun hitActions(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    hit: SearchHit,
    tools: Map<String, LibraryServerTools>,
    onSelect: (() -> Unit)?,
): ItemActions? {
    hit.menu?.let { return collectionActions(graph, coordinator, hit, it) }
    if (hit.podcast != null) return podcastHitMenu(graph, hit)
    val track = hit.track
    return if (track is LibraryTrack.Local) {
        songActions(track.song, coordinator, onSelect = onSelect)
    } else if (track is LibraryTrack.Server && tools[track.server.account.id] != null) {
        tools.getValue(track.server.account.id).menu(track)
    } else if (track is LibraryTrack.Source) {
        rememberSourceSongMenu(rememberSourceActions(graph, coordinator), track.open)(track.track)
    } else {
        rememberTrackActions(graph, hit.entity as? CanonicalTrack).takeIf { it.isNotEmpty() }
            ?.let { ItemActions(it, title = hit.title, subtitle = hit.subtitle, mark = hit.rated, art = { hit.art }) }
    }
}

/** A library item as a grid tile: its art square (round for an artist), its name with its menu, its subtitle under it. */
@Composable
private fun HitTile(actions: ItemActions?, hit: SearchHit, sourceIcon: ImageVector?, mark: CoverMark, selection: MultiSelection<String>?, onClick: () -> Unit) {
    val shape = if (hit.round) CircleShape else RoundedCornerShape(14.dp)
    val selecting = selection?.active == true
    val selected = selection != null && hit.key in selection.selected
    val gesture = if (selection == null) {
        Modifier.itemContextClick().itemPress(onClick, actions)
    } else {
        Modifier.then(if (selected) Modifier.background(selectedItemFill()) else Modifier).multiSelectGesture(
            selecting = selecting,
            selected = selected,
            shape = RoundedCornerShape(14.dp),
            requestFocus = selection.focusTarget == hit.key,
            onFocusRequested = selection::focusHandled,
            onToggle = { selection.toggle(hit.key) },
            onStartSelection = { selection.start(hit.key) },
            onClick = onClick,
        )
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(gesture).padding(bottom = CardTextBottom)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(Modifier.matchParentSize().clip(shape), contentAlignment = Alignment.Center) { ArtImage(hit.art, shape) { ThumbPlaceholder(hit.icon ?: hit.kind.icon, 40.dp) } }
            CoverBadgeMarks(mark, hit.round)
        }
        Text(
            hit.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = CardTextInset, end = CardTextInset),
        )
        Row(
            Modifier.padding(start = CardTextInset, end = if (actions == null) CardTextInset else 0.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            sourceIcon?.let { Icon(it, null, Modifier.size(12.dp), tint = DesignColors.InkFaint) }
            Text(
                hit.subtitle.orEmpty(),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selecting) SelectionCheck(selected) else if (actions != null) MoreMenu(actions, hitSize = 28.dp)
        }
    }
}
