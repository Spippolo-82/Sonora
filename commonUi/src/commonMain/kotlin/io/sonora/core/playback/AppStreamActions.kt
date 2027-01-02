package io.sonora.core.playback

import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.ShareFeature
import io.sonora.core.spi.StreamActions
import io.sonora.core.spi.StreamItem
import io.sonora.ui.library.DOWNLOADED_EPISODE
import io.sonora.ui.playlists.PlaylistAdder
import io.sonora.ui.server.ensureDownloadLocation
import io.ymusic.download.DownloadService
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.dropFromLibrary
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.download_removed
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import projectcommon.error.errorCode

/** A stream as the player queues it, the way [AppPlaybackControl] plays one. */
internal fun StreamItem.toLocalMedia() = PlayableItem.LocalMedia(
    uri = url,
    title = title,
    artist = artist,
    album = album,
    thumbnailUrl = artworkUrl,
    durationMs = durationMs,
)

/** The app's [StreamActions]: the player's queue, the playlist picker, the Downloads queue and the share sheet. */
internal class AppStreamActions(
    private val graph: AppGraph,
    private val scope: CoroutineScope,
    playlistAdder: PlaylistAdder?,
    private val snackbar: (String) -> Unit,
) : StreamActions {
    override fun queue(items: List<StreamItem>, next: Boolean) {
        val media = items.map { graph.episodes.fromCopy(it.toLocalMedia()) }
        if (next) graph.player.addToPlayNext(media) else graph.player.add(media)
    }

    override val addToPlaylist: ((List<StreamItem>) -> Unit)? = playlistAdder?.let { adder ->
        { items -> adder.open { items.map { it.toLocalMedia() } } }
    }

    override val download: ((List<StreamItem>) -> Unit)? = graph.downloads?.let { service ->
        { items ->
            scope.launch {
                try {
                    if (!ensureDownloadLocation(graph, snackbar, null)) return@launch
                    val queued = ServerOffline.downloadStreams(service, items)
                    snackbar(if (queued > 0) getPluralString(Res.plurals.nd_download_queued, queued, queued) else getString(Res.string.nd_download_none))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    graph.logger?.fork("stream-download")?.log(Logger.Level.WARN, "queueing a stream download failed", e)
                    snackbar(errorText(e.errorCode() ?: "E95007").load())
                }
            }
        }
    }

    override val downloaded: StateFlow<Set<String>> = graph.episodes.addresses

    override val removeDownload: ((StreamItem) -> Unit)? = graph.downloads?.takeIf { graph.deleteFromDisk != null }?.let { service ->
        { item ->
            scope.launch {
                try {
                    removeDownload(service, item.url)
                    snackbar(getString(Res.string.download_removed))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    graph.logger?.fork("stream-download")?.log(Logger.Level.WARN, "a downloaded stream's file could not be deleted", e)
                    snackbar(errorText(e.errorCode() ?: "E95008").load())
                }
            }
        }
    }

    private suspend fun removeDownload(service: DownloadService, address: String) {
        ServerOffline.downloadedStreams(service).filter { it.first == address }.forEach { (_, task) ->
            val store = graph.mediaStore
            val file = task.fileUri?.let { store?.findItemByUri(Uri.parse(it)) }
            if (file != null) {
                graph.deleteFromDisk?.invoke(file)
                store?.deleteItem(file.id, hard = true)
            }
            service.remove(task.id)
            graph.dropFromLibrary(DOWNLOADED_EPISODE + task.id)
        }
    }

    override val share: ((StreamItem) -> Unit)?
        get() = graph.core.features.get<ShareFeature>()?.takeIf { graph.settings.flow(AppSettings.shareEnabled).value }?.let { feature ->
            { item ->
                val media = item.toLocalMedia()
                LocalSource.fileUri(item.url)?.let { feature.share(media.canonicalTrack(it, episode = true)) }
            }
        }
}
