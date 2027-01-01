package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.marks.CoverMark
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.canStartRadio
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.library.deviceAlbum
import io.sonora.ui.library.entityMenu
import io.sonora.ui.library.songActions
import io.sonora.ui.nowplaying.sourceContextPage
import io.sonora.ui.server.canonical
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.PageNotice
import io.sonora.ui.widgets.PageNoticeAction
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.ctx_albums
import io.ymusic.ui.resources.ctx_open_album
import io.ymusic.ui.resources.ctx_open_artist
import io.ymusic.ui.resources.ctx_shuffle
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.page_load_failed
import io.ymusic.ui.resources.retry
import io.ymusic.ui.resources.showcase_radio
import io.ymusic.ui.server.ServerOffline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.stringResource

/** What a Now Playing artist or album line opens: the playing song's album or artist, from its server, the Library or any other source. */
internal sealed interface ContextSubject {
    val artist: Boolean

    data class Server(val songId: String, override val artist: Boolean) : ContextSubject

    data class Library(val song: MediaStoreItem, override val artist: Boolean) : ContextSubject

    data class Source(val track: MediaUri, override val artist: Boolean) : ContextSubject
}

/** A song of the sheet; [menu] is the same its rows have elsewhere. */
internal class ContextTrack(val title: String, val subtitle: String?, val playing: Boolean, val mark: MarkedItem? = null, val menu: @Composable () -> ItemActions?)

internal class ContextAlbum(val key: String, val name: String, val subtitle: String?, val art: String?, val mark: MarkedItem? = null, val menu: @Composable () -> ItemActions?)

