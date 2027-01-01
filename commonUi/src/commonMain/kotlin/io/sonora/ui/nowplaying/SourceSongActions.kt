package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.canonicalTrack
import io.sonora.core.spi.DownloadableCapability
import io.sonora.core.spi.LocalSource
import io.sonora.ui.server.downloadTracks
import io.ymusic.player.PlayableItem
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.load
import io.ymusic.ui.rememberLocalRadio
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.mix_empty
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

/** What the source of a queued song lets be done with it; null where it offers no such thing. */
internal class SourceSongActions(val radio: (() -> Unit)?, val download: (() -> Unit)?)

/**
 * The radio and download of [item] by what its source offers. A YouTube video's are its own page's: a radio that
 * replaces the queue, a download that asks for the format. [keepPlaying] lets the playing song go on into a radio from
 * the phone's library.
 */
@Composable
internal fun rememberSourceSongActions(coordinator: PlaybackCoordinator, item: PlayableItem?, keepPlaying: Boolean = true): SourceSongActions {
    val graph = coordinator.graph
    val sources by graph.core.sources.activeSources.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val localRadio = rememberLocalRadio(coordinator)
    val media = item as? PlayableItem.LocalMedia
    val seed by produceState<MediaUri?>(null, media, sources) { value = media?.let { coordinator.autoDj.seedOf(it) } }
    fun run(block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar(errorText(e).load())
            }
        }
    }
    val streamed = media?.let { graph.tracks.uriOf(it) }
    val downloads = graph.downloads?.takeIf {
        streamed != null && graph.core.sources.offer<DownloadableCapability>(streamed)?.picksFormat == false
    }
    return SourceSongActions(
        radio = seed?.let { track ->
            {
                run {
                    val local = track.takeIf { it.sourceType == LocalSource.SOURCE_TYPE }?.entityId?.toLongOrNull()?.let { graph.mediaStore?.findItem(it) }
                    if (local != null) localRadio(local, keepPlaying) else if (!coordinator.startRadio(track)) snackbar(getString(Res.string.mix_empty))
                }
            }
        },
        download = if (downloads == null || streamed == null || media == null) {
            null
        } else {
            { run { downloadTracks(graph, downloads, listOf(media.canonicalTrack(streamed, episode = false)), snackbar, scans) } }
        },
    )
}
