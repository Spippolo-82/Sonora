package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.playhistory.PlayAgainSession
import io.ymusic.ui.playhistory.mediaItemsByPlayHistoryCodes
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.home_playlists
import io.ymusic.ui.resources.library_no_songs
import io.ymusic.ui.resources.local_home_browse
import io.ymusic.ui.resources.local_home_most_played
import io.ymusic.ui.resources.local_home_recent
import io.ymusic.ui.resources.local_home_resume
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.server_see_all
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** An album of the local library, as its songs' tags group them. */
private class LocalAlbum(val name: String, val artist: String?, val year: Int?, val songs: List<MediaStoreItem>) {
    val addedAt: Long = songs.maxOf { it.createdAt }
}

private class LocalHomeData(
    val albums: List<LocalAlbum>,
    val recent: List<LocalAlbum>,
    val mostPlayed: List<LocalAlbum>,
    val sessions: List<PlayAgainSession>,
    val playlists: List<LocalPlaylist>,
)

private class LocalPlaylist(val id: Long, val name: String, val size: Int, val art: String?)

private const val LOCAL_SHELF_SIZE = 15

/**
 * The local source's Home, on the server Home's model: a showcase of albums picked at random, the queues to resume,
 * the albums added lately and the ones played the most. With no music indexed yet it is Play again.
 */
@Composable
internal fun LocalHomeScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val store = graph.mediaStore
    if (store == null) {
        PlayAgainScreen(graph, coordinator)
        return
    }
    val history = graph.playHistory
    val log = remember { graph.logger?.fork("local-home") }
    var data by remember { mutableStateOf<LocalHomeData?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableIntStateOf(0) }
    LaunchedEffect(store, history, reloads) {
        merge(store.itemsChanges(), history?.changes ?: emptyFlow(), history?.playAgain?.changes ?: emptyFlow())
            .onStart { emit(Unit) }
            .conflate()
            .map { }
            .collect {
                try {
                    data = withContext(Dispatchers.IO) {
                        val songs = store.allItems()
                        val albums = songs.filter { !it.album.isNullOrBlank() }.groupBy { it.album!! }.map { (name, tracks) ->
                            val sorted = tracks.sortedWith(compareBy({ it.trackNumber ?: Int.MAX_VALUE }, { it.title }))
                            LocalAlbum(name, tracks.mapNotNull { it.artist }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key, tracks.firstNotNullOfOrNull { it.year }, sorted)
                        }
                        val byName = albums.associateBy { it.name }
                        val top = history?.localTopChart()?.let { mediaItemsByPlayHistoryCodes(songs, it) }.orEmpty()
                        LocalHomeData(
                            albums = albums,
                            recent = albums.sortedByDescending { it.addedAt }.take(LOCAL_SHELF_SIZE),
                            mostPlayed = top.mapNotNull { it.album?.let(byName::get) }.distinct().take(LOCAL_SHELF_SIZE),
                            sessions = history?.playAgain?.sessions().orEmpty(),
                            playlists = store.playlists().map { playlist ->
                                val details = store.playlistItemDetails(playlist.id)
                                val art = details.sortedByDescending { it.addedAt }.firstOrNull { hasArtSource(it.mediaItem) }?.let { localArtUrl(it.mediaItem) }
                                LocalPlaylist(playlist.id, playlist.name, details.size, art)
                            },
                        )
                    }
                    errorCode = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.captureUnlessEnvironmental(TechnicalException("E60069", "local home failed to load", cause = e))
                    errorCode = "E60069"
                }
            }
    }
    val code = errorCode
    val loaded = data
    when {
        code != null -> ErrorState(code) { reloads++ }
        loaded == null -> CenteredBox { CircularProgressIndicator() }
        loaded.albums.isEmpty() && loaded.sessions.isEmpty() -> {
            val navigate = LocalNavigateToSection.current
            EmptyState(
                stringResource(Res.string.library_no_songs),
                actionLabel = stringResource(Res.string.local_home_browse),
                onReload = { navigate(AppSection.Library) },
            )
        }
        else -> LocalHomeContent(graph, coordinator, loaded) { reloads++ }
    }
}

