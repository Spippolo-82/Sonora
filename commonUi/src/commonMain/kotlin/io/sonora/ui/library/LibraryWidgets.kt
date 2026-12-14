package io.sonora.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ChipTapArea
import io.ymusic.ui.ChipTextSize
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.TabLabel
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.UnderlineTabRow
import io.ymusic.ui.chipContentColor
import io.ymusic.ui.chipPadding
import io.ymusic.ui.chipSurface
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.detail_minutes
import io.ymusic.ui.resources.n_songs
import org.jetbrains.compose.resources.pluralStringResource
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
            Text(label, style = TextStyle(fontSize = ChipTextSize, fontWeight = FontWeight.Medium, color = content))
        }
    }
}

/** The Library's tab row — the shared [UnderlineTabRow] (2dp sliding underline) with text labels. */
@Composable
internal fun LibraryTabRow(selected: LibraryTab, dragProgress: () -> Float, onSelect: (LibraryTab) -> Unit) {
    UnderlineTabRow(selected, LibraryTab.entries, dragProgress, onSelect) { t, active ->
        TabLabel(stringResource(t.label), active)
    }
}

/** The back-row heading a drill-down (playlist / artist / album / genre / search result). Uses the
 *  exact row padding of a tab's sort toolbar ([PlaylistsToolbar]/[FoldersToolbar]) — same height, same
 *  insets — so drilling in from the list level doesn't shift the content. Passed as [SongList]'s
 *  header so it scrolls with the list rather than pinning above it. */
@Composable
internal fun DrillDownHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        // The 24dp arrow sits 4dp inside its 32dp button; a 12dp start puts the glyph on the 16dp content inset.
        modifier = Modifier.fillMaxWidth().height(LibrarySubToolbarHeight).padding(start = 12.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIcon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back), hitSize = 32.dp, tint = DesignColors.InkSoft, onClick = onBack)
        Text(
            title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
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
internal fun songsMeta(songs: List<MediaStoreItem>): String {
    val minutes = (songs.sumOf { it.durationMs ?: 0L } / 60_000L).toInt()
    return listOfNotNull(
        pluralStringResource(Res.plurals.n_songs, songs.size, songs.size),
        stringResource(Res.string.detail_minutes, minutes).takeIf { minutes > 0 },
    ).joinToString(" · ")
}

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
