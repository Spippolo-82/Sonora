package io.sonora.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaCard
import io.sonora.core.design.MediaCardRound
import io.sonora.core.design.MediaCardSquare
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.ShelfAction
import io.sonora.core.design.ShelfHeader
import io.sonora.core.model.CanonicalTrack
import io.sonora.ui.library.deviceSongMenu
import io.sonora.ui.library.entityMenu
import io.sonora.ui.library.keptBadge
import io.sonora.ui.library.podcastHitMenu
import io.sonora.ui.server.about
import io.sonora.ui.sources.CanonicalOpener
import io.sonora.ui.sources.pages.rememberSourceActions
import io.sonora.ui.sources.pages.rememberSourceSongMenu
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SearchSource
import io.ymusic.ui.SourceAnswer
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemActions
import io.ymusic.ui.itemPress
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberMarkUri
import io.ymusic.ui.rememberTrackActions
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_view_all
import io.ymusic.ui.resources.search_no_results
import org.jetbrains.compose.resources.stringResource

/**
 * Every source's results for [query], grouped by kind: the top result first, then each kind under its
 * [ShelfHeader], songs and playlists as [MediaRow]s, albums and artists as a shelf of [MediaCard]s while all
 * kinds show. [kind] narrows to one kind, listed whole.
 */
@Composable
internal fun SearchResultList(
    graph: AppGraph,
    query: String,
    hits: List<SearchHit>,
    kind: SearchKind?,
    sources: List<SearchSource>,
    answers: Map<String, SourceAnswer>,
    loading: Boolean,
    opener: CanonicalOpener?,
    listState: LazyListState,
    onKind: (SearchKind) -> Unit,
    onOpen: (SearchHit) -> Unit,
) {
    val icons = sources.associate { it.key to it.icon }
    val labels = sources.associate { it.key to it.label }
    val viewAll = stringResource(Res.string.cd_view_all)
    val playback = LocalPlayback.current
    val songMenu = if (playback == null || opener == null) null else rememberSourceSongMenu(rememberSourceActions(graph, playback), opener::open)
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current + 16.dp)) {
        val top = if (kind == null) topResult(hits, query) else null
        // Always the first item: while the list is at its top, rows that arrive later land below it, in view.
        item(key = "top", contentType = "top") {
            if (top != null) TopResultCard(graph, top, labels[top.source], opener) { onOpen(top) } else Spacer(Modifier.height(1.dp))
        }
        val kinds = if (kind == null) SearchKind.entries else listOf(kind)
        kinds.forEach { entry ->
            val ofKind = hits.filter { it.kind == entry && it !== top }
            if (ofKind.isEmpty()) return@forEach
            val expandable = kind == null && ofKind.size > PREVIEW
            item(key = "h:" + entry.name, contentType = "header") {
                ShelfHeader(
                    stringResource(entry.label),
                    count = ofKind.size,
                    action = if (expandable) ShelfAction(Symbols.Default.ChevronRight, viewAll) { onKind(entry) } else null,
                )
            }
            if (kind == null && (entry == SearchKind.Albums || entry == SearchKind.Artists)) {
                item(key = "shelf:" + entry.name, contentType = "shelf") { HitShelf(graph, ofKind.take(SHELF_MAX), icons, onOpen) }
            } else {
                val shown = if (kind == null) ofKind.take(PREVIEW) else ofKind
                items(shown, key = { "r:" + it.key }, contentType = { "row" }) { hit -> HitMediaRow(graph, hit, icons[hit.source], songMenu) { onOpen(hit) } }
            }
        }
        sources.filter { answers[it.key]?.failed == true }.forEach { source ->
            item(key = "failed:" + source.key) { SourceFailedRow(source, answers[source.key]?.error) }
        }
        if (loading) {
            item(key = "loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
        } else if (hits.isEmpty()) {
            item(key = "none") {
                Text(stringResource(Res.string.search_no_results), color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
            }
        }
    }
}

@Composable
private fun HitMediaRow(graph: AppGraph, hit: SearchHit, sourceIcon: ImageVector?, songMenu: ((CanonicalTrack) -> ItemActions)?, onClick: () -> Unit) {
    val mark = rememberMarkUri(graph, hit)
    val marks = rememberCoverMark(mark, hit.liked, hit.stars)
    val track = hit.entity as? CanonicalTrack
    val video = hit.menu?.youtube
    val playback = LocalPlayback.current
    val own = when {
        hit.podcast != null -> podcastHitMenu(graph, hit)
        video != null && playback != null -> itemActions(video, playback)
        track != null -> playback?.let { deviceSongMenu(it, track) } ?: songMenu?.invoke(track)?.about(mark)
        else -> entityMenu(hit.entity)
    }
    val actions = own ?: ItemActions(
        rememberTrackActions(graph, track),
        title = hit.title,
        subtitle = hit.subtitle,
        mark = mark,
        art = { hit.art },
    )
    SwipeActionsRow(actions.takeIf { track != null || video != null }) {
        MediaRow(
            title = hit.title,
            modifier = Modifier.itemPress(onClick, actions),
            subtitle = hit.subtitle,
            lead = MediaRowLead.Art(round = hit.round, marks = { RowBadgeMarks(marks, hit.round) }) { shape -> ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 22.dp) } },
            sourceIcon = sourceIcon,
            badge = keptBadge(graph, hit),
        ) {
            if (!actions.isEmpty) MoreMenu(actions)
        }
    }
}

@Composable
private fun HitShelf(graph: AppGraph, hits: List<SearchHit>, icons: Map<String, ImageVector>, onOpen: (SearchHit) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(hits, key = { it.key }) { hit ->
            MediaCard(
                title = hit.title,
                width = if (hit.round) MediaCardRound else MediaCardSquare,
                modifier = Modifier.itemPress({ onOpen(hit) }, entityMenu(hit.entity)),
                subtitle = hit.subtitle,
                round = hit.round,
                overlay = { CoverBadgeMarks(rememberCoverMark(rememberMarkUri(graph, hit), hit.liked, hit.stars), hit.round) },
            ) { shape -> ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 36.dp) } }
        }
    }
}

private const val PREVIEW = 4
private const val SHELF_MAX = 12
