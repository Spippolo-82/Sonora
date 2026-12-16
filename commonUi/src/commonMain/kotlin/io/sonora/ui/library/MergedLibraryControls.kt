package io.sonora.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.playlists.NewPlaylistSheet
import io.sonora.ui.playlists.PlaylistTarget
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SmartPlaylistSheet
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortRoundButton
import io.ymusic.ui.SortState
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_filters_clear
import io.ymusic.ui.resources.library_sort_artist
import io.ymusic.ui.resources.library_sort_name
import io.ymusic.ui.resources.library_sort_source
import io.ymusic.ui.resources.library_view_grid
import io.ymusic.ui.resources.library_view_list
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_new
import io.ymusic.ui.resources.smart_new
import org.jetbrains.compose.resources.stringResource

/** The merged library's sort keys, in [SortState.index] order; the direction applies to each. */
internal val MergedSortLabels = listOf(Res.string.library_sort_name, Res.string.library_sort_artist, Res.string.library_sort_source)

/** The kinds as one connected button group, the picked one morphing into the pill. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LibraryKindGroup(kinds: List<SearchKind>, kind: SearchKind, onPick: (SearchKind) -> Unit) {
    if (kinds.size < 2) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        kinds.forEachIndexed { index, entry ->
            ToggleButton(
                checked = kind == entry,
                onCheckedChange = { onPick(entry) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(stringResource(entry.label), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** The clear button, one chip per source to keep only those, the shown sources' own actions and Sort. */
@Composable
internal fun MergedLibraryFilters(
    sources: List<LibrarySource>,
    holders: List<LibrarySource>,
    kind: SearchKind,
    picks: List<String>,
    sort: SortState,
    grid: Boolean,
    onPicks: (List<String>) -> Unit,
    onGrid: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(picks.isNotEmpty(), enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
            FilledTonalIconButton(onClick = { onPicks(emptyList()) }, Modifier.size(36.dp)) {
                Icon(Symbols.Default.Close, stringResource(Res.string.library_filters_clear), Modifier.size(18.dp))
            }
        }
        val scroll = rememberScrollState()
        Row(
            Modifier.weight(1f).fadingEnd(scroll).horizontalScroll(scroll),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (sources.size > 1) {
                sources.forEach { source ->
                    val on = source.key in picks
                    AppChip(source.label, selected = on, icon = source.icon.takeUnless { on }) {
                        onPicks(if (on) picks - source.key else picks + source.key)
                    }
                }
            }
        }
        holders.forEach { source -> source.actions?.invoke(kind) }
        SortControl(MergedSortLabels, sort)
        SortRoundButton(
            if (grid) Symbols.AutoMirrored.Outlined.List else Symbols.Outlined.GridView,
            stringResource(if (grid) Res.string.library_view_list else Res.string.library_view_grid),
        ) { onGrid(!grid) }
    }
}

/** Fades the row's last chips out while more of it scrolls in from the end. */
private fun Modifier.fadingEnd(scroll: ScrollState): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (scroll.canScrollForward) {
            val fade = 32.dp.toPx().coerceAtMost(size.width)
            drawRect(
                Brush.horizontalGradient(0f to Color.Black, 1f to Color.Transparent, startX = size.width - fade, endX = size.width),
                topLeft = Offset(size.width - fade, 0f),
                size = Size(fade, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** New playlist (wherever it is kept) and smart: their chips, while [showChips], and the sheets they open. */
@Composable
internal fun MergedPlaylistActions(graph: AppGraph, showChips: Boolean, onMixedPlaylist: (Long) -> Unit, onPlainCreated: () -> Unit) {
    var creatingPlain by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    val store = graph.mediaStore
    val adder = LocalPlaylistAdder.current
    if (creatingPlain && adder != null) {
        NewPlaylistSheet(adder, songs = null, onDismiss = { creatingPlain = false }) { created ->
            if (created is PlaylistTarget.Sonora) onMixedPlaylist(created.id) else onPlainCreated()
        }
    } else if (creatingPlain && store != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = emptyList(),
            onDismiss = { creatingPlain = false },
            onConfirm = { name ->
                store.createPlaylist(name)
                onPlainCreated()
            },
        )
    }
    if (creatingSmart) SmartPlaylistSheet(graph, initial = null, onDismiss = { creatingSmart = false })
    if (showChips) {
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (adder != null || store != null) LibraryChip(stringResource(Res.string.playlist_new), selected = false) { creatingPlain = true }
            LibraryChip(stringResource(Res.string.smart_new), selected = false) { creatingSmart = true }
        }
    }
}
