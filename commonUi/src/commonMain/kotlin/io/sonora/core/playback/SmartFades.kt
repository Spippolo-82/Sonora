package io.sonora.core.playback

import io.sonora.core.spi.SonoraEngineFeature
import io.sonora.ui.nowplaying.waveformsOf
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Tells the engine that fades by the songs' own sound the measured end silences of the playing song and of
 * the one after it, while the user keeps smart fades on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun AppGraph.bindSmartFades(scope: CoroutineScope) {
    val waveforms = waveformsOf(this)
    scope.launch {
        core.features.observe<SonoraEngineFeature>().flatMapLatest { fades ->
            if (fades == null || !fades.active) return@flatMapLatest emptyFlow()
            settings.flow(AppSettings.smartFades).flatMapLatest { on ->
                if (!on) {
                    fades.clearSilences()
                    emptyFlow()
                } else {
                    player.queue.map(::fadingPair).distinctUntilChanged().flatMapLatest { songs ->
                        songs.map { song -> waveforms(song).filterNotNull().map { song to it } }.merge()
                    }
                }
            }.map { (song, waveform) -> fades.setSilences(song.uri, waveform.leadSilenceMs, waveform.tailSilenceMs) }
        }.collect {}
    }
}

/** The playing song and, where the order is known ahead, the one that follows it. */
private fun fadingPair(queue: QueueState): List<PlayableItem.LocalMedia> {
    val current = queue.currentItem as? PlayableItem.LocalMedia
    val nextIndex = queue.currentIndex + 1
    val next = when {
        queue.shuffle -> null
        nextIndex <= queue.items.lastIndex -> queue.items[nextIndex]
        queue.loopMode == LoopMode.All -> queue.items.firstOrNull()
        else -> null
    } as? PlayableItem.LocalMedia
    return listOfNotNull(current, next?.takeIf { it != current })
}
