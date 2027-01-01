package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.songOfEachArtist
import io.sonora.core.model.MediaEntityType
import io.sonora.core.spi.LocalSource
import io.sonora.ui.home.FavoriteAlbumsShelf
import io.sonora.ui.home.FavoriteArtistOpeners
import io.sonora.ui.home.FavoriteArtistsShelf
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.library.deviceAlbum
import io.sonora.ui.library.entityMenu
import io.sonora.ui.sources.ActiveSources
import io.sonora.ui.widgets.ArtShelfCard
import io.sonora.ui.widgets.CoverLabel
import io.sonora.ui.widgets.HomeShelfHeader
import io.sonora.ui.widgets.NewShelfCard
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.icons.Symbols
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
import io.ymusic.ui.resources.play_again_on_device
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.server.rememberShowcaseAlbumFavorite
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
internal class LocalAlbum(val name: String, val artist: String?, val year: Int?, val songs: List<MediaStoreItem>) {
    val addedAt: Long = songs.maxOf { it.createdAt }
}

private class LocalHomeData(
    val albums: List<LocalAlbum>,
    /** A song of each artist. */
    val artists: List<MediaStoreItem>,
    val recent: List<LocalAlbum>,
    val mostPlayed: List<LocalAlbum>,
    val sessions: List<PlayAgainSession>,
    val playlists: List<LocalPlaylist>,
)

private class LocalPlaylist(val id: Long, val name: String, val size: Int, val art: String?)

internal const val LOCAL_SHELF_SIZE = 15

private val DeviceOnly = ActiveSources.only(AppSource.Local.key)

internal fun localAlbums(songs: List<MediaStoreItem>): List<LocalAlbum> =
    songs.filter { !it.album.isNullOrBlank() }.groupBy { it.album!! }.map { (name, tracks) ->
        val sorted = tracks.sortedWith(compareBy({ it.trackNumber ?: Int.MAX_VALUE }, { it.title }))
        LocalAlbum(name, tracks.mapNotNull { it.artist }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key, tracks.firstNotNullOfOrNull { it.year }, sorted)
    }

/**
 * The local source's Home, on the server Home's model: a showcase of albums picked at random, the queues to resume,
 * the albums added lately, the favorite albums and artists and the albums played the most. With no music indexed yet it is Play again.
 */
@Composable
internal fun LocalHomeScreen(graph: AppGraph, coordinator: PlaybackCoordinator, onFavorites: (LibraryAsk) -> Unit) {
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
                        val albums = localAlbums(songs)
                        val byName = albums.associateBy { it.name }
                        val top = history?.localTopChart()?.let { mediaItemsByPlayHistoryCodes(songs, it) }.orEmpty()
                        LocalHomeData(
                            albums = albums,
                            artists = songOfEachArtist(songs),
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
        loaded == null -> CenteredBox { PageLoadingIndicator() }
        loaded.albums.isEmpty() && loaded.sessions.isEmpty() -> {
            val navigate = LocalNavigateToSection.current
            EmptyState(
                stringResource(Res.string.library_no_songs),
                actionLabel = stringResource(Res.string.local_home_browse),
                onReload = { navigate(AppSection.Library) },
            )
        }
        else -> LocalHomeContent(graph, coordinator, loaded, onFavorites) { reloads++ }
    }
}

