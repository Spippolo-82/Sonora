package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.canStartRadio
import io.sonora.core.spi.DownloadableCapability
import io.sonora.core.spi.EntityPagesCapability
import io.sonora.core.spi.ShareFeature
import io.sonora.core.spi.ShareableCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.ui.server.downloadTracks
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.server.errorText
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import projectcommon.error.TechnicalException

/** What can be done with any source's tracks, by what the source declares; a failure is logged and told in the snackbar. */
internal class SourceActions(
    val graph: AppGraph,
    private val coordinator: PlaybackCoordinator,
    private val scope: CoroutineScope,
    private val snackbar: (String) -> Unit,
    private val downloader: (suspend (List<CanonicalTrack>) -> Unit)?,
) {
    private val sources get() = graph.core.sources
    private val log = graph.logger?.fork("source-actions")

    /** Runs [block] while the page is there; with [within], for as long as that scope lives. */
    fun run(what: String, within: CoroutineScope = scope, block: suspend () -> Unit) {
        within.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "failed to $what", e)
                snackbar(errorText(e).load())
            }
        }
    }

    /** Plays [tracks] from [index]; [shuffle] null keeps the user's shuffle mode. */
    fun play(tracks: List<CanonicalTrack>, index: Int, shuffle: Boolean? = null, from: String? = null) = run("play") { playNow(tracks, index, shuffle, from) }

    suspend fun playNow(tracks: List<CanonicalTrack>, index: Int, shuffle: Boolean? = null, from: String? = null) {
        val (items, start) = graph.tracks.queue(tracks, index)
        if (items.isEmpty()) throw TechnicalException("E60101", "none of the ${tracks.size} songs asked for can play now")
        coordinator.playServer(items, start, shuffle, from)
    }

    suspend fun items(tracks: List<CanonicalTrack>): List<PlayableItem> = graph.tracks.queue(tracks).first

    fun queue(tracks: List<CanonicalTrack>, next: Boolean) = run("queue") {
        val items = items(tracks)
        if (next) coordinator.player.addToPlayNext(items) else coordinator.player.add(items)
    }

    fun toggleLike(track: CanonicalTrack) = run("change a heart") { coordinator.setLiked(track.uri, graph.marks.likedNow(track.uri) != true) }

    /** Null where [track]'s source can start no radio. */
    fun radio(track: CanonicalTrack): (() -> Unit)? = if (!sources.canStartRadio(track.uri)) {
        null
    } else {
        { run("start a radio") { if (!coordinator.startRadio(track.uri)) snackbar(getString(Res.string.mix_empty)) } }
    }

    /** Null where none of [tracks] can be kept on the device. */
    fun download(tracks: List<CanonicalTrack>): (() -> Unit)? {
        val download = downloader ?: return null
        val kept = tracks.filter { sources.keepsFiles(it.uri) }.ifEmpty { return null }
        return { run("download") { download(kept) } }
    }

    /** Null where [entity]'s source shares nothing; one that makes no link to it still shares its card. */
    fun share(entity: CanonicalEntity): (() -> Unit)? {
        if (sources.offer<ShareableCapability>(entity.uri) == null) return null
        return graph.core.features.get<ShareFeature>()?.takeIf { it.canShare(entity) }?.let { { it.share(entity) } }
    }
}

/** Whether the files of [uri]'s source can be kept on the device as they are. */
internal fun SourceRegistry.keepsFiles(uri: MediaUri): Boolean = offer<DownloadableCapability>(uri)?.picksFormat == false

@Composable
internal fun rememberSourceActions(graph: AppGraph, coordinator: PlaybackCoordinator): SourceActions {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    return remember(graph, coordinator, scope, snackbar, scans) {
        val downloads = graph.downloads
        SourceActions(graph, coordinator, scope, snackbar, downloads?.let { { tracks -> downloadTracks(graph, it, tracks, snackbar, scans) } })
    }
}

/** The album this track is on, as far as the track tells it; null where its source has no page for it. */
internal fun CanonicalTrack.albumPage(sources: SourceRegistry): CanonicalAlbum? {
    val ref = album ?: return null
    val uri = ref.uri?.takeIf { sources.offer<EntityPagesCapability>(it) != null } ?: return null
    return CanonicalAlbum(uri, ref.title, artists = artists, year = year, artworkUrl = artworkUrl)
}

internal fun CanonicalTrack.artistPage(sources: SourceRegistry): CanonicalArtist? = artists.firstOrNull()?.let { artist ->
    artist.uri?.takeIf { sources.offer<EntityPagesCapability>(it) != null }?.let { CanonicalArtist(it, artist.name) }
}
