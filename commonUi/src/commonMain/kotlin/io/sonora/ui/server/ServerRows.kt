package io.sonora.ui.server

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ItemActions
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_album_count
import io.ymusic.ui.resources.nd_downloaded
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AlbumRow(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    ListRow(
        title = album.name,
        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
        art = { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } },
        onClick = onClick,
    )
}

@Composable
internal fun ArtistRow(artist: ServerArtist, onClick: () -> Unit) {
    ListRow(
        title = artist.name,
        subtitle = artist.albumCount?.let { stringResource(Res.string.nd_album_count, it) }.orEmpty(),
        art = { ThumbPlaceholder(Symbols.Outlined.Person, 24.dp) },
        onClick = onClick,
    )
}

/** The swipe actions of a server song where the page offers them. */
internal val LocalServerSongMenu = compositionLocalOf<((ServerSong) -> ItemActions)?> { null }

@Composable
internal fun SongRow(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean = false, onClick: () -> Unit) =
    SwipeActionsRow(LocalServerSongMenu.current?.invoke(song)?.swipe.orEmpty()) { SongRowContent(server, song, showArt, downloaded, onClick) }

@Composable
private fun SongRowContent(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean, onClick: () -> Unit) {
    val cover = if (showArt) rememberCover(server, song.coverId) else null
    ListRow(
        title = song.title,
        subtitle = listOfNotNull(song.artist, song.durationMs?.let(::formatDuration)).joinToString(" · "),
        art = if (showArt) {
            { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } }
        } else {
            null
        },
        leading = if (showArt) null else song.track?.toString(),
        downloaded = downloaded,
        onClick = onClick,
        menu = LocalServerSongMenu.current?.invoke(song),
    )
}

@Composable
internal fun rememberCover(server: MusicServer, id: String?): String? {
    var url by remember(server, id) { mutableStateOf<String?>(null) }
    LaunchedEffect(server, id) {
        if (id == null) return@LaunchedEffect
        url = try {
            server.coverUrl(id, size = 300)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    return url
}

@Composable
internal fun ListRow(
    title: String,
    subtitle: String,
    art: (@Composable androidx.compose.foundation.layout.BoxScope.() -> Unit)?,
    onClick: () -> Unit,
    leading: String? = null,
    downloaded: Boolean = false,
    menu: ItemActions? = null,
) {
    Row(
        Modifier.fillMaxWidth().itemPress(onClick, menu).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            art != null -> Box(Modifier.size(48.dp), content = art)
            leading != null -> Text(leading, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(32.dp))
        }
        if (art != null) Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (downloaded) {
            Icon(
                Symbols.Outlined.DownloadDone,
                stringResource(Res.string.nd_downloaded),
                Modifier.padding(start = 8.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

internal fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = (total % 60).toString().padStart(2, '0')
    return "${total / 60}:$s"
}
