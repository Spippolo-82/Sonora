package io.ymusic.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.marks.CoverMark
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerSource
import io.ymusic.ui.LocalAlbum
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ShowcaseFavorite
import io.ymusic.ui.load
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberItemMark

/** The showcase heart of [album]: as its list says until the marks have asked the server. */
@Composable
internal fun rememberShowcaseAlbumFavorite(server: MusicServer?, album: ServerAlbum): ShowcaseFavorite? {
    val playback = LocalPlayback.current
    if (server == null || playback == null) return null
    val snackbar = LocalSnackbar.current
    val marks = playback.graph.marks
    val uri = remember(server, album.id) { ServerSource.uri(server.account, MediaEntityType.Album, album.id) }
    var asked by remember(uri) { mutableStateOf(false) }
    val mark by remember(uri) { marks.mark(uri) }.collectAsState(null)
    LaunchedEffect(uri) { asked = marks.likedNow(uri) != null }
    val kept = mark
    val liked = if (kept != null && (asked || kept.likeWaiting)) kept.liked else album.starred
    return ShowcaseFavorite(liked) { playback.setLiked(uri, !liked) { snackbar(errorText(it).load()) } }
}

/** The showcase heart of a device album, kept here. */
@Composable
internal fun rememberShowcaseAlbumFavorite(album: LocalAlbum): ShowcaseFavorite? {
    val playback = LocalPlayback.current ?: return null
    val mark = rememberItemMark(playback, remember(album.name) { LocalSource.markUri(MediaEntityType.Album, album.name) })
    return mark.toggleLike?.let { ShowcaseFavorite(mark.liked == true, it) }
}

/** What [album]'s cover shows; a server that keeps no hearts for albums leaves that to this device. */
@Composable
internal fun rememberAlbumMark(server: MusicServer, album: ServerAlbum): CoverMark {
    val uri = remember(server, album.id) { ServerSource.uri(server.account, MediaEntityType.Album, album.id) }
    return rememberCoverMark(uri, album.starred.takeIf { server.starsAlbums }, album.rating)
}
