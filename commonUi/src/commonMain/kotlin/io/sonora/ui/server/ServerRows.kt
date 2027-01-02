package io.sonora.ui.server

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowBadge
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MediaRowPadding
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongRowEnd
import io.sonora.ui.library.entityMenu
import io.sonora.ui.library.songPress
import io.sonora.ui.widgets.LocalPlayingItem
import io.sonora.ui.widgets.PlayingBandPadding
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ItemActions
import io.ymusic.ui.RowBadgeMarks
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.nd_downloaded
import io.ymusic.ui.server.rememberAlbumMark
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AlbumRow(server: MusicServer, album: ServerAlbum, onClick: () -> Unit) {
    val cover = rememberCover(server, album.coverId)
    ListRow(
        title = album.name,
        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
        art = { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } },
        onClick = onClick,
        menu = entityMenu(album.canonical(server.account).withArtwork(cover)),
        marks = { RowBadgeMarks(rememberAlbumMark(server, album)) },
    )
}

@Composable
internal fun ArtistRow(server: MusicServer, artist: ServerArtist, liked: Boolean? = null, onClick: () -> Unit) {
    ListRow(
        title = artist.name,
        subtitle = artist.albumCount?.let { pluralStringResource(Res.plurals.n_albums, it, it) }.orEmpty(),
        art = { ThumbPlaceholder(Symbols.Outlined.Person, 24.dp) },
        onClick = onClick,
        menu = entityMenu(artist.canonical(server.account)),
        round = true,
        marks = { RowBadgeMarks(rememberCoverMark(ServerSource.uri(server.account, MediaEntityType.Artist, artist.id), liked, artist.rating), round = true) },
    )
}

/** The swipe actions of a server song where the page offers them. */
internal val LocalServerSongMenu = compositionLocalOf<((ServerSong) -> ItemActions)?> { null }

@Composable
internal fun SongRow(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean = false, pick: RowPick? = null, onClick: () -> Unit) =
    SwipeActionsRow(LocalServerSongMenu.current?.invoke(song).takeUnless { pick?.selecting == true }) { SongRowContent(server, song, showArt, downloaded, pick, onClick) }

/** The id on [server] of the song the player is on, null when it plays none of [server]'s. */
@Composable
internal fun playingSongId(server: MusicServer): String? {
    val item = LocalPlayingItem.current as? PlayableItem.LocalMedia ?: return null
    return remember(item, server) { server.songIdOf(item.uri) }
}

@Composable
private fun SongRowContent(server: MusicServer, song: ServerSong, showArt: Boolean, downloaded: Boolean, pick: RowPick?, onClick: () -> Unit) {
    val cover = if (showArt) rememberCover(server, song.coverId) else null
    ListRow(
        title = song.title,
        subtitle = if (showArt) listOfNotNull(song.artist, song.album).joinToString(" · ") else song.artist.orEmpty(),
        duration = song.durationMs?.let(::formatDuration),
        art = if (showArt) {
            { ArtImage(cover, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.Album, 24.dp) } }
        } else {
            null
        },
        leading = if (showArt) null else song.track?.toString(),
        downloaded = downloaded,
        onClick = onClick,
        menu = LocalServerSongMenu.current?.invoke(song),
        playing = playingSongId(server) == song.id,
        pick = pick,
        marks = {
            val uri = ServerSource.uri(server.account, MediaEntityType.Track, song.id)
            RowBadgeMarks(rememberCoverMark(uri, song.starred.takeIf { server.starsSongs }, song.rating))
        },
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
    art: (@Composable BoxScope.() -> Unit)?,
    onClick: () -> Unit,
    leading: String? = null,
    downloaded: Boolean = false,
    menu: ItemActions? = null,
    round: Boolean = false,
    duration: String? = null,
    playing: Boolean = false,
    pick: RowPick? = null,
    marks: (@Composable BoxScope.() -> Unit)? = null,
) {
    MediaRow(
        title = title,
        modifier = Modifier.songPress(pick, playing, menu, onClick),
        subtitle = subtitle,
        lead = art?.let { MediaRowLead.Art(round = round, marks = marks) { it() } } ?: leading?.toIntOrNull()?.let(MediaRowLead::Number),
        badge = if (downloaded) MediaRowBadge(Symbols.Outlined.DownloadDone, stringResource(Res.string.nd_downloaded)) else null,
        playing = playing,
        duration = duration,
        contentPadding = if (playing) PlayingBandPadding else MediaRowPadding,
    ) {
        SongRowEnd(pick, menu, inFocusableItem = false)
    }
}

internal fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val s = (total % 60).toString().padStart(2, '0')
    return "${total / 60}:$s"
}
