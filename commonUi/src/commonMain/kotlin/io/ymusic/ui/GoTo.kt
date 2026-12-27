package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.nowplaying.rememberTrackWithPages
import io.sonora.ui.widgets.ActionSheetHeader
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_go_to_album
import io.ymusic.ui.resources.menu_go_to_artist
import io.ymusic.ui.resources.menu_go_to_channel
import io.ymusic.ui.resources.menu_go_to_named
import org.jetbrains.compose.resources.stringResource

/** A page the player asks the app shell to open, leaving Now Playing. */
internal sealed interface GoToRequest {
    data class LibraryGroup(val kind: LibraryGroupKind, val song: MediaStoreItem) : GoToRequest

    /** The album or artist of a server song, looked up by the shell. */
    data class ServerSong(val songId: String, val artist: Boolean) : GoToRequest

    /** The album or artist of any other source's [track], looked up by the shell. */
    data class SourceTrack(val track: MediaUri, val artist: Boolean) : GoToRequest

    data class Channel(val url: String, val title: String) : GoToRequest

    /** The Devices page: linking devices and listening rooms. */
    data object Devices : GoToRequest

    /** A smart playlist that reads music servers' songs too. */
    data class SmartPlaylist(val id: Long) : GoToRequest
}

/** What the server page opens over its root, once it composes. */
internal sealed interface ServerReveal {
    data class Album(val album: ServerAlbum) : ServerReveal

    data class Artist(val artist: ServerArtist) : ServerReveal

    data class Playlist(val playlist: io.sonora.core.spi.server.ServerPlaylist) : ServerReveal

    /** One already canonical, as the fan-outs and other sources' pages hold them. */
    data class Entity(val entity: CanonicalEntity) : ServerReveal

    data class Genre(val genre: io.sonora.core.spi.server.ServerGenre) : ServerReveal

    /** The page's own root, as a second tap on its tab asks. */
    data object Root : ServerReveal
}

/** Where the current item leads: its artist, album and channel pages, each null when it has none. */
internal class GoToTargets(
    val artist: (() -> Unit)?,
    val artistName: String?,
    val album: (() -> Unit)?,
    val albumName: String?,
    val channel: (() -> Unit)?,
    val channelName: String?,
    /** What the artist and album lines open in a sheet, staying in the player. */
    val artistSubject: ContextSubject? = null,
    val albumSubject: ContextSubject? = null,
) {
    val isEmpty: Boolean get() = artist == null && album == null && channel == null
}

/** The current item's title; a tap slides up its Go to sheet, when it leads anywhere. */
@Composable
internal fun GoToTitle(
    coordinator: PlaybackCoordinator,
    current: PlayableItem?,
    status: PlaybackStatus,
    style: TextStyle,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    val targets = goToTargets(coordinator, current, status)
    var open by remember { mutableStateOf(false) }
    Text(
        current?.displayTitle.orEmpty(),
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = textAlign,
        modifier = modifier.then(if (!targets.isEmpty) Modifier.clickable { open = true } else Modifier),
    )
    if (open && current != null) GoToSheet(current, status, targets) { open = false }
}

/** The artist line under the title: a tap slides up the artist's sheet, or a video's Go to sheet. */
@Composable
internal fun GoToArtistLine(
    coordinator: PlaybackCoordinator,
    current: PlayableItem?,
    status: PlaybackStatus,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val text = artistText(current, status) ?: return
    val targets = goToTargets(coordinator, current, status)
    var sheet by remember { mutableStateOf(false) }
    val opens = targets.artistSubject != null || targets.channel != null
    Text(
        text,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.then(if (opens) Modifier.clickable { sheet = true } else Modifier),
    )
    if (sheet && current != null) GoToArtistSheet(coordinator, current, status, targets) { sheet = false }
}

/** What a tap on the artist opens: the artist's sheet, else the pages the item leads to. */
@Composable
internal fun GoToArtistSheet(coordinator: PlaybackCoordinator, current: PlayableItem, status: PlaybackStatus, targets: GoToTargets, onDismiss: () -> Unit) {
    val subject = targets.artistSubject
    if (subject != null) {
        ContextSheet(coordinator, subject, onOpenPage = { targets.artist?.invoke() }, onDismiss = onDismiss)
    } else {
        GoToSheet(current, status, targets, onDismiss)
    }
}

private fun artistOnlyText(current: PlayableItem?, status: PlaybackStatus): String? =
    if (current is PlayableItem.LocalMedia) current.artist?.takeIf { it.isNotBlank() } else artistText(current, status)

