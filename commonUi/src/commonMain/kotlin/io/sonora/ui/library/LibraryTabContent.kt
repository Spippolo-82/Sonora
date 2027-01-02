package io.sonora.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppBarSlot
import io.ymusic.ui.AppGraph
import io.ymusic.ui.EmptyState
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LocalLibraryReveal
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ScanController
import io.ymusic.ui.SortBar
import io.ymusic.ui.SortState
import io.ymusic.ui.assignDownloadFolder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_no_albums
import io.ymusic.ui.resources.library_no_artists
import io.ymusic.ui.resources.library_no_genres
import io.ymusic.ui.resources.library_no_songs
import io.ymusic.ui.resources.unknown_album
import io.ymusic.ui.resources.unknown_artist
import io.ymusic.ui.resources.unknown_genre
import org.jetbrains.compose.resources.stringResource

/** What every Library tab renders from, gathered so the pane hands it down in one piece. */
@Immutable
internal class LibraryTabContext(
    val graph: AppGraph,
    val store: BetterMediaStore,
    val loaded: LibraryContent,
    val coordinator: PlaybackCoordinator,
    val holder: LibraryStateHolder,
    val scanController: ScanController?,
    val tabRowSlot: AppBarSlot,
    val marked: DeviceMarkFilter,
)

/** One Library tab's page. */
@Composable
internal fun LibraryTabContent(
    tab: LibraryTab,
    context: LibraryTabContext,
    songSelection: MultiSelection<Long>,
    sortedSongs: List<MediaStoreItem>,
    songsSort: SortState,
    openSelectionDialog: (SongSelectionDialog) -> Unit,
) {
    val graph = context.graph
    val loaded = context.loaded
    val coordinator = context.coordinator
    val holder = context.holder
    when (tab) {
        // Its songs are already shown in their folder: no "Show in folder".
        LibraryTab.Folders -> CompositionLocalProvider(
            LocalLibraryReveal provides null,
            LocalLibraryTabRowSlot provides context.tabRowSlot,
        ) {
            LibraryFolders(context, openSelectionDialog)
        }
        LibraryTab.Playlists -> CompositionLocalProvider(LocalLibraryTabRowSlot provides context.tabRowSlot) {
            val revealPlaylist by holder.revealPlaylist.collectAsStateWithLifecycle()
            PlaylistsTab(
                context.store,
                graph,
                loaded,
                coordinator,
                graph.playHistory,
                revealPlaylist,
                holder::playlistRevealHandled,
                openSelectionDialog,
            )
        }
        LibraryTab.Songs -> if (loaded.songs.isEmpty()) {
            EmptyState(stringResource(Res.string.library_no_songs), onReload = null)
        } else {
            SongList(
                sortedSongs,
                coordinator,
                selection = songSelection,
                header = {
                    Column {
                        val sorts = rememberSongSorts(context.marked)
                        SortBar(
                            sorts.map { it.label },
                            songsSort,
                            descendingFirst = setOf(sorts.lastIndex),
                            beside = { MarkFilterButtons(context.marked.filter, context.marked.onFilter) },
                        )
                        if (sortedSongs.isEmpty()) NothingMarked() else PlayShuffleButtons(
                            onPlay = { coordinator.playLocal(sortedSongs, 0) },
                            onShuffle = { coordinator.playLocal(sortedSongs, sortedSongs.indices.random(), shuffle = true) },
                        )
                    }
                },
            )
        }
        LibraryTab.Artists -> if (loaded.songs.isEmpty()) {
            EmptyState(stringResource(Res.string.library_no_artists), onReload = null)
        } else {
            val revealGroup by holder.revealGroup.collectAsStateWithLifecycle()
            GroupedList(
                loaded.songs,
                Symbols.Default.Person,
                stringResource(Res.string.unknown_artist),
                coordinator,
                sortId = "artists",
                settings = graph.settings,
                style = LibraryGroupStyle.Artists,
                marked = context.marked,
                reveal = revealGroup?.takeIf { it.kind == LibraryGroupKind.Artist },
                onRevealHandled = holder::groupRevealHandled,
            ) { it.artist }
        }
        LibraryTab.Albums -> if (loaded.songs.isEmpty()) {
            EmptyState(stringResource(Res.string.library_no_albums), onReload = null)
        } else {
            val revealGroup by holder.revealGroup.collectAsStateWithLifecycle()
            GroupedList(
                loaded.songs,
                Symbols.Default.Album,
                stringResource(Res.string.unknown_album),
                coordinator,
                sortId = "albums",
                settings = graph.settings,
                style = LibraryGroupStyle.Albums,
                marked = context.marked,
                reveal = revealGroup?.takeIf { it.kind == LibraryGroupKind.Album },
                onRevealHandled = holder::groupRevealHandled,
            ) { it.album }
        }
        LibraryTab.Genres -> if (loaded.songs.isEmpty()) {
            EmptyState(stringResource(Res.string.library_no_genres), onReload = null)
        } else {
            val revealGroup by holder.revealGroup.collectAsStateWithLifecycle()
            GroupedList(
                loaded.songs,
                Symbols.Default.Category,
                stringResource(Res.string.unknown_genre),
                coordinator,
                sortId = "genres",
                settings = graph.settings,
                style = LibraryGroupStyle.Genres,
                marked = context.marked,
                reveal = revealGroup?.takeIf { it.kind == LibraryGroupKind.Genre },
                onRevealHandled = holder::groupRevealHandled,
            ) { it.genre }
        }
    }
}

/** Under the header of a list its [MarkFilter] leaves empty. */
@Composable
internal fun NothingMarked() {
    Box(Modifier.fillMaxWidth().height(320.dp)) { EmptyState(stringResource(Res.string.library_empty_kind), onReload = null) }
}

/** The Folders tab over [context], with the download location marked when the shell can download. */
@Composable
private fun LibraryFolders(context: LibraryTabContext, openSelectionDialog: (SongSelectionDialog) -> Unit) {
    val graph = context.graph
    val holder = context.holder
    val revealBucket by holder.revealBucket.collectAsStateWithLifecycle()
    val downloadLocationRaw by holder.downloadLocation.collectAsStateWithLifecycle()
    val downloadLocation = downloadLocationRaw.takeIf { holder.canDownload && it.isNotBlank() }
    val snackbar = LocalSnackbar.current
    val onToggleDownloadLocation: ((MediaStoreBucket) -> Unit)? = if (holder.canDownload) {
        { bucket -> holder.toggleDownloadLocation(bucket) { target -> assignDownloadFolder(graph, target, snackbar) } }
    } else {
        null
    }
    FoldersTab(
        context.store,
        context.loaded,
        context.coordinator,
        graph.scanLibraryFolder,
        graph.rescanLibrary,
        context.scanController,
        revealBucket,
        onRevealHandled = holder::folderRevealHandled,
        downloadLocation = downloadLocation,
        onToggleDownloadLocation = onToggleDownloadLocation,
        settings = graph.settings,
        marked = context.marked,
        openSelectionDialog = openSelectionDialog,
    )
}
