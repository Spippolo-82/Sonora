package io.sonora.core.playback

import io.sonora.core.spi.NowPlayingItem
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.PlaybackHead
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.ui.artistText
import io.ymusic.ui.server.MusicServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/** The player as the features read and steer it. */
internal class AppPlaybackControl(
    private val player: Player,
    server: StateFlow<MusicServer?>,
    scope: CoroutineScope,
    private val isEpisode: (String) -> Boolean,
) : PlaybackControl {
    override val nowPlaying: StateFlow<NowPlayingItem?> =
        combine(player.queue, player.status, server) { queue, status, activeServer ->
            queue.currentItem?.let { item -> nowPlayingItem(item, artistText(item, status), activeServer) }
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, null)

    override val head: StateFlow<PlaybackHead> =
        combine(player.progress, player.status, player.config) { progress, status, config ->
            val ended = (status.state as? PlaybackState.Prepared)?.ended == true
            PlaybackHead(progress.positionMs, status.playWhenReady && !ended, config.speed)
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, PlaybackHead(0L, playing = false, speed = 1f))

    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    private fun nowPlayingItem(item: PlayableItem, fallbackArtist: String?, activeServer: MusicServer?): NowPlayingItem {
        val track = item.mediaUri(activeServer)?.let { item.canonicalTrack(it, item is PlayableItem.LocalMedia && isEpisode(item.uri)) }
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
            )
        }
    }
}
