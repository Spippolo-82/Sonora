package io.sonora.ui.eq

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.eq.EqState
import io.sonora.core.spi.eq.ParametricEqFeature
import io.ymusic.ui.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the ten bands and the equalizer's profiles in step: the profile taking over (another output, the bands
 * mode coming back) sets its bands, and the bands the user moves are kept with the profile in use. Called once
 * the saved bands are restored, so a profile never takes the ones of the last run for an edit.
 */
internal fun AppGraph.bindParametricEq(scope: CoroutineScope) {
    scope.launch {
        core.features.observe<ParametricEqFeature>().collectLatest { eq ->
            if (eq == null) return@collectLatest
            coroutineScope {
                launch { player.config.map { it.inAppAudioFx }.distinctUntilChanged().collect { eq.bypass = !it } }
                launch {
                    eq.state.distinctUntilChangedBy { it.key to it.profile.parametric }.collect { state ->
                        val bands = state.profile.bands
                        when {
                            state.profile.parametric -> Unit
                            bands == null -> eq.setBands(player.config.value.eqBands)
                            else -> player.setEqBands(bands)
                        }
                    }
                }
                launch { player.config.map { it.eqBands }.distinctUntilChanged().drop(1).collect { eq.setBands(it) } }
            }
        }
    }
}

/** The parametric equalizer and its state, null on an engine without one. */
internal class ParametricEqUi(val feature: ParametricEqFeature, val state: EqState)

@Composable
internal fun rememberParametricEq(graph: AppGraph): ParametricEqUi? {
    val flow = remember(graph) { graph.core.features.observe<ParametricEqFeature>() }
    val feature by flow.collectAsStateWithLifecycle(graph.core.features.get<ParametricEqFeature>())
    val eq = feature ?: return null
    val state by eq.state.collectAsStateWithLifecycle()
    return ParametricEqUi(eq, state)
}

internal enum class EqPage { Main, Headphones, Profiles }
