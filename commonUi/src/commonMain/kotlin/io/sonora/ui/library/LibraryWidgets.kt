package io.sonora.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.TabPill
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ChipTapArea
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.LocalScrollHost
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.albumFacts
import io.ymusic.ui.chipContentColor
import io.ymusic.ui.chipPadding
import io.ymusic.ui.chipSurface
import io.ymusic.ui.chromeTinted
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import org.jetbrains.compose.resources.stringResource

/** The outlined chip from the mockup's quick-action row (`.qa .q`). */
@Composable
internal fun LibraryChip(label: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val content = chipContentColor(selected)
    val leading = icon ?: Symbols.Default.Check.takeIf { selected }
    ChipTapArea(onClick, selected = selected) { indication ->
        Row(
            Modifier
                .chipSurface(selected)
                .then(indication)
                .chipPadding(leadingIcon = leading != null),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) Icon(leading, null, Modifier.size(16.dp), tint = content)
            Text(label, style = MaterialTheme.typography.labelLarge, color = content)
        }
    }
}

/** The Library's tabs as a scrolling row of [TabPill]s. */
@Composable
internal fun LibraryTabRow(selected: LibraryTab, onSelect: (LibraryTab) -> Unit) {
    val tabs = LibraryTab.entries
    val listState = rememberLazyListState()
    LaunchedEffect(selected) { listState.animateScrollToItem((tabs.indexOf(selected) - 1).coerceAtLeast(0)) }
    LazyRow(
        Modifier.fillMaxWidth(),
        state = listState,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(tabs.size) { i -> TabPill(stringResource(tabs[i].label), selected = tabs[i] == selected) { onSelect(tabs[i]) } }
    }
}

/** The back-row heading a drill-down (playlist / artist / album / genre / search result). Uses the
 *  exact row padding of a tab's sort toolbar ([PlaylistsToolbar]/[FoldersToolbar]) — same height, same
 *  insets — so drilling in from the list level doesn't shift the content. Passed as [SongList]'s
 *  header so it scrolls with the list rather than pinning above it. */
@Composable
internal fun DrillDownHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        // The 24dp arrow sits 12dp inside its 48dp button; a 4dp start puts the glyph on the 16dp content inset.
        modifier = Modifier.fillMaxWidth().chromeTinted(LocalScrollHost.current).height(LibrarySubToolbarHeight).padding(start = 4.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIcon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back), hitSize = 48.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant, onClick = onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Fills the gap so [trailing] (a sort control) sits at the end padding — the same right
            // edge as the list-level toolbar's sort control, so it doesn't shift on drill-in.
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** "12 songs · 48 min" for a page of [songs]. */
@Composable
internal fun songsFacts(songs: List<MediaStoreItem>): List<ShowcaseFact> =
    albumFacts(null, songs.size, songs.sumOf { it.durationMs ?: 0L }.takeIf { it > 0 })

@Composable
internal fun LibraryThumb(
    icon: ImageVector,
    badge: String?,
    artUrl: String? = null,
    corner: Dp = 10.dp,
    badgeColor: Color = DesignColors.BadgeInk,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(shape),
        contentAlignment = Alignment.Center,
    ) {
        ArtImage(artUrl, shape) {
            ThumbPlaceholder(icon, 21.dp)
        }
        badge?.let {
            Text(
                it,
                style = TextStyle(fontSize = 9.sp, color = Color.White),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(badgeColor, RoundedCornerShape(3.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

internal fun formatDuration(ms: Long?): String? {
    if (ms == null || ms <= 0) return null
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return "$min:${sec.toString().padStart(2, '0')}"
}

/** Play and Shuffle over a list of songs: filled and tonal, sharing the row. */
@Composable
internal fun PlayShuffleButtons(onPlay: () -> Unit, onShuffle: () -> Unit, onDownload: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onPlay, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1)
        }
        FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.Shuffle, null, Modifier.size(ButtonDefaults.IconSize))
            Spacer(Modifier.size(ButtonDefaults.IconSpacing))
            Text(stringResource(Res.string.nd_shuffle), maxLines = 1)
        }
        onDownload?.let { FilledTonalIconButton(onClick = it) { Icon(MenuIcons.Download, stringResource(Res.string.cd_download)) } }
    }
}