/** Go to as Rufin lays it out: the item's cover, title and subtitle, then one row per page it leads to. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoToSheet(current: PlayableItem, status: PlaybackStatus, targets: GoToTargets, onDismiss: () -> Unit) {
    val rows = buildList {
        targets.artist?.let {
            val label = targets.artistName?.let { name -> stringResource(Res.string.menu_go_to_named, name) }
                ?: stringResource(Res.string.menu_go_to_artist)
            add(Triple(Symbols.Outlined.Person, label, it))
        }
        targets.album?.let { add(Triple(Symbols.Outlined.Album, stringResource(Res.string.menu_go_to_album), it)) }
        targets.channel?.let {
            val label = targets.channelName?.let { name -> stringResource(Res.string.menu_go_to_named, name) }
                ?: stringResource(Res.string.menu_go_to_channel)
            add(Triple(Symbols.Outlined.AccountCircle, label, it))
        }
    }
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            val subtitle = listOfNotNull(artistOnlyText(current, status), targets.albumName ?: (current as? PlayableItem.LocalMedia)?.album)
                .filter { it.isNotBlank() }.joinToString(" · ")
            ActionSheetHeader(current.displayTitle, subtitle.ifEmpty { null }, current.displayThumbnailUrl, showArt = true, mark = null)
            SegmentedList(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                rows.forEach { (icon, label, action) ->
                    ListTile(label, icon = icon, trailing = { ListTileChevron() }) {
                        onDismiss()
                        action()
                    }
                }
            }
        }
    }
}

@Composable
internal fun goToTargets(coordinator: PlaybackCoordinator, current: PlayableItem?, status: PlaybackStatus): GoToTargets {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val local = current as? PlayableItem.LocalMedia
    val song by produceState<MediaStoreItem?>(null, local?.mediaId) {
        val mediaId = local?.mediaId ?: return@produceState
        value = coordinator.graph.mediaStore?.findItem(mediaId)
    }
    val emit: (GoToRequest) -> Unit = { coordinator.goTo.tryEmit(it) }
    val serverSongId = io.ymusic.ui.server.rememberServerSongId(server, local, coordinator.graph.downloads).value
    val librarySong = song
    val sourceTrack = rememberTrackWithPages(coordinator.graph, local).value
    val video = current as? PlayableItem.YtMedia
    val details = status.details?.takeIf { video != null && it.videoId == video.videoId }
    val channelUrl = video?.channelUrl ?: details?.channelUrl
    val channelName = (video?.displaySubtitle ?: details?.channelTitle)?.takeIf { it.isNotBlank() }
    val channel = channelUrl?.let { url -> { emit(GoToRequest.Channel(url, channelName.orEmpty())) } }
    return when {
        serverSongId != null -> GoToTargets(
            artist = { emit(GoToRequest.ServerSong(serverSongId, artist = true)) },
            artistName = local?.artist?.takeIf { it.isNotBlank() },
            album = { emit(GoToRequest.ServerSong(serverSongId, artist = false)) },
            albumName = local?.album?.takeIf { it.isNotBlank() },
            channel = null,
            channelName = null,
            artistSubject = ContextSubject.Server(serverSongId, artist = true),
            albumSubject = ContextSubject.Server(serverSongId, artist = false),
        )
        librarySong != null -> GoToTargets(
            artist = librarySong.artist?.takeIf { it.isNotBlank() }?.let { { emit(GoToRequest.LibraryGroup(LibraryGroupKind.Artist, librarySong)) } },
            artistName = librarySong.artist?.takeIf { it.isNotBlank() },
            album = librarySong.album?.takeIf { it.isNotBlank() }?.let { { emit(GoToRequest.LibraryGroup(LibraryGroupKind.Album, librarySong)) } },
            albumName = librarySong.album?.takeIf { it.isNotBlank() },
            channel = null,
            channelName = null,
            artistSubject = librarySong.artist?.takeIf { it.isNotBlank() }?.let { ContextSubject.Library(librarySong, artist = true) },
            albumSubject = librarySong.album?.takeIf { it.isNotBlank() }?.let { ContextSubject.Library(librarySong, artist = false) },
        )
        sourceTrack != null && local != null -> {
            val artist = local.artist?.takeIf { it.isNotBlank() }
            val album = local.album?.takeIf { it.isNotBlank() }
            GoToTargets(
                artist = artist?.let { { emit(GoToRequest.SourceTrack(sourceTrack, artist = true)) } },
                artistName = artist,
                album = album?.let { { emit(GoToRequest.SourceTrack(sourceTrack, artist = false)) } },
                albumName = album,
                channel = null,
                channelName = null,
                artistSubject = artist?.let { ContextSubject.Source(sourceTrack, artist = true) },
                albumSubject = album?.let { ContextSubject.Source(sourceTrack, artist = false) },
            )
        }
        else -> GoToTargets(artist = null, artistName = null, album = null, albumName = null, channel = channel, channelName = channelName)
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
