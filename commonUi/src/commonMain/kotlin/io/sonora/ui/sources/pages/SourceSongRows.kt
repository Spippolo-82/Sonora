package io.sonora.ui.sources.pages

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowBadge
import io.sonora.core.design.MediaRowHeader
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongRowEnd
import io.sonora.ui.library.formatDuration
import io.sonora.ui.library.songPress
import io.sonora.ui.widgets.PlayingBandPadding
import io.ymusic.ui.ArtImage
import io.ymusic.ui.InlineMarks
import io.ymusic.ui.ItemActions
import io.ymusic.ui.MoreMenuHitSize
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_downloaded
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_title
import org.jetbrains.compose.resources.stringResource

/** How a page lists its songs: an album's by number, a playlist's with their cover and [sourceIcon]. */
internal class SongListStyle(
    val numbered: Boolean,
    val sourceIcon: ImageVector?,
    val wide: Boolean,
    val playing: MediaUri?,
    val kept: Set<MediaUri>,
    /** Each row's place in the page's selection; null where songs are not picked together. */
    val pick: ((index: Int) -> RowPick)? = null,
)

internal fun LazyListScope.sourceSongs(
    tracks: List<CanonicalTrack>,
    style: SongListStyle,
    menu: (index: Int, CanonicalTrack) -> ItemActions,
    subtitle: (CanonicalTrack) -> String?,
    onPlay: (index: Int) -> Unit,
) {
    val columns = style.wide && !style.numbered
    if (columns) {
        item(contentType = "header") {
            MediaRowHeader(stringResource(Res.string.tag_title), listOf(stringResource(Res.string.tag_artist), stringResource(Res.string.tag_album)), "", MoreMenuHitSize)
        }
    }
    itemsIndexed(tracks, key = { index, track -> "$index-${track.uri}" }, contentType = { _, _ -> "song" }) { index, track ->
        val lead = if (style.numbered) MediaRowLead.Number(track.trackNumber ?: (index + 1)) else trackArt(track)
        val cells = if (columns) listOf(track.artistNames(), track.album?.title) else emptyList()
        SourceSongRow(track, lead, subtitle(track), cells, style, menu(index, track), style.pick?.invoke(index)) { onPlay(index) }
    }
}

private fun trackArt(track: CanonicalTrack) = MediaRowLead.Art(
    marks = { RowBadgeMarks(rememberCoverMark(track.uri, track.favorite, track.rating)) },
) { shape ->
    ArtImage(track.artworkUrl, shape) { ThumbPlaceholder(Symbols.Outlined.MusicNote, 22.dp) }
}

@Composable
private fun SourceSongRow(
    track: CanonicalTrack,
    lead: MediaRowLead,
    subtitle: String?,
    cells: List<String?>,
    style: SongListStyle,
    menu: ItemActions,
    pick: RowPick?,
    onClick: () -> Unit,
) {
    val playing = track.uri == style.playing
    SwipeActionsRow(menu.takeUnless { pick?.selecting == true }) {
        MediaRow(
            title = track.title,
            modifier = Modifier.songPress(pick, playing, menu, onClick),
            subtitle = subtitle,
            lead = lead,
            sourceIcon = style.sourceIcon,
            badge = if (track.uri in style.kept) MediaRowBadge(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded)) else null,
            playing = playing,
            duration = formatDuration(track.durationMs),
            columns = cells,
            marks = { if (style.numbered) InlineMarks(rememberCoverMark(track.uri, track.favorite, track.rating)) },
            contentPadding = if (playing) PlayingBandPadding else MediaRowPadding,
        ) { SongRowEnd(pick, menu, inFocusableItem = false) }
    }
}
