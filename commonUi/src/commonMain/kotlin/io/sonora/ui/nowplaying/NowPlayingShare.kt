package io.sonora.ui.nowplaying

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.ShareFeature
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph

/** Opens the share sheet for the track that plays; null without a share feature or a track it can share. */
@Composable
internal fun rememberNowPlayingShare(graph: AppGraph): (() -> Unit)? {
    val features = graph.core.features
    val feature = remember(features) { features.get<ShareFeature>() }
    val control = remember(features) { features.get<PlaybackControl>() }
    val playing = control?.nowPlaying?.collectAsState()?.value
    val enabled = remember(graph) { graph.settings.flow(AppSettings.shareEnabled) }.collectAsState().value
    val track = playing?.track?.let { it.copy(artworkUrl = it.artworkUrl ?: playing.artworkUrl) }
    if (!enabled || feature == null || track == null || !feature.canShare(track)) return null
    return { feature.share(track) }
}
