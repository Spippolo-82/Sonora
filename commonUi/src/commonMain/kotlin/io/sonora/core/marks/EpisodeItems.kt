package io.sonora.core.marks

import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PodcastFeature
import io.ymusic.download.DownloadChange
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadTask
import io.ymusic.download.serverSongId
import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** Tells podcast episodes, streamed or downloaded, from songs: an episode has no heart and no stars. */
class EpisodeItems(private val features: FeatureRegistry, private val downloads: DownloadService?, scope: CoroutineScope, private val log: Logger?) {
    private val downloaded = MutableStateFlow(emptySet<String>())

    /** The files of the episodes downloaded; one deleted stays, since it may still be in the queue. */
    val files: StateFlow<Set<String>> = downloaded

    init {
        if (downloads != null) {
            scope.launch {
                downloads.changes.filterIsInstance<DownloadChange.Completed>().map { }.onStart { emit(Unit) }.collect { read(downloads) }
            }
        }
    }

    private suspend fun read(downloads: DownloadService) {
        try {
            downloaded.value += ServerOffline.downloadedStreams(downloads).mapNotNull { (_, task) -> task.fileUri }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the downloaded episodes could not be read; they may show a heart", e)
        }
    }

    fun has(item: PlayableItem): Boolean =
        item is PlayableItem.LocalMedia && (item.uri in downloaded.value || features.get<PodcastFeature>()?.isEpisode(item.uri) == true)

    fun has(task: DownloadTask): Boolean = task.serverSongId?.startsWith(ServerOffline.STREAM_REF) == true
}
