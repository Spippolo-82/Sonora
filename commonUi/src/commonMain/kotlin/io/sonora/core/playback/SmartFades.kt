package io.sonora.core.playback

import io.sonora.core.spi.SonoraEngineFeature
import io.sonora.ui.nowplaying.waveformsOf
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Tells Sonora's engine the measured end silences of the playing song and of the one it holds ready, while the
 * user keeps smart fades or the skipping of silence on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun AppGraph.bindSmartFades(scope: CoroutineScope) {
    val waveforms = waveformsOf(this)
    scope.launch {
        core.features.observe<SonoraEngineFeature>().flatMapLatest { engine ->
            if (engine == null || !engine.active) return@flatMapLatest emptyFlow()
            combine(settings.flow(AppSettings.smartFades), settings.flow(AppSettings.skipSilence)) { fades, skip -> fades to skip }
                .flatMapLatest { (fades, skip) ->
                    engine.smartFades = fades
                    engine.skipSilence = skip
                    if (!fades && !skip) {
                        engine.clearSilences()
                        emptyFlow()
                    } else {
                        combine(player.queue, engine.upcoming) { queue, upcoming ->
                            val next = upcoming?.let { uri -> queue.items.firstOrNull { (it as? PlayableItem.LocalMedia)?.uri == uri } }
                            listOfNotNull(queue.currentItem as? PlayableItem.LocalMedia, next as? PlayableItem.LocalMedia).distinct()
                        }.distinctUntilChanged().flatMapLatest { songs ->
                            songs.map { song -> waveforms(song).filterNotNull().map { song to it } }.merge()
                        }
                    }
                }.map { (song, waveform) -> engine.setSilences(song.uri, waveform.leadSilenceMs, waveform.tailSilenceMs) }
        }.collect {}
    }
}
