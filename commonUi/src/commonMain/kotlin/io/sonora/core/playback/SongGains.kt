package io.sonora.core.playback

import io.sonora.core.spi.SongGainFeature
import io.sonora.core.spi.SongGainRequest
import io.sonora.core.spi.SonoraEngineFeature
import io.ymusic.player.MeasuredGain
import io.ymusic.player.NormalizationMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.QueueState
import io.ymusic.player.takesMeasuredGain
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.normalizationModeOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** How many songs after the playing one have their gain ready, for a few skips in a row. */
private const val SONGS_AHEAD = 3

/** While ReplayGain is on, gives the player the gain of the songs on the device it is about to play. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun AppGraph.bindSongGains(scope: CoroutineScope) {
    val on = settings.flow(AppSettings.normalization).map { normalizationModeOf(it) != NormalizationMode.Off }.distinctUntilChanged()
    val upcoming = core.features.observe<SonoraEngineFeature>().flatMapLatest { it?.upcoming ?: flowOf(null) }
    scope.launch {
        combine(on, core.features.observe<SongGainFeature>()) { wanted, feature -> feature?.takeIf { wanted } }
            .flatMapLatest { feature ->
                if (feature == null) {
                    emptyFlow()
                } else {
                    combine(player.queue, upcoming, ::songsSoon).distinctUntilChanged().map { feature to it }
                }
            }
            .collectLatest { (feature, songs) ->
                for (song in songs) {
                    val gain = feature.gain(SongGainRequest(versionOf(song), song.uri, song.durationMs)) ?: continue
                    player.setMeasuredGain(song.uri, MeasuredGain(gain.trackDb, gain.albumDb, gain.trackPeak, gain.albumPeak))
                }
            }
    }
}

/** The playing song first, then the one the engine holds ready, then the queue's next ones. */
private fun songsSoon(queue: QueueState, upcoming: String?): List<PlayableItem.LocalMedia> {
    val held = upcoming?.let { uri -> queue.items.firstOrNull { (it as? PlayableItem.LocalMedia)?.uri == uri } }
    val next = queue.items.drop(queue.currentIndex + 1).take(SONGS_AHEAD)
    return (listOf(queue.currentItem, held) + next).filterIsInstance<PlayableItem.LocalMedia>().filter { it.takesMeasuredGain }.distinctBy { it.uri }
}

/** A library song's key changes with its file, whose tags may have been edited. */
private suspend fun AppGraph.versionOf(song: PlayableItem.LocalMedia): String {
    val row = song.mediaId?.let { mediaStore?.findItem(it) } ?: return song.uri
    return "${song.uri}|${row.fileSize}|${row.lastModified}"
}
