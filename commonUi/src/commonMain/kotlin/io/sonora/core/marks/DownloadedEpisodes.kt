package io.sonora.core.marks

import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.ymusic.ui.AppGraph
import io.ymusic.ui.server.ServerOffline
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The downloaded episodes, the last downloaded first, known without the network; a [Podcast] here has only its name and picture. */
suspend fun AppGraph.downloadedEpisodes(): List<Pair<Podcast, Episode>> = withContext(Dispatchers.IO) {
    val downloads = downloads ?: return@withContext emptyList()
    ServerOffline.downloadedStreams(downloads).asReversed().map { (address, task) ->
        Podcast(feedUrl = "", title = task.artist.orEmpty(), author = "", imageUrl = task.thumbnailUrl) to Episode(
            guid = address,
            title = task.title,
            audioUrl = address,
            publishedMs = null,
            durationMs = task.fileUri?.let { durationOf(it) },
            description = "",
            imageUrl = null,
        )
    }
}

private suspend fun AppGraph.durationOf(file: String): Long? = try {
    mediaStore?.findItemByUri(Uri.parse(file))?.durationMs
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logger?.fork("downloaded-episodes")?.log(Logger.Level.WARN, "an episode's length could not be read; it shows without its progress", e)
    null
}
