package io.sonora.ui.server

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowBadge
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.widgets.PlayingBandPadding
import io.sonora.ui.widgets.playingBand
import io.ymusic.ui.ItemActions
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_downloaded
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_title
import org.jetbrains.compose.resources.stringResource

/** The columns over a wide page's songs: number, title, then artist and album for a playlist, and the length. */
@Composable
internal fun TrackTableHeader(showArtists: Boolean) {
    val style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Column(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("#", style = style, textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.tag_title), style = style, modifier = Modifier.weight(2f))
            if (showArtists) {
                Text(stringResource(Res.string.tag_artist), style = style, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
                Text(stringResource(Res.string.tag_album), style = style, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
            }
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                Icon(Symbols.Outlined.Schedule, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
    }
}

@Composable
internal fun TableTrackRow(song: ServerSong, number: Int, showArtists: Boolean, downloaded: Boolean, menu: ItemActions?, playing: Boolean = false, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().playingBand(playing).itemPress(onClick, menu).padding(horizontal = if (playing) 8.dp else 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(number.toString(), style = MaterialTheme.typography.bodyMedium, color = muted, textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(2f), verticalAlignment = Alignment.CenterVertically) {
            Text(song.title, style = MaterialTheme.typography.bodyLarge, color = if (playing) MaterialTheme.colorScheme.primary else Color.Unspecified, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            if (downloaded) {
                Icon(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded), Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        if (showArtists) {
            Text(song.artist.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
            Text(song.album.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f).padding(start = 12.dp))
        }
        Text(
            song.durationMs?.let(::formatDuration).orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(56.dp),
        )
        if (menu != null && menu.entries.isNotEmpty()) MoreMenu(menu, inFocusableItem = false)
    }
}

@Composable
internal fun TrackRow(song: ServerSong, number: Int, showArtist: Boolean, downloaded: Boolean, menu: ItemActions?, playing: Boolean = false, onClick: () -> Unit) =
    SwipeActionsRow(menu?.swipe.orEmpty()) { TrackRowContent(song, number, showArtist, downloaded, menu, playing, onClick) }

@Composable
private fun TrackRowContent(song: ServerSong, number: Int, showArtist: Boolean, downloaded: Boolean, menu: ItemActions?, playing: Boolean, onClick: () -> Unit) {
    MediaRow(
        title = song.title,
        modifier = Modifier.playingBand(playing).itemPress(onClick, menu),
        subtitle = song.artist?.takeIf { showArtist },
        lead = MediaRowLead.Number(number),
        badge = if (downloaded) MediaRowBadge(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded)) else null,
        playing = playing,
        duration = song.durationMs?.let(::formatDuration),
        contentPadding = if (playing) PlayingBandPadding else MediaRowPadding,
    ) {
        if (menu != null && menu.entries.isNotEmpty()) MoreMenu(menu, inFocusableItem = false)
    }
}
