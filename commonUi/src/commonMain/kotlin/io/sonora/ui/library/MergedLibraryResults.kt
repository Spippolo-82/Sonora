package io.sonora.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CardTextBottom
import io.ymusic.ui.CardTextInset
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.DesignColors
import io.ymusic.ui.EmptyState
import io.ymusic.ui.HitRow
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icon
import io.ymusic.ui.refreshMotion
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_source_failed
import org.jetbrains.compose.resources.stringResource

/** What the Library lists of one kind: a spinner, an empty state, or the hits as rows or tiles under any failed sources. */
@Composable
internal fun MergedLibraryResults(
    hits: List<SearchHit>,
    kind: SearchKind,
    loading: Boolean,
    failed: List<LibrarySource>,
    grid: Boolean,
    stale: Boolean,
    refresh: ShelfRefresh,
    icons: Map<String, ImageVector>,
    onReload: () -> Unit,
) {
    when {
        hits.isEmpty() && loading -> CenteredBox { PageLoadingIndicator() }
        hits.isEmpty() && failed.isEmpty() -> EmptyState(stringResource(Res.string.library_empty_kind), icon = kind.icon, onReload = null)
        else -> LazyVerticalGrid(
            columns = if (grid) GridCells.Adaptive(112.dp) else GridCells.Fixed(1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = if (grid) 12.dp else 0.dp, end = if (grid) 12.dp else 0.dp, bottom = LocalMiniPlayerInset.current),
            horizontalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 0.dp),
        ) {
            val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
            if (stale) item(key = "stale", span = full, contentType = "notice") { StaleShelvesNotice(refresh) }
            items(failed, key = { "failed:" + it.key }, span = { GridItemSpan(maxLineSpan) }, contentType = { "failed" }) { source ->
                Text(
                    stringResource(Res.string.library_source_failed, source.label),
                    style = TextStyle(fontSize = 13.5.sp, color = DesignColors.InkSecondary),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onReload).padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
            items(hits, key = { it.key }, contentType = { "hit" }) { hit ->
                Box(refreshMotion()) { if (grid) HitTile(hit, icons[hit.source], hit.open) else HitRow(hit, icons[hit.source], hit.open) }
            }
            if (loading) {
                item(key = "loading", span = full, contentType = "loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
            }
        }
    }
}

/** A library item as a grid tile: its art square (round for an artist), its name and subtitle under it. */
@Composable
private fun HitTile(hit: SearchHit, sourceIcon: ImageVector?, onClick: () -> Unit) {
    val shape = if (hit.round) CircleShape else RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(bottom = CardTextBottom)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape), contentAlignment = Alignment.Center) {
            ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 40.dp) }
        }
        Text(
            hit.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = CardTextInset, end = CardTextInset),
        )
        Row(Modifier.padding(horizontal = CardTextInset), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            sourceIcon?.let { Icon(it, null, Modifier.size(12.dp), tint = DesignColors.InkFaint) }
            Text(
                hit.subtitle.orEmpty(),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