@Composable
private fun LocalHomeContent(graph: AppGraph, coordinator: PlaybackCoordinator, data: LocalHomeData, onFavorites: (LibraryAsk) -> Unit, onPlaylistsChanged: () -> Unit) {
    val goToGroup = LocalGoToLibraryGroup.current
    val navigate = LocalNavigateToSection.current
    val openAlbum: (LocalAlbum) -> Unit = { album -> goToGroup?.invoke(LibraryGroupKind.Album, album.songs.first()) }
    val artistOpeners = FavoriteArtistOpeners(onServer = {}, onLocal = { song -> goToGroup?.invoke(LibraryGroupKind.Artist, song) }, other = null)
    val picks = remember(data.albums.size) { data.albums.shuffled().take(5) }
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom = LocalMiniPlayerInset.current + 16.dp)) {
        TrackScroll { scroll.value > 0 }
        Showcase(picks, busy = false, key = { it.name + "|" + it.artist }, atTop = true) { album ->
            val art = localArtUrl(album.songs.first())
            ShowcaseSlide(
                title = album.name,
                subtitle = album.artist,
                facts = albumFacts(album.year, album.songs.size, album.songs.sumOf { it.durationMs ?: 0L }),
                onOpen = { openAlbum(album) },
                primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.cd_play), onClick = { coordinator.playLocal(album.songs, 0, shuffle = false) }),
                secondary = ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle), onClick = { coordinator.playLocal(album.songs, album.songs.indices.random(), shuffle = true) }),
                favorite = rememberShowcaseAlbumFavorite(album),
                art = art,
            ) { ArtImage(art, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Outlined.Album, 48.dp) } }
        }
        if (data.sessions.isNotEmpty()) ResumeShelf(graph, coordinator, data.sessions) { navigate(AppSection.PlayAgain) }
        PlaylistShelf(graph, data.playlists, onPlaylistsChanged)
        LocalAlbumShelf(stringResource(Res.string.local_home_recent), data.recent, openAlbum) { navigate(AppSection.Library) }
        FavoriteAlbumsShelf(graph, null, DeviceOnly, data.albums, LOCAL_SHELF_SIZE, onServerAlbum = {}, openAlbum, opener = null) {
            onFavorites(LibraryAsk(SearchKind.Albums, favorites = true))
        }
        FavoriteArtistsShelf(graph, null, DeviceOnly, data.artists, LOCAL_SHELF_SIZE, artistOpeners) {
            onFavorites(LibraryAsk(SearchKind.Artists, favorites = true))
        }
        LocalAlbumShelf(stringResource(Res.string.local_home_most_played), data.mostPlayed, openAlbum, onSeeAll = null)
    }
}

@Composable
internal fun LocalAlbumShelf(title: String, albums: List<LocalAlbum>, onAlbum: (LocalAlbum) -> Unit, onSeeAll: (() -> Unit)?) {
    if (albums.isEmpty()) return
    HomeShelfHeader(title, onSeeAll)
    ShelfItems(albums, key = { it.name }) { album ->
        LocalAlbumCard(album) { onAlbum(album) }
    }
}

@Composable
internal fun LocalAlbumCard(album: LocalAlbum, onClick: () -> Unit) {
    val mark = rememberCoverMark(remember(album.name) { LocalSource.markUri(MediaEntityType.Album, album.name) })
    val art = localArtUrl(album.songs.first())
    ArtShelfCard(art, album.name, album.artist, Symbols.Outlined.Album, overlay = { CoverBadgeMarks(mark) }, menu = entityMenu(deviceAlbum(album.name, album.artist, art)), onClick = onClick)
}

@Composable
private fun ResumeShelf(graph: AppGraph, coordinator: PlaybackCoordinator, saved: List<PlayAgainSession>, onSeeAll: () -> Unit) {
    val sources by graph.core.sources.activeSources.collectAsState()
    val sessions = remember(saved, sources) { saved.map(graph.serverRefs::artNow) }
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
    HomeShelfHeader(stringResource(Res.string.local_home_resume), onSeeAll)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(sessions.take(LOCAL_SHELF_SIZE), key = { it.queueId }) { session ->
            ArtShelfCard(session.thumbnailUrl, session.title, session.device?.let { stringResource(Res.string.play_again_on_device, it) } ?: session.subtitle, Symbols.Default.MusicNote) {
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
    HomeShelfHeader(stringResource(Res.string.home_playlists)) { navigate(AppSection.Library) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "new") {
            NewShelfCard(Symbols.Default.Add, stringResource(Res.string.playlist_create_title)) { creating = true }
        }
        items(playlists, key = { it.id }) { playlist ->
            ArtShelfCard(
                playlist.art,
                playlist.name,
                null,
                Symbols.AutoMirrored.Outlined.QueueMusic,
                overlay = { CoverLabel(pluralStringResource(Res.plurals.n_songs, playlist.size, playlist.size)) },
            ) {
                open(playlist.id, playlist.name)
            }
        }
    }
}
