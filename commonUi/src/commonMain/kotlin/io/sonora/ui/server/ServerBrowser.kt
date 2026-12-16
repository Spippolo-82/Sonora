package io.sonora.ui.server

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageSlide
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ServerPage
import io.ymusic.ui.SwipeAction
import io.ymusic.ui.hasUsableDownloadLocation
import io.ymusic.ui.pickDownloadFolder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.playlist_quick_add
import io.ymusic.ui.resources.tag_edit
import io.ymusic.ui.server.LocalServerPlaylists
import io.ymusic.ui.server.ServerDeletePlaylistSheet
import io.ymusic.ui.server.ServerNewPlaylistDialog
import io.ymusic.ui.server.ServerRenamePlaylistDialog
import io.ymusic.ui.server.ServerSmartPlaylistEditor
import io.ymusic.ui.server.playable
import io.ymusic.ui.server.rememberServerSongId
import io.ymusic.ui.server.suggestions
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
/** What a server page's routes need from the browser, gathered so it hands them down in one piece. */
@Immutable
internal class ServerBrowserContext(
    val graph: AppGraph,
    val holder: ServerStateHolder,
    val navigation: ServerNavigation,
    val play: (List<ServerSong>, Int, Boolean?) -> Unit,
    val download: ((List<ServerSong>) -> Unit)?,
    val songMenu: (ServerSong) -> ItemActions,
    val sharer: ServerSharer?,
) {
    val server: MusicServer get() = holder.server
}

