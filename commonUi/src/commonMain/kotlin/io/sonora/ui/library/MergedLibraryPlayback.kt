package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.toLocalMedia
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

/** A song of the Library with what its source plays it from. */
internal sealed interface LibraryTrack {
    class Local(val song: MediaStoreItem) : LibraryTrack

    class Server(val server: MusicServer, val song: ServerSong) : LibraryTrack
}

/**
 * Plays the songs among [hits] in the order they are listed, starting at [hits]`[index]`: the device's and the
 * server's songs share one queue.
 */
internal suspend fun playLibrarySongs(hits: List<SearchHit>, index: Int, shuffle: Boolean?, graph: AppGraph, coordinator: PlaybackCoordinator) {
    val tapped = hits.getOrNull(index)?.track ?: return
    val tracks = hits.mapNotNull { it.track }
    val start = tracks.indexOf(tapped)
    val remote = tracks.filterIsInstance<LibraryTrack.Server>()
    if (remote.isEmpty()) {
        coordinator.playLocal(tracks.map { (it as LibraryTrack.Local).song }, start, shuffle)
        return
    }
    val server = remote.first().server
    if (remote.size == tracks.size) {
        val (items, at) = ServerOffline.queue(server, remote.map { it.song }, start, graph.downloads)
        coordinator.playServer(items, at, shuffle)
        return
    }
    val (streams, _) = ServerOffline.queue(server, remote.map { it.song }, 0, graph.downloads)
    if (streams.size != remote.size) {
        // Offline the server gives only its downloaded songs, which no longer line up with the list: the tapped
        // song's own source plays alone.
        val own = hits.filter { hit -> hit.track?.let { it::class == tapped::class } == true }
        playLibrarySongs(own, own.indexOfFirst { it.track === tapped }, shuffle, graph, coordinator)
        return
    }
    val stream = streams.iterator()
    val items = tracks.map { if (it is LibraryTrack.Local) it.song.toLocalMedia() else stream.next() }
    coordinator.playServer(items, start, shuffle)
}

/** Plays the listed songs from an index ([playLibrarySongs]); a failure is logged and told in the snackbar. */
@Composable
internal fun rememberLibraryPlayer(graph: AppGraph, coordinator: PlaybackCoordinator, hits: List<SearchHit>): (index: Int, shuffle: Boolean?) -> Unit {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val listed by rememberUpdatedState(hits)
    return remember(graph, coordinator, snackbar) {
        { index, shuffle ->
            scope.launch {
                try {
                    playLibrarySongs(listed, index, shuffle, graph, coordinator)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val failure = TechnicalException("E60092", "the Library's songs failed to play", cause = e)
                    graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, "the Library's songs failed to play", failure)
                    snackbar(errorText(failure.errorCode() ?: failure.code).load())
                }
            }
        }
    }
}
