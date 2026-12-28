package io.sonora.core.playback

import io.sonora.core.spi.SonoraEngineFeature
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * The audio chip takes in a song long before it is heard to its end and closes the output unless the next one follows,
 * so while the saver is on the next song is made ready as soon as one plays. A queue with YouTube videos waits as usual.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun AppGraph.bindEnergySaver(scope: CoroutineScope) {
    val on = settings.flow(AppSettings.energySaver)
    scope.launch {
        core.features.observe<SonoraEngineFeature>().filterNotNull().collectLatest { engine ->
            on.collect { engine.energySaver = it }
        }
    }
    scope.launch {
        val songsOnly = player.queue.map { queue -> queue.items.none { it is PlayableItem.YtMedia } }
        combine(core.features.observe<SonoraEngineFeature>(), on, songsOnly) { engine, saver, songs -> engine?.active == true && saver && songs }
            .distinctUntilChanged()
            .flatMapLatest { if (it) merge(player.status, player.progress) else emptyFlow() }
            .collect { player.preloadNext() }
    }
}
