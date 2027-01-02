package io.sonora.ui.sources.pages

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.ymusic.ui.AppGraph
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val TracksJson = Json { ignoreUnknownKeys = true }
private val Tracks = ListSerializer(CanonicalTrack.serializer())

/**
 * The songs of the album or playlist [uri] as [read] lists them, kept for when its source is out of reach: then the
 * ones listed last, or for an album never opened the ones the saved library has of it. [read]'s failure otherwise.
 */
internal suspend fun savedTracks(graph: AppGraph, uri: MediaUri, log: Logger?, read: suspend () -> List<CanonicalTrack>): List<CanonicalTrack> {
    val cache = graph.playHistory?.screenCache
    val key = "tracks|$uri"
    val fresh = try {
        read()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val kept = keptOf(graph, uri, log) { cache?.read(key) } ?: throw e
        log?.log(Logger.Level.WARN, "the songs could not be read, showing the ones listed last", e)
        return kept
    }
    withContext(Dispatchers.Default) {
        try {
            cache?.write(key, TracksJson.encodeToString(Tracks, fresh))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "the songs could not be kept for later", e)
        }
    }
    return fresh
}

private suspend fun keptOf(graph: AppGraph, uri: MediaUri, log: Logger?, saved: suspend () -> String?): List<CanonicalTrack>? = withContext(Dispatchers.Default) {
    try {
        saved()?.let { text -> TracksJson.decodeFromString(Tracks, text).map { it.copy(artworkUrl = graph.serverRefs.urlNow(it.artworkUrl)) } }
            ?: uri.takeIf { it.entityType == MediaEntityType.Album }?.let { graph.core.sources.sourceFor(it) }
                ?.let { source -> graph.collections.songs(source).map { it.of.track }.filter { it.album?.uri == uri } }
                ?.sortedWith(compareBy({ it.discNumber ?: 1 }, { it.trackNumber ?: Int.MAX_VALUE }))?.takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "the songs kept for later could not be read", e)
        null
    }
}
