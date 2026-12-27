package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.sonora.ui.server.ServerRoute
import io.sonora.ui.server.ServerStateHolder
import io.sonora.ui.server.ensureDownloadLocation
import io.sonora.ui.server.rememberServerSharer
import io.sonora.ui.server.serverSongMenu
import io.sonora.ui.sources.pages.rememberSourceActions
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.ServerReveal
import io.ymusic.ui.resolve
import io.ymusic.ui.server.LocalServerPlaylists

/** What a server's own pages offer for a song, for the Library's rows: its menu and its download. */
internal class LibraryServerTools(val menu: (LibraryTrack.Server) -> ItemActions, val download: ((List<ServerSong>) -> Unit)?)

/** The tools of each server that has a song among [hits], by account id. */
@Composable
internal fun rememberLibraryServerTools(graph: AppGraph, coordinator: PlaybackCoordinator, hits: List<SearchHit>): Map<String, LibraryServerTools> {
    val servers = remember(hits) { hits.mapNotNull { it.track as? LibraryTrack.Server }.distinctBy { it.server.account.id } }
    return servers.associate { track ->
        track.server.account.id to key(track.server.account.id) { libraryServerTools(graph, coordinator, track.server, track.reveal) }
    }
}

@Composable
private fun libraryServerTools(graph: AppGraph, coordinator: PlaybackCoordinator, server: MusicServer, reveal: ((ServerReveal) -> Unit)?): LibraryServerTools {
    val playlistEdits = LocalServerPlaylists.current
    val scope = rememberCoroutineScope()
    val holder = remember(server, playlistEdits) { ServerStateHolder(server, coordinator, graph.downloads, graph.logger, playlistEdits, scope) }
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val failure by holder.playError.collectAsState()
    val told = failure?.resolve()
    LaunchedEffect(told) { told?.let(snackbar) }
    val download: ((List<ServerSong>) -> Unit)? = graph.downloads?.let {
        { songs -> holder.download(songs, ensureLocation = { ensureDownloadLocation(graph, snackbar, scans) }, notify = snackbar) }
    }
    val menu = serverSongMenu(
        graph,
        holder,
        open = { route ->
            when (route) {
                is ServerRoute.Album -> reveal?.invoke(ServerReveal.Album(route.album))
                is ServerRoute.Artist -> reveal?.invoke(ServerReveal.Artist(route.artist))
                else -> Unit
            }
        },
        playedFrom = { null },
        download = download,
        sharer = rememberServerSharer(graph, server),
    )
    return LibraryServerTools({ menu(it.song) }, download)
}

/** Downloads every song among [hits] its source lets be kept; null where none is listed or the shell has no downloads. */
@Composable
internal fun libraryDownloadAll(graph: AppGraph, coordinator: PlaybackCoordinator, hits: List<SearchHit>): (() -> Unit)? {
    val tools = rememberLibraryServerTools(graph, coordinator, hits)
    val sourceSongs = rememberSourceActions(graph, coordinator).download(hits.mapNotNull { (it.track as? LibraryTrack.Source)?.track })
    if (sourceSongs == null && tools.values.none { it.download != null }) return null
    return {
        sourceSongs?.invoke()
        hits.mapNotNull { it.track as? LibraryTrack.Server }.groupBy { it.server.account.id }
            .forEach { (id, own) -> tools[id]?.download?.invoke(own.map { it.song }) }
    }
}
