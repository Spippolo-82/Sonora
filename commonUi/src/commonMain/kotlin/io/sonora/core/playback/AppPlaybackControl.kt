package io.sonora.core.playback

import io.sonora.core.model.MediaUri
import io.sonora.core.spi.NowPlayingItem
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.PlaybackHead
import io.sonora.core.spi.SkipRange
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.StreamItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.SkipSegment
import io.ymusic.ui.artistText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** The player as the features read and steer it. */
internal class AppPlaybackControl(
    private val player: Player,
    sources: SourceRegistry,
    private val uriOf: (PlayableItem) -> MediaUri?,
    private val scope: CoroutineScope,
    private val isEpisode: (String) -> Boolean,
    private val play: (List<PlayableItem.LocalMedia>, Int) -> Unit,
) : PlaybackControl {
    override val nowPlaying: StateFlow<NowPlayingItem?> =
        combine(player.queue, player.status, sources.activeSources) { queue, status, _ ->
            queue.currentItem?.let { item -> nowPlayingItem(item, artistText(item, status)) }
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, null)

    override val head: StateFlow<PlaybackHead> =
        combine(player.progress, player.status, player.config) { progress, status, config ->
            val ended = (status.state as? PlaybackState.Prepared)?.ended == true
            PlaybackHead(progress.positionMs, status.playWhenReady && !ended, config.speed, progress.durationMs.coerceAtLeast(0L))
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, PlaybackHead(0L, playing = false, speed = 1f))

    override fun seekTo(positionMs: Long) = onMain { player.seekTo(positionMs) }

    override fun playStreams(items: List<StreamItem>, startIndex: Int) = onMain { play(items.map { it.toLocalMedia() }, startIndex) }

    override fun setSkipRanges(entry: Any, ranges: List<SkipRange>) {
        val item = entry as? PlayableItem ?: return
        onMain { player.setSkipSegments(item, ranges.map { SkipSegment(it.startMs, it.lengthMs) }) }
    }

    override fun clearSkipRanges() = onMain { player.clearSkipSegments() }

    override fun pause() = onMain { player.pause() }

    override fun togglePlay() = onMain { player.togglePlay() }

    override fun skipNext() = onMain { player.skipNext() }

    override fun skipPrevious() = onMain { player.skipPrev() }

    /** The player is main-thread only, and features steer it from their own scopes. Inline when already there. */
    private fun onMain(command: () -> Unit) {
        scope.launch(Dispatchers.Main.immediate) { command() }
    }

    override fun handoffQueue(): JsonObject? = HandoffWire.queue(player)

    override fun playHandoff(queue: JsonObject): Boolean = HandoffWire.play(player, queue)

    private fun nowPlayingItem(item: PlayableItem, fallbackArtist: String?): NowPlayingItem {
        val track = uriOf(item)?.let { item.canonicalTrack(it, item is PlayableItem.LocalMedia && isEpisode(item.uri)) }
        return when (item) {
            is PlayableItem.LocalMedia -> NowPlayingItem(
                entry = item,
                track = track,
                title = item.displayTitle,
                artist = item.artist,
                album = item.album,
                durationMs = item.durationMs,
                fallbackArtist = fallbackArtist,
                fileUri = item.uri.takeIf { it.startsWith("file:") || it.startsWith("content:") },
                video = false,
                streamUrl = item.uri.takeIf { it.startsWith("http://") || it.startsWith("https://") },
                videoId = item.videoId,
                subtitle = item.displaySubtitle,
                artworkUrl = item.displayThumbnailUrl,
            )
            is PlayableItem.YtMedia -> NowPlayingItem(
                entry = item,
                track = track,
                title = item.displayTitle,
                artist = item.artist,
                album = null,
                durationMs = item.durationMs,
                fallbackArtist = fallbackArtist,
                fileUri = null,
                video = true,
                videoId = item.videoId,
                subtitle = item.displaySubtitle,
                artworkUrl = item.displayThumbnailUrl,
            )
        }
    }
}
