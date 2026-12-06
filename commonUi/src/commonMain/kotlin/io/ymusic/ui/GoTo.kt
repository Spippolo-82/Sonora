package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_go_to_channel
import io.ymusic.ui.server.ServerAlbum
import io.ymusic.ui.server.ServerArtist
import org.jetbrains.compose.resources.stringResource

/** A page the player asks the app shell to open, leaving Now Playing. */
internal sealed interface GoToRequest {
    data class LibraryGroup(val kind: LibraryGroupKind, val song: MediaStoreItem) : GoToRequest

    /** The album or artist of a server song, looked up by the shell. */
    data class ServerSong(val songId: String, val artist: Boolean) : GoToRequest

    data class Channel(val url: String, val title: String) : GoToRequest
}

/** What the server page opens over its root, once it composes. */
internal sealed interface ServerReveal {
    data class Album(val album: ServerAlbum) : ServerReveal

    data class Artist(val artist: ServerArtist) : ServerReveal
}

/** The current item's title; a tap offers its album, artist or channel page, when it has any. */
@Composable
internal fun GoToTitle(
    coordinator: PlaybackCoordinator,
    current: PlayableItem?,
    status: PlaybackStatus,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val entries = goToEntries(coordinator, current, status)
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Text(
            current?.displayTitle.orEmpty(),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            modifier = if (entries.isNotEmpty()) Modifier.clickable { open = true } else Modifier,
        )
        if (!open) return@Box
        val dismiss = { open = false }
        if (sheetMenus) {
            ActionSheet(ItemActions(entries, title = current?.displayTitle), onDismiss = dismiss)
        } else {
            DropdownMenu(expanded = true, onDismissRequest = dismiss) {
                entries.forEach { (label, action) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { action(); dismiss() })
                }
            }
        }
    }
}

@Composable
private fun goToEntries(coordinator: PlaybackCoordinator, current: PlayableItem?, status: PlaybackStatus): List<Pair<String, () -> Unit>> {
    val goToArtist = stringResource(Res.string.menu_go_to_artist)
    val goToAlbum = stringResource(Res.string.menu_go_to_album)
    val goToChannel = stringResource(Res.string.menu_go_to_channel)
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val local = current as? PlayableItem.LocalMedia
    val song by produceState<MediaStoreItem?>(null, local?.mediaId) {
        val mediaId = local?.mediaId ?: return@produceState
        value = coordinator.graph.mediaStore?.findItem(mediaId)
    }
    val emit: (GoToRequest) -> Unit = { coordinator.goTo.tryEmit(it) }
    return buildList {
        val serverSongId = local?.uri?.let { server?.songIdOf(it) }
        val librarySong = song
        when {
            serverSongId != null -> {
                add(goToAlbum to { emit(GoToRequest.ServerSong(serverSongId, artist = false)) })
                add(goToArtist to { emit(GoToRequest.ServerSong(serverSongId, artist = true)) })
            }
            librarySong != null -> {
                add(goToAlbum to { emit(GoToRequest.LibraryGroup(LibraryGroupKind.Album, librarySong)) })
                add(goToArtist to { emit(GoToRequest.LibraryGroup(LibraryGroupKind.Artist, librarySong)) })
            }
        }
        val video = current as? PlayableItem.YtMedia
        val details = status.details?.takeIf { video != null && it.videoId == video.videoId }
        val url = video?.channelUrl ?: details?.channelUrl
        if (url != null) {
            val title = video?.displaySubtitle ?: details?.channelTitle.orEmpty()
            add(goToChannel to { emit(GoToRequest.Channel(url, title)) })
        }
    }
}

/** The page [request] names: null when the server no longer has the song, or it names no artist. */
internal suspend fun serverReveal(coordinator: PlaybackCoordinator, request: GoToRequest.ServerSong): ServerReveal? {
    val server = coordinator.autoDj.server.value ?: return null
    val song = server.song(request.songId) ?: return null
    return if (request.artist) {
        val artistId = song.artistId ?: return null
        ServerReveal.Artist(ServerArtist(artistId, song.artist.orEmpty(), albumCount = null))
    } else {
        val albumId = song.albumId ?: return null
        ServerReveal.Album(ServerAlbum(albumId, song.album.orEmpty(), song.artist, song.artistId, year = null, songCount = 0, coverId = song.coverId))
    }
}