/** A signed-in server: [page] with the pages opened over it, the playlist dialogs, and the error of the last action. */
@Composable
internal fun ServerBrowser(
    graph: AppGraph,
    server: MusicServer,
    coordinator: PlaybackCoordinator,
    page: ServerPage,
) {
    val playlistEdits = LocalServerPlaylists.current
    val scope = rememberCoroutineScope()
    val holder = remember(server, playlistEdits) {
        ServerStateHolder(server, coordinator, graph.downloads, graph.logger, playlistEdits, scope)
    }
    val navigation = remember(server, page) { ServerNavigation() }
    val stack by navigation.stack.collectAsState()
    NestedBackHandler(enabled = stack.isNotEmpty()) { navigation.pop() }
    ServerPlaylistDialogs(graph, holder, navigation)
    val reveal by coordinator.serverReveal.collectAsState()
    LaunchedEffect(reveal, navigation) {
        val target = reveal ?: return@LaunchedEffect
        coordinator.serverReveal.value = null
        navigation.reveal(target)
    }
    val play: (List<ServerSong>, Int, Boolean?) -> Unit = { songs, index, shuffle ->
        holder.play(songs, index, shuffle, navigation.playedFrom())
    }
    val currentItem by remember(coordinator) {
        coordinator.player.queue.map { it.currentItem as? PlayableItem.LocalMedia }.distinctUntilChanged()
    }.collectAsState(null)
    val radioSeed by rememberServerSongId(server, currentItem, graph.downloads)
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val download: ((List<ServerSong>) -> Unit)? = graph.downloads?.let {
        { songs ->
            holder.download(
                songs,
                ensureLocation = {
                    val gated = graph.mediaStore != null && graph.libraryFolderPicker != null
                    !gated || hasUsableDownloadLocation(graph) || pickDownloadFolder(graph, snackbar, scans)
                },
                notify = snackbar,
            )
        }
    }
    val sharer = rememberServerSharer(graph, server)
    val songMenu = serverSongMenu(graph, holder, download, sharer)
    val context = ServerBrowserContext(graph, holder, navigation, play, download, songMenu, sharer)
    val playError by holder.playError.collectAsState()

    CompositionLocalProvider(LocalServerSongMenu provides songMenu) {
        Column(Modifier.fillMaxSize()) {
            playError?.let {
                Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            val route = stack.lastOrNull()
            PageSlide(route, stack.size, Modifier.weight(1f)) {
                Column(Modifier.fillMaxSize()) {
                    ServerRouteContent(route, page, context, radioSeed)
                }
            }
        }
    }
}

@Composable
private fun ServerPlaylistDialogs(graph: AppGraph, holder: ServerStateHolder, navigation: ServerNavigation) {
    val server = holder.server
    val renaming by holder.renaming.collectAsState()
    val deleting by holder.deleting.collectAsState()
    val creating by holder.creating.collectAsState()
    val editingSmart by holder.editingSmart.collectAsState()
    renaming?.let { playlist ->
        ServerRenamePlaylistDialog(server, playlist, onDismiss = { holder.rename(null) }) { name ->
            navigation.showPlaylist(playlist.copy(name = name), openIfMissing = false)
        }
    }
    deleting?.let { playlist ->
        ServerDeletePlaylistSheet(server, playlist, onDismiss = { holder.delete(null) }) {
            navigation.closePlaylist(playlist.id)
        }
    }
    if (creating) {
        ServerNewPlaylistDialog(server, emptyList(), onDismiss = { holder.create(false) }) { navigation.push(ServerRoute.Playlist(it)) }
    }
    editingSmart?.let { (playlist, rules) ->
        ServerSmartPlaylistEditor(
            initialName = playlist?.name,
            initial = rules,
            values = { key -> holder.smartPlaylists?.suggestions(key, graph.logger).orEmpty() },
            onDismiss = holder::closeSmartEditor,
        ) { name, edited ->
            holder.saveSmart(playlist, name, edited) { navigation.showPlaylist(it, openIfMissing = true) }
        }
    }
}

/** The overflow and swipe actions of a server song. */
@Composable
private fun serverSongMenu(
    graph: AppGraph,
    holder: ServerStateHolder,
    download: ((List<ServerSong>) -> Unit)?,
    sharer: ServerSharer?,
): (ServerSong) -> ItemActions {
    val server = holder.server
    val playlistEdits = holder.playlistEdits
    val addToPlaylistLabel = stringResource(Res.string.menu_add_to_playlist)
    val playlistAdder = io.sonora.ui.playlists.LocalPlaylistAdder.current
    val quickName = io.sonora.ui.playlists.lastPlaylistName(playlistAdder)
    val quickLabel = quickName?.let { stringResource(Res.string.playlist_quick_add, it) }
    val songActions = io.ymusic.ui.LocalSongActions.current
    val editTagsLabel = stringResource(Res.string.tag_edit)
    val shareLabel = stringResource(Res.string.cd_share)
    val tagEditor = graph.core.features.get<io.sonora.core.spi.TagEditorFeature>()
    return { song ->
        val load: suspend () -> List<io.ymusic.player.PlayableItem> = { server.playable(listOf(song)) }
        val addToPlaylist = playlistAdder?.let { adder -> { adder.open(load) } }
            ?: playlistEdits?.let { edits -> { edits.open(server, listOf(song.id)) } }
        val editTags = (server as? io.ymusic.ui.files.FolderLibraryServer)?.takeIf { songActions != null && tagEditor != null }
            ?.tagTarget(song.id, tagEditor!!)
        ItemActions(
            listOfNotNull(
                addToPlaylist?.let { MenuEntry(addToPlaylistLabel, MenuIcons.AddToPlaylist, it) },
                quickLabel?.let { label -> MenuEntry(label, MenuIcons.QuickAddToPlaylist) { playlistAdder!!.quickAdd(load) } },
                editTags?.let { target -> MenuEntry(editTagsLabel, MenuIcons.EditTags) { songActions!!.editTags(target) } },
                sharer?.let { MenuEntry(shareLabel, MenuIcons.Share) { it.song(song) } },
            ),
            title = song.title,
            subtitle = listOfNotNull(song.artist, song.album).joinToString(" · ").ifEmpty { null },
            swipe = buildMap {
                put(SwipeAction.PlayNext) { holder.queue(song, true) }
                put(SwipeAction.AddToQueue) { holder.queue(song, false) }
                put(SwipeAction.Favorite) { holder.star(song) }
                addToPlaylist?.let { put(SwipeAction.AddToPlaylist, it) }
                download?.let { put(SwipeAction.Download) { it(listOf(song)) } }
                sharer?.let { put(SwipeAction.Share) { it.song(song) } }
            },
            kinds = mapOf(addToPlaylistLabel to SwipeAction.AddToPlaylist, shareLabel to SwipeAction.Share),
            mark = io.ymusic.ui.MarkTarget.Song(server, song.id),
            art = { song.coverId?.let { server.coverUrl(it, 300) } },
        )
    }
}
