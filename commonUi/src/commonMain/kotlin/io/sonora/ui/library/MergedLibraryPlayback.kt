package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerSong
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.ServerReveal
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

    class Server(val server: MusicServer, val song: ServerSong, val reveal: ((ServerReveal) -> Unit)? = null) : LibraryTrack

    /** A song of a source with no pages of its own; [open] shows its album's and artist's. */
    class Source(val track: CanonicalTrack, val open: (CanonicalEntity) -> Unit) : LibraryTrack
}

/**
 * Plays the songs among [hits] in the order they are listed, starting at [hits]`[index]`: the device's and the
 * server's songs share one queue.
 */
internal suspend fun playLibrarySongs(hits: List<SearchHit>, index: Int, shuffle: Boolean?, graph: AppGraph, coordinator: PlaybackCoordinator) {
    val tapped = hits.getOrNull(index)?.track ?: return
    val tracks = hits.mapNotNull { it.track }
    val start = tracks.indexOf(tapped)
    if (tracks.any { it is LibraryTrack.Source }) {
        val queued = queuedOfAnySource(tracks, graph).withIndex().filter { it.value != null }
        if (queued.isEmpty()) throw TechnicalException("E60101", "none of the ${tracks.size} songs listed can play now")
        val at = queued.indexOfFirst { it.index >= start }.coerceAtLeast(0)
        coordinator.playServer(queued.mapNotNull { it.value }, at, shuffle)
        return
    }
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

/**
 * The songs among [hits] as queue items, in the order listed. Offline a server gives only its downloaded songs,
 * which no longer line up with the list: the device's songs then come first.
 */
internal suspend fun libraryItems(hits: List<SearchHit>, graph: AppGraph): List<PlayableItem> {
    val tracks = hits.mapNotNull { it.track }
    if (tracks.any { it is LibraryTrack.Source }) return queuedOfAnySource(tracks, graph).filterNotNull()
    val remote = tracks.filterIsInstance<LibraryTrack.Server>().groupBy { it.server.account.id }
    val streams = remote.mapValues { (_, own) -> ServerOffline.queue(own.first().server, own.map { it.song }, 0, graph.downloads).first }
    if (streams.any { (id, items) -> items.size != remote.getValue(id).size }) {
        return tracks.filterIsInstance<LibraryTrack.Local>().map { it.song.toLocalMedia() } + streams.values.flatten()
    }
    val next = streams.mapValues { it.value.iterator() }
    return tracks.map {
        when (it) {
            is LibraryTrack.Local -> it.song.toLocalMedia()
            is LibraryTrack.Server -> next.getValue(it.server.account.id).next()
            is LibraryTrack.Source -> error("queued by its canonical track")
        }
    }
}

/** Each of [tracks] as the player queues it, null for one that cannot play now. */
private suspend fun queuedOfAnySource(tracks: List<LibraryTrack>, graph: AppGraph): List<PlayableItem?> {
    val remote = tracks.mapNotNull {
        when (it) {
            is LibraryTrack.Local -> null
            is LibraryTrack.Server -> it.song.canonicalTrack(it.server.account)
            is LibraryTrack.Source -> it.track
        }
    }
    val items = graph.tracks.items(remote, graph.tracks.copies()).iterator()
    return tracks.map { if (it is LibraryTrack.Local) it.song.toLocalMedia() else items.next() }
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