@Composable
private fun LocalHomeContent(graph: AppGraph, coordinator: PlaybackCoordinator, data: LocalHomeData, onPlaylistsChanged: () -> Unit) {
    val goToGroup = LocalGoToLibraryGroup.current
    val navigate = LocalNavigateToSection.current
    val openAlbum: (LocalAlbum) -> Unit = { album -> goToGroup?.invoke(LibraryGroupKind.Album, album.songs.first()) }
    val picks = remember(data.albums.size) { data.albums.shuffled().take(5) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
        TrackScroll { false }
        Showcase(picks, busy = false) { album ->
            ShowcaseSlide(
                title = album.name,
                subtitle = album.artist,
                facts = listOfNotNull(album.year?.toString(), pluralStringResource(Res.plurals.n_songs, album.songs.size, album.songs.size)).joinToString(" · "),
                onOpen = { openAlbum(album) },
                primary = ShowcaseAction(Icons.Default.PlayArrow, stringResource(Res.string.cd_play), onClick = { coordinator.playLocal(album.songs, 0, shuffle = false) }),
                secondary = ShowcaseAction(Icons.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { coordinator.playLocal(album.songs, album.songs.indices.random(), shuffle = true) }),
            ) { ArtImage(localArtUrl(album.songs.first()), ShowcaseCoverShape) { ThumbPlaceholder(Icons.Outlined.Album, 48.dp) } }
        }
        if (data.sessions.isNotEmpty()) ResumeShelf(graph, coordinator, data.sessions) { navigate(AppSection.PlayAgain) }
        PlaylistShelf(graph, data.playlists, onPlaylistsChanged)
        AlbumShelf(stringResource(Res.string.local_home_recent), data.recent, openAlbum) { navigate(AppSection.Library) }
        AlbumShelf(stringResource(Res.string.local_home_most_played), data.mostPlayed, openAlbum, onSeeAll = null)
    }
}

@Composable
private fun ShelfTitle(title: String, onSeeAll: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (onSeeAll != null) TextButton(onClick = onSeeAll) { Text(stringResource(Res.string.server_see_all)) }
    }
}

@Composable
private fun AlbumShelf(title: String, albums: List<LocalAlbum>, onAlbum: (LocalAlbum) -> Unit, onSeeAll: (() -> Unit)?) {
    if (albums.isEmpty()) return
    ShelfTitle(title, onSeeAll)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(albums, key = { it.name }) { album ->
            ShelfCard(localArtUrl(album.songs.first()), album.name, album.artist, Icons.Outlined.Album) { onAlbum(album) }
        }
    }
}

@Composable
private fun ResumeShelf(graph: AppGraph, coordinator: PlaybackCoordinator, sessions: List<PlayAgainSession>, onSeeAll: () -> Unit) {
    val scope = rememberCoroutineScope()
    val showSnackbar = LocalSnackbar.current
    val log = remember { graph.logger?.fork("local-home") }
    var failed by remember { mutableStateOf(false) }
    if (failed) {
        val message = errorMessage("E60070")
        LaunchedEffect(message) {
            showSnackbar(message)
            failed = false
        }
    }
    ShelfTitle(stringResource(Res.string.local_home_resume), onSeeAll)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(sessions.take(LOCAL_SHELF_SIZE), key = { it.queueId }) { session ->
            ShelfCard(session.thumbnailUrl, session.title, session.subtitle, Icons.Default.MusicNote) {
                scope.launch {
                    try {
                        if (!coordinator.playAgain(session)) failed = true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.captureError(TechnicalException("E60070", "local home queue failed to resume", cause = e), prop = mapOf("queueId" to session.queueId))
                        failed = true
                    }
                }
            }
        }
    }
}

/** The user's playlists, a "New playlist" card first; a card opens its playlist in the Library. */
@Composable
private fun PlaylistShelf(graph: AppGraph, playlists: List<LocalPlaylist>, onChanged: () -> Unit) {
    val store = graph.mediaStore ?: return
    val navigate = LocalNavigateToSection.current
    val reveal = LocalLibraryPlaylistReveal.current
    val showSnackbar = LocalSnackbar.current
    val log = remember { graph.logger?.fork("local-home") }
    val failedMessage = errorMessage("E60071")
    var creating by remember { mutableStateOf(false) }
    val open: (Long, String) -> Unit = { id, name ->
        reveal?.value = id to name
        navigate(AppSection.Library)
    }
    if (creating) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = playlists.map { it.name },
            onDismiss = { creating = false },
            onConfirm = { name ->
                try {
                    val created = store.createPlaylist(name)
                    onChanged()
                    open(created.id, created.name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.captureUnlessEnvironmental(TechnicalException("E60071", "local home playlist failed to create", cause = e))
                    showSnackbar(failedMessage)
                }
            },
        )
    }
    ShelfTitle(stringResource(Res.string.home_playlists)) { navigate(AppSection.Library) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "new") {
            ShelfCard(null, stringResource(Res.string.playlist_create_title), null, Icons.Default.Add) { creating = true }
        }
        items(playlists, key = { it.id }) { playlist ->
            ShelfCard(playlist.art, playlist.name, pluralStringResource(Res.plurals.n_songs, playlist.size, playlist.size), Icons.AutoMirrored.Outlined.QueueMusic) {
                open(playlist.id, playlist.name)
            }
        }
    }
}

private val ShelfCardSize = 140.dp

@Composable
private fun ShelfCard(art: String?, title: String, subtitle: String?, placeholder: ImageVector, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Column(Modifier.width(ShelfCardSize).clip(shape).clickable(onClick = onClick)) {
        Box(Modifier.size(ShelfCardSize).clip(shape)) {
            ArtImage(art, shape) { ThumbPlaceholder(placeholder, 40.dp) }
        }
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
