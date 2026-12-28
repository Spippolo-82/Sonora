package io.sonora.core.playback

import io.sonora.core.spi.SonoraEngineFeature
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

internal fun AppGraph.bindEnergySaver(scope: CoroutineScope) {
    scope.launch {
        core.features.observe<SonoraEngineFeature>().filterNotNull().collectLatest { engine ->
            settings.flow(AppSettings.energySaver).collect { engine.energySaver = it }
        }
    }
}
