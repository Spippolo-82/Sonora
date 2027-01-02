package io.sonora.core.marks

import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.PodcastFeature
import io.ymusic.download.DownloadChange
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadTask
import io.ymusic.download.serverSongId
import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kmpcommon.uri.canonicalString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** Tells podcast episodes, streamed or downloaded, from songs: an episode keeps its position and has no heart and no stars. */
class EpisodeItems(
    private val features: FeatureRegistry,
    private val tracks: SourceTracks,
    private val downloads: DownloadService?,
    podcastsOn: Flow<Boolean>,
    scope: CoroutineScope,
    private val log: Logger?,
) {
    private val known = MutableStateFlow(emptyMap<String, String>())
    private val copies = MutableStateFlow(emptyMap<String, String>())
    private val kept = MutableStateFlow(emptySet<String>())

    /** The addresses of the episodes downloaded. */
    val addresses: StateFlow<Set<String>> = kept

    /** The episodes' addresses by downloaded file; a file deleted since stays, as it may still be in the queue. */
    val files: StateFlow<Map<String, String>> = known

    /** The files of the episodes in the Downloads list now; none while podcasts are off, which leaves them among the songs. */
    val downloaded: Flow<Set<String>> = combine(copies, podcastsOn) { files, on -> if (on) files.values.toSet() else emptySet() }

    init {
        if (downloads != null) {
            scope.launch {
                downloads.changes.filter { it is DownloadChange.Completed || it is DownloadChange.Removed }
                    .map { }.onStart { emit(Unit) }.collect { read(downloads) }
            }
        }
    }

    private suspend fun read(downloads: DownloadService) {
        try {
            val now = ServerOffline.downloadedStreams(downloads).mapNotNull { (address, task) -> task.fileUri?.let { address to it } }.toMap()
            copies.value = now
            kept.value = now.keys
            known.value += now.entries.associate { (address, file) -> keyOf(file) to address }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the downloaded episodes could not be read; they count as songs", e)
        }
    }

    fun has(item: PlayableItem): Boolean = item is PlayableItem.LocalMedia && isEpisode(item.uri, item.artist)

    fun has(task: DownloadTask): Boolean = task.serverSongId?.startsWith(ServerOffline.STREAM_REF) == true

    /** Whether a mark kept under [uri] is an episode's. */
    fun has(uri: MediaUri): Boolean = uri.sourceType == LocalSource.FILE_TYPE && isEpisode(uri.entityId, null)

    /** The web address [item] streams from, or the one its file was downloaded from as an episode. */
    fun addressOf(item: PlayableItem.LocalMedia): String? = item.uri.takeIf(::isWeb) ?: known.value[keyOf(item.uri)]

    /** [item] from its downloaded copy, when there is one. */
    fun fromCopy(item: PlayableItem.LocalMedia): PlayableItem.LocalMedia = copies.value[item.uri]?.let { item.copy(uri = it) } ?: item

    private fun isEpisode(address: String, artist: String?): Boolean =
        if (isWeb(address)) {
            tracks.trackAt(address) == null && features.get<PodcastFeature>()?.isEpisode(address, artist) == true
        } else {
            known.value.isNotEmpty() && keyOf(address) in known.value
        }

    /** The library and the download list may write one file's address differently. */
    private fun keyOf(file: String) = Uri.parseOrNull(file)?.canonicalString() ?: file

    private fun isWeb(address: String) = address.startsWith("https://") || address.startsWith("http://")
}