/** One level of the sheet: an album's tracks, or an artist's albums. */
internal class ContextPage(
    val title: String,
    val subtitle: String?,
    val art: String?,
    val tracks: List<ContextTrack>,
    val albums: List<ContextAlbum>,
    val play: (index: Int, shuffle: Boolean) -> Unit,
    val canPlay: Boolean = tracks.isNotEmpty(),
    val mark: MediaUri? = null,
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
                    is ContextSubject.Source -> sourceContextPage(coordinator, subject, albumKey, current)
                },
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            coordinator.graph.logger?.fork("context-sheet")?.log(kmpcommon.log.Logger.Level.WARN, "context sheet load failed", e)
            Result.failure(e)
        }
    }
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
            val loaded = page?.getOrNull()
            when {
                page == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                loaded == null -> Box(Modifier.fillMaxWidth().height(280.dp)) {
                    PageNotice(
                        icon = Symbols.Outlined.CloudOff,
                        title = stringResource(Res.string.page_load_failed),
                        secondary = PageNoticeAction(stringResource(Res.string.retry), Symbols.Default.Refresh) { attempt++ },
                    )
                }
                else -> {
                    Header(coordinator, loaded, showingArtist, onBack = if (albumKey != null) ({ albumKey = null }) else null)
                    val seed = when (subject) {
                        is ContextSubject.Server -> server?.let { ServerSource.uri(it.account, MediaEntityType.Track, subject.songId) }
                        is ContextSubject.Source -> subject.track.takeIf { coordinator.graph.core.sources.canStartRadio(it) }
                        is ContextSubject.Library -> null
                    }
                    val radio: (() -> Unit)? = if (showingArtist && seed != null) {
                        {
                            onDismiss()
                            scope.launch {
                                try {
                                    coordinator.startRadio(seed)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    snackbar(io.ymusic.ui.server.errorText(e).load())
                                }
                            }
                        }
                    } else {
                        null
                    }
                    if (loaded.canPlay || radio != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (loaded.canPlay) {
                                Button(onClick = { onDismiss(); loaded.play(0, false) }, Modifier.weight(1f)) {
                                    Icon(Symbols.Default.PlayArrow, null, Modifier.size(ButtonDefaults.IconSize))
                                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                    Text(stringResource(Res.string.nd_play_all), maxLines = 1)
                                }
                                FilledTonalButton(onClick = { onDismiss(); loaded.play(0, true) }, Modifier.weight(1f)) {
                                    Icon(Symbols.Default.Shuffle, null, Modifier.size(ButtonDefaults.IconSize))
                                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                                    Text(stringResource(Res.string.ctx_shuffle), maxLines = 1)
                                }
                            }
                            radio?.let {
                                FilledTonalIconButton(onClick = it) { Icon(Symbols.Outlined.Radio, stringResource(Res.string.showcase_radio)) }
                            }
                        }
                    }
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
                    if (albumKey == null) {
                        val label = if (subject.artist) Res.string.ctx_open_artist else Res.string.ctx_open_album
                        SegmentedList(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                            ListTile(
                                stringResource(label),
                                icon = Symbols.AutoMirrored.Filled.OpenInNew,
                                trailing = { ListTileChevron() },
                            ) { onDismiss(); onOpenPage() }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(coordinator: PlaybackCoordinator, page: ContextPage, artist: Boolean, onBack: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 8.dp else 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
        }
        val shape = if (artist) CircleShape else RoundedCornerShape(12.dp)
        Box(Modifier.padding(end = 16.dp).size(56.dp)) {
            Box(Modifier.matchParentSize().clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                ArtImage(page.art, shape) { ThumbPlaceholder(if (artist) Symbols.Outlined.Person else Symbols.Outlined.Album, 26.dp) }
            }
            page.mark?.let { uri ->
                // The song names its album and artist without their marks, so these are asked of the source.
                val mark = rememberItemMark(coordinator, uri)
                RowBadgeMarks(CoverMark(mark.liked == true, mark.rating ?: 0), round = artist)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(page.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            page.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun AlbumRow(album: ContextAlbum, onClick: () -> Unit) {
    val menu = album.menu()
    MediaRow(
        title = album.name,
        modifier = Modifier.itemPress(onClick, menu),
        subtitle = album.subtitle,
        lead = MediaRowLead.Art(marks = { RowBadgeMarks(rememberCoverMark(album.mark)) }) { shape -> ArtImage(album.art, shape) { ThumbPlaceholder(Symbols.Outlined.Album, 22.dp) } },
        contentPadding = SheetRowPadding,
    ) { RowMenu(menu) }
}

@Composable
private fun TrackRow(index: Int, track: ContextTrack, onClick: () -> Unit) {
    val menu = track.menu()
    MediaRow(
        title = track.title,
        modifier = Modifier.itemPress(onClick, menu),
        lead = MediaRowLead.Number(index + 1),
        playing = track.playing,
        duration = track.subtitle,
        marks = { InlineMarks(rememberCoverMark(track.mark)) },
        contentPadding = SheetRowPadding,
    ) { RowMenu(menu) }
}

@Composable
private fun RowMenu(menu: ItemActions?) {
    if (menu != null && !menu.isEmpty) MoreMenu(menu)
}

private val SheetRowPadding = PaddingValues(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)

internal suspend fun songCount(n: Int): String = getPluralString(Res.plurals.n_songs, n, n)

internal fun minutes(ms: Long?): String? = ms?.takeIf { it > 0 }?.let { "${it / 60_000}:${((it / 1000) % 60).toString().padStart(2, '0')}" }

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
    fun marked(type: MediaEntityType, id: String, liked: Boolean? = null, stars: Int? = null) = MarkedItem(ServerSource.uri(server.account, type, id), liked, stars)
    val albumId = albumKey ?: song.albumId.takeIf { !subject.artist }
    if (albumId != null) {
        val songs = server.albumSongs(albumId)
        val first = songs.firstOrNull()
        val cover = (first?.coverId ?: song.coverId)?.let { server.coverUrl(it, 300) }
        return ContextPage(
            title = first?.album ?: song.album.orEmpty(),
            subtitle = listOfNotNull(first?.artist ?: song.artist, songCount(songs.size)).joinToString(" · "),
            art = cover,
            tracks = songs.map { ContextTrack(it.title, minutes(it.durationMs), it.id == playingId, marked(MediaEntityType.Track, it.id, it.starred.takeIf { server.starsSongs }, it.rating)) { entityMenu(it.canonicalTrack(server.account)) } },
            albums = emptyList(),
            play = play(songs),
            mark = ServerSource.uri(server.account, MediaEntityType.Album, albumId),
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
            ContextAlbum(album.id, album.name, listOfNotNull(album.year?.toString()).joinToString(" · ").ifEmpty { null }, album.coverId?.let { server.coverUrl(it, 150) }, marked(MediaEntityType.Album, album.id, album.starred.takeIf { server.starsAlbums }, album.rating)) { entityMenu(album.canonical(server.account)) }
        },
        play = { _, _ -> },
        mark = ServerSource.uri(server.account, MediaEntityType.Artist, artistId),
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
    val origins = coordinator.graph.tracks.copies().entries.associate { (track, file) -> file to track }
    fun track(song: MediaStoreItem): ContextTrack {
        val item = song.toLocalMedia()
        val uri = origins[item.uri] ?: coordinator.graph.tracks.uriOf(item)
        return ContextTrack(song.title, minutes(song.durationMs), song.id == playingId, uri?.let(::MarkedItem)) { songActions(song, coordinator, onSelect = null) }
    }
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
            tracks = songs.map(::track),
            albums = emptyList(),
            play = { index, shuffle -> coordinator.playLocal(songs, index, shuffle) },
            mark = LocalSource.markUri(MediaEntityType.Album, albumName),
        )
    }
    val albums = byArtist.groupBy { it.album?.trim().orEmpty() }.filterKeys { it.isNotEmpty() }
        .map { (name, songs) ->
            val art = songs.firstOrNull { hasArtSource(it) }?.let { localArtUrl(it) }
            ContextAlbum(name, name, songs.firstNotNullOfOrNull { it.year }?.toString(), art, LocalSource.markUri(MediaEntityType.Album, name)?.let(::MarkedItem)) { entityMenu(deviceAlbum(name, artistName, art)) }
        }
        .sortedBy { it.name.lowercase() }
    val loose = byArtist.filter { it.album.isNullOrBlank() }.sortedBy { it.title.lowercase() }
    return ContextPage(
        title = artistName.orEmpty(),
        subtitle = songCount(byArtist.size),
        art = byArtist.firstOrNull { hasArtSource(it) }?.let { localArtUrl(it) },
        tracks = loose.map(::track),
        albums = albums,
        canPlay = byArtist.isNotEmpty(),
        mark = LocalSource.markUri(MediaEntityType.Artist, artistName),
        play = { index, shuffle ->
            when {
                shuffle -> coordinator.playLocal(byArtist, byArtist.indices.random(), true)
                loose.isNotEmpty() -> coordinator.playLocal(loose, index, false)
                else -> coordinator.playLocal(byArtist.sortedWith(compareBy({ it.album?.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE })), 0, false)
            }
        },
    )
}
