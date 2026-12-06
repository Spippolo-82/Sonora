package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.ctx_albums
import io.ymusic.ui.resources.ctx_open_album
import io.ymusic.ui.resources.ctx_open_artist
import io.ymusic.ui.resources.ctx_shuffle
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.showcase_radio
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.ServerSong
import io.ymusic.ui.server.startServerRadio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.stringResource

/** What a Now Playing artist or album line opens: the playing song's album or artist, from its server or the Library. */
internal sealed interface ContextSubject {
    val artist: Boolean

    data class Server(val songId: String, override val artist: Boolean) : ContextSubject

    data class Library(val song: MediaStoreItem, override val artist: Boolean) : ContextSubject
}

private class ContextTrack(val title: String, val subtitle: String?, val playing: Boolean)

private class ContextAlbum(val key: String, val name: String, val subtitle: String?, val art: String?)

/** One level of the sheet: an album's tracks, or an artist's albums. */
private class ContextPage(
    val title: String,
    val subtitle: String?,
    val art: String?,
    val tracks: List<ContextTrack>,
    val albums: List<ContextAlbum>,
    val play: (index: Int, shuffle: Boolean) -> Unit,
    val canPlay: Boolean = tracks.isNotEmpty(),
)

/**
 * The playing song's album or artist in a sheet over Now Playing, as Rufin keeps the listener in the player: the album's
 * tracks or the artist's albums, Play, Shuffle and Radio, and the full page for whoever wants to leave.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContextSheet(coordinator: PlaybackCoordinator, subject: ContextSubject, onOpenPage: () -> Unit, onDismiss: () -> Unit) {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val current = coordinator.player.queue.collectAsStateWithLifecycle().value.currentItem
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var albumKey by remember(subject) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var page by remember(subject) { mutableStateOf<Result<ContextPage>?>(null) }
    val showingArtist = subject.artist && albumKey == null
    LaunchedEffect(subject, albumKey, attempt, server, current) {
        page = try {
            Result.success(
                when (subject) {
                    is ContextSubject.Server -> serverPage(coordinator, server ?: error("no server"), subject, albumKey, current)
                    is ContextSubject.Library -> libraryPage(coordinator, subject, albumKey, current)
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            coordinator.graph.logger?.fork("context-sheet")?.log(kmpcommon.log.Logger.Level.WARN, "context sheet load failed", e)
            Result.failure(e)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            val loaded = page?.getOrNull()
            when {
                page == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                loaded == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    TextButton(onClick = { attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
                }
                else -> {
                    Header(loaded, showingArtist, onBack = if (albumKey != null) ({ albumKey = null }) else null)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (loaded.canPlay) {
                            SheetAction(Icons.Default.PlayArrow, stringResource(Res.string.nd_play_all)) { onDismiss(); loaded.play(0, false) }
                            SheetAction(Icons.Default.Shuffle, stringResource(Res.string.ctx_shuffle)) { onDismiss(); loaded.play(0, true) }
                        }
                        val onServer = server
                        if (showingArtist && subject is ContextSubject.Server && onServer != null) {
                            SheetAction(Icons.Outlined.Radio, stringResource(Res.string.showcase_radio)) {
                                onDismiss()
                                scope.launch {
                                    try {
                                        startServerRadio(coordinator.player, onServer, subject.songId, coordinator.graph.downloads)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        snackbar(org.jetbrains.compose.resources.getString(io.ymusic.ui.server.errorText(e)))
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = DesignColors.Divider)
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        if (loaded.albums.isNotEmpty()) {
                            itemsIndexed(loaded.albums, key = { _, a -> "album-${a.key}" }) { _, album ->
                                AlbumRow(album) { albumKey = album.key }
                            }
                        }
                        itemsIndexed(loaded.tracks) { i, track ->
                            TrackRow(i, track) { onDismiss(); loaded.play(i, false) }
                        }
                    }
                    HorizontalDivider(color = DesignColors.Divider)
                    if (albumKey == null) {
                        val label = if (subject.artist) Res.string.ctx_open_artist else Res.string.ctx_open_album
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onDismiss(); onOpenPage() }.padding(horizontal = 24.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = DesignColors.InkSecondary)
                            Text(stringResource(label), color = DesignColors.Ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(page: ContextPage, artist: Boolean, onBack: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 24.dp, end = 24.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
        }
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            val shape = if (artist) RoundedCornerShape(32.dp) else RoundedCornerShape(8.dp)
            ArtImage(page.art, shape) { ThumbPlaceholder(if (artist) Icons.Outlined.Person else Icons.Outlined.Album, 28.dp) }
        }
        Column(Modifier.weight(1f)) {
            Text(page.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            page.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DesignColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick) {
        Icon(icon, null, Modifier.size(18.dp))
        Text(label, Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun AlbumRow(album: ContextAlbum, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            ArtImage(album.art, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.Album, 22.dp) }
        }
        Column(Modifier.weight(1f)) {
            Text(album.name, color = DesignColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            album.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DesignColors.InkSecondary, maxLines = 1) }
        }
    }
}

@Composable
private fun TrackRow(index: Int, track: ContextTrack, onClick: () -> Unit) {
    val color = if (track.playing) DesignColors.Accent else DesignColors.Ink
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .then(if (track.playing) Modifier.background(DesignColors.Accent.copy(alpha = 0.08f)) else Modifier)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${index + 1}", Modifier.width(24.dp), color = DesignColors.InkSecondary, style = MaterialTheme.typography.bodySmall)
        Column(Modifier.weight(1f)) {
            Text(track.title, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (track.playing) FontWeight.SemiBold else null)
            track.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = DesignColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

private suspend fun songCount(n: Int): String = getPluralString(Res.plurals.n_songs, n, n)

private fun minutes(ms: Long?): String? = ms?.takeIf { it > 0 }?.let { "${it / 60_000}:${((it / 1000) % 60).toString().padStart(2, '0')}" }

private suspend fun serverPage(
    coordinator: PlaybackCoordinator,
    server: MusicServer,
    subject: ContextSubject.Server,
    albumKey: String?,
    current: PlayableItem?,
): ContextPage {
    val song = server.song(subject.songId) ?: error("server song ${subject.songId} is gone")
    val playingId = (current as? PlayableItem.LocalMedia)?.uri?.let { ServerOffline.songIdOf(server, it, coordinator.graph.downloads) }
    val play: (List<ServerSong>) -> (Int, Boolean) -> Unit = { songs ->
        { index, shuffle ->
            coordinator.graph.processScope.launch {
                val (items, start) = ServerOffline.queue(server, songs, index, coordinator.graph.downloads)
                coordinator.playServer(items, start, shuffle)
            }
        }
    }
    val albumId = albumKey ?: song.albumId.takeIf { !subject.artist }
    if (albumId != null) {
        val songs = server.albumSongs(albumId)
        val first = songs.firstOrNull()
        val cover = (first?.coverId ?: song.coverId)?.let { server.coverUrl(it, 300) }
        return ContextPage(
            title = first?.album ?: song.album.orEmpty(),
            subtitle = listOfNotNull(first?.artist ?: song.artist, songCount(songs.size)).joinToString(" · "),
            art = cover,
            tracks = songs.map { ContextTrack(it.title, minutes(it.durationMs), it.id == playingId) },
            albums = emptyList(),
            play = play(songs),
        )
    }
    val artistId = song.artistId ?: error("server song ${subject.songId} has no artist")
    val albums = server.artistAlbums(artistId)
    return ContextPage(
        title = song.artist.orEmpty(),
        subtitle = getPluralString(Res.plurals.ctx_albums, albums.size, albums.size),
        art = server.artistInfo(artistId).imageUrl,
        tracks = emptyList(),
        albums = albums.map { album ->
            ContextAlbum(album.id, album.name, listOfNotNull(album.year?.toString()).joinToString(" · ").ifEmpty { null }, album.coverId?.let { server.coverUrl(it, 150) })
        },
        play = { _, _ -> },
    )
}

private suspend fun libraryPage(
    coordinator: PlaybackCoordinator,
    subject: ContextSubject.Library,
    albumKey: String?,
    current: PlayableItem?,
): ContextPage {
    val store = coordinator.graph.mediaStore ?: error("no media store")
    val all = store.allItems()
    val playingId = (current as? PlayableItem.LocalMedia)?.mediaId
    val artistName = subject.song.artist?.trim()
    val byArtist = all.filter { artistName != null && it.artist?.trim().equals(artistName, ignoreCase = true) }
    val albumName = albumKey ?: subject.song.album?.trim()?.takeIf { !subject.artist }
    if (albumName != null) {
        val pool = if (artistName != null && byArtist.any { it.album?.trim().equals(albumName, ignoreCase = true) }) byArtist else all
        val songs = pool.filter { it.album?.trim().equals(albumName, ignoreCase = true) }
            .sortedWith(compareBy({ it.trackNumber ?: Int.MAX_VALUE }, { it.title.lowercase() }))
        return ContextPage(
            title = albumName,
            subtitle = listOfNotNull(artistName, songs.firstNotNullOfOrNull { it.year }?.toString(), songCount(songs.size)).joinToString(" · "),
            art = songs.firstOrNull { hasArtSource(it) }?.let { localArtUrl(it) },
            tracks = songs.map { ContextTrack(it.title, minutes(it.durationMs), it.id == playingId) },
            albums = emptyList(),
            play = { index, shuffle -> coordinator.playLocal(songs, index, shuffle) },
        )
    }
    val albums = byArtist.groupBy { it.album?.trim().orEmpty() }.filterKeys { it.isNotEmpty() }
        .map { (name, songs) ->
            ContextAlbum(name, name, songs.firstNotNullOfOrNull { it.year }?.toString(), songs.firstOrNull { hasArtSource(it) }?.let { localArtUrl(it) })
        }
        .sortedBy { it.name.lowercase() }
    val loose = byArtist.filter { it.album.isNullOrBlank() }.sortedBy { it.title.lowercase() }
    return ContextPage(
        title = artistName.orEmpty(),
        subtitle = songCount(byArtist.size),
        art = byArtist.firstOrNull { hasArtSource(it) }?.let { localArtUrl(it) },
        tracks = loose.map { ContextTrack(it.title, minutes(it.durationMs), it.id == playingId) },
        albums = albums,
        canPlay = byArtist.isNotEmpty(),
        play = { index, shuffle ->
            when {
                shuffle -> coordinator.playLocal(byArtist, byArtist.indices.random(), true)
                loose.isNotEmpty() -> coordinator.playLocal(loose, index, false)
                else -> coordinator.playLocal(byArtist.sortedWith(compareBy({ it.album?.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE })), 0, false)
            }
        },
    )
}
