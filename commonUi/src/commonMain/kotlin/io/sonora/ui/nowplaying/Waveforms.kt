package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.playback.mediaUri
import io.sonora.core.spi.Waveform
import io.sonora.core.spi.WaveformFeature
import io.sonora.core.spi.WaveformRequest
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** The measured profile of a song, null where there is none: no ffmpeg on the platform, a video, a stream left unmeasured. */
internal val LocalWaveforms = staticCompositionLocalOf<(PlayableItem) -> Flow<Waveform?>> { { NoWaveform } }

private val NoWaveform: Flow<Waveform?> = flowOf(null)

internal fun waveformsOf(graph: AppGraph): (PlayableItem) -> Flow<Waveform?> = { item ->
    val feature = graph.core.features.get<WaveformFeature>()
    val media = item as? PlayableItem.LocalMedia
    if (feature == null || media == null) {
        NoWaveform
    } else {
        val key = media.mediaUri(graph.playback.autoDj.server.value)?.toString() ?: media.uri
        feature.waveform(WaveformRequest(key, media.uri))
    }
}

@Composable
internal fun measuredLevels(item: PlayableItem?): FloatArray? {
    val waveforms = LocalWaveforms.current
    val flow = remember(item, waveforms) { item?.let(waveforms) ?: NoWaveform }
    val waveform by flow.collectAsStateWithLifecycle(null)
    return waveform?.levels
}
