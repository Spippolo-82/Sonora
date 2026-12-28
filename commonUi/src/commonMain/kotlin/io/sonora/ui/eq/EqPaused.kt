package io.sonora.ui.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.SonoraEngineFeature
import io.sonora.ui.widgets.SheetHeader
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.FaderBank
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.energy_saver_eq_paused
import io.ymusic.ui.resources.energy_saver_eq_resume
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.resources.sound_ok
import org.jetbrains.compose.resources.stringResource

/** Whether the energy saver is in force: the user's choice counts only on the Sonora engine. */
@Composable
internal fun rememberEnergySaver(graph: AppGraph): Boolean {
    val on by remember(graph) { graph.settings.flow(AppSettings.energySaver) }.collectAsStateWithLifecycle()
    return on && graph.core.features.get<SonoraEngineFeature>()?.active == true
}

/** Whether the energy saver keeps the equalizer out; a YouTube video plays on another engine and keeps its own. */
@Composable
internal fun rememberEqPaused(graph: AppGraph): Boolean {
    val queue by graph.player.queue.collectAsStateWithLifecycle()
    return rememberEnergySaver(graph) && queue.currentItem !is PlayableItem.YtMedia
}

/** The equalizer while the energy saver keeps it out: why, where to turn it back on, and the bands as they were left. */
@Composable
internal fun EqPausedSheet(graph: AppGraph, onDismiss: () -> Unit) {
    val config by graph.player.config.collectAsStateWithLifecycle()
    val parametric = rememberParametricEq(graph)?.state?.profile?.parametric == true
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            SheetHeader(stringResource(Res.string.sound_eq), icon = rememberVectorPainter(Symbols.Outlined.Equalizer))
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Icon(Symbols.Outlined.BatteryAlert, null)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.energy_saver_eq_paused), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(Res.string.energy_saver_eq_resume), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (!parametric) {
                FaderBank(
                    preamp = config.preampDb,
                    bands = List(BANDS) { config.eqBands.getOrElse(it) { 0f } },
                    enabled = false,
                    onPreampChange = {},
                    onBandChange = { _, _ -> },
                    modifier = Modifier.alpha(PAUSED_ALPHA).padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp).heightIn(min = 56.dp),
            ) { Text(stringResource(Res.string.sound_ok)) }
        }
    }
}

private const val BANDS = 10
private const val PAUSED_ALPHA = 0.45f
