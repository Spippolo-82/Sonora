package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.settingsHighlight
import io.sonora.ui.eq.rememberEnergySaver
import io.sonora.ui.nowplaying.selectedCheck
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.ListTileTitleStyle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.energy_saver_paused
import io.ymusic.ui.resources.settings_autodj
import io.ymusic.ui.resources.settings_autodj_all_sources
import io.ymusic.ui.resources.settings_autodj_all_sources_hint
import io.ymusic.ui.resources.settings_autodj_count
import io.ymusic.ui.resources.settings_autodj_count_value
import io.ymusic.ui.resources.settings_autodj_hint
import io.ymusic.ui.resources.settings_autodj_threshold
import io.ymusic.ui.resources.settings_autodj_threshold_value
import io.ymusic.ui.resources.settings_cast_yields
import io.ymusic.ui.resources.settings_cast_yields_hint
import io.ymusic.ui.resources.settings_crossfade
import io.ymusic.ui.resources.settings_crossfade_off
import io.ymusic.ui.resources.settings_crossfade_same_album
import io.ymusic.ui.resources.settings_crossfade_same_album_hint
import io.ymusic.ui.resources.settings_crossfade_seconds
import io.ymusic.ui.resources.settings_energy_saver
import io.ymusic.ui.resources.settings_energy_saver_hint
import io.ymusic.ui.resources.settings_engine
import io.ymusic.ui.resources.settings_engine_hint
import io.ymusic.ui.resources.settings_engine_sonora
import io.ymusic.ui.resources.settings_engine_ymusic
import io.ymusic.ui.resources.settings_fade_on_pause
import io.ymusic.ui.resources.settings_fade_on_pause_hint
import io.ymusic.ui.resources.settings_normalization
import io.ymusic.ui.resources.settings_normalization_album
import io.ymusic.ui.resources.settings_normalization_off
import io.ymusic.ui.resources.settings_normalization_preamp
import io.ymusic.ui.resources.settings_normalization_track
import io.ymusic.ui.resources.settings_prevent_clipping
import io.ymusic.ui.resources.settings_prevent_clipping_hint
import io.ymusic.ui.resources.settings_section_autodj
import io.ymusic.ui.resources.settings_section_engine
import io.ymusic.ui.resources.settings_section_normalization
import io.ymusic.ui.resources.settings_section_queue
import io.ymusic.ui.resources.settings_section_streaming
import io.ymusic.ui.resources.settings_section_transitions
import io.ymusic.ui.resources.settings_skip_silence
import io.ymusic.ui.resources.settings_skip_silence_hint
import io.ymusic.ui.resources.settings_skip_unplayable
import io.ymusic.ui.resources.settings_skip_unplayable_hint
import io.ymusic.ui.resources.settings_smart_fades
import io.ymusic.ui.resources.settings_smart_fades_hint
import io.ymusic.ui.resources.settings_sonos_match_volume
import io.ymusic.ui.resources.settings_sonos_match_volume_hint
import io.ymusic.ui.resources.settings_stream_kbps
import io.ymusic.ui.resources.settings_stream_mobile
import io.ymusic.ui.resources.settings_stream_original
import io.ymusic.ui.resources.settings_stream_wifi
import io.ymusic.ui.resources.settings_yt_stable_volume
import io.ymusic.ui.resources.settings_yt_stable_volume_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AutoDjSettings(graph: AppGraph, hasServer: Boolean) {
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    SettingsSection(Res.string.settings_section_autodj) {
        ToggleRow(graph, AppSettings.autoDj, Res.string.settings_autodj, Res.string.settings_autodj_hint)
        val threshold by remember(graph) { settings.flow(AppSettings.autoDjThreshold) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_autodj_threshold,
            current = threshold,
            options = (1..10).toList(),
            label = { pluralStringResource(Res.plurals.settings_autodj_threshold_value, it, it) },
        ) { scope.launch { settings.put(AppSettings.autoDjThreshold, it) } }
        val count by remember(graph) { settings.flow(AppSettings.autoDjCount) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_autodj_count,
            current = count,
            options = listOf(1, 3, 5, 10, 15, 20),
            label = { pluralStringResource(Res.plurals.settings_autodj_count_value, it, it) },
        ) { scope.launch { settings.put(AppSettings.autoDjCount, it) } }
        if (hasServer && graph.mediaStore != null) {
            ToggleRow(graph, AppSettings.autoDjAllSources, Res.string.settings_autodj_all_sources, Res.string.settings_autodj_all_sources_hint)
        }
    }
}

@Composable
internal fun NormalizationSettings(graph: AppGraph) {
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    SettingsSection(Res.string.settings_section_normalization) {
        val mode by remember(graph) { settings.flow(AppSettings.normalization) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_normalization,
            current = mode.takeIf { it in NormalizationLabels } ?: "track",
            options = NormalizationLabels.keys.toList(),
            label = { stringResource(NormalizationLabels.getValue(it)) },
        ) { scope.launch { settings.put(AppSettings.normalization, it) } }
        val preamp by remember(graph) { settings.flow(AppSettings.normalizationPreamp) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_normalization_preamp,
            current = preamp.toInt(),
            options = (-12..12 step 2).toList(),
            label = { (if (it > 0) "+$it" else "$it") + " dB" },
        ) { scope.launch { settings.put(AppSettings.normalizationPreamp, it.toFloat()) } }
        ToggleRow(graph, AppSettings.preventClipping, Res.string.settings_prevent_clipping, Res.string.settings_prevent_clipping_hint)
        ToggleRow(graph, AppSettings.stableVolume, Res.string.settings_yt_stable_volume, Res.string.settings_yt_stable_volume_hint)
    }
}

/** Which engine plays device and server songs, where the platform ships Sonora's own beside upstream's. */
@Composable
internal fun EngineSettings(graph: AppGraph) {
    if (graph.core.features.get<io.sonora.core.spi.SonoraEngineFeature>() == null) return
    val scope = rememberCoroutineScope()
    SettingsSection(Res.string.settings_section_engine) {
        val engine by remember(graph) { graph.settings.flow(AppSettings.playbackEngine) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_engine,
            current = if (engine == SONORA_ENGINE) SONORA_ENGINE else YMUSIC_ENGINE,
            options = listOf(YMUSIC_ENGINE, SONORA_ENGINE),
            label = { stringResource(if (it == SONORA_ENGINE) Res.string.settings_engine_sonora else Res.string.settings_engine_ymusic) },
            hint = Res.string.settings_engine_hint,
        ) { scope.launch { graph.settings.put(AppSettings.playbackEngine, it) } }
        if (rememberEnergySaverShown(graph)) {
            ToggleRow(graph, AppSettings.energySaver, Res.string.settings_energy_saver, Res.string.settings_energy_saver_hint)
        }
    }
}

/** Shown while it is on too, so a phone or an output that cannot do it never hides the way out. */
@Composable
private fun rememberEnergySaverShown(graph: AppGraph): Boolean {
    val feature = graph.core.features.get<io.sonora.core.spi.SonoraEngineFeature>()?.takeIf { it.active } ?: return false
    val available by feature.energySaverAvailable.collectAsStateWithLifecycle()
    return available || rememberEnergySaver(graph)
}

private const val YMUSIC_ENGINE = "ymusic"
private const val SONORA_ENGINE = "sonora"

@Composable
internal fun TransitionSettings(graph: AppGraph) {
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    val saver = rememberEnergySaver(graph)
    SettingsSection(Res.string.settings_section_transitions) {
        val seconds by remember(graph) { settings.flow(AppSettings.crossfadeSeconds) }.collectAsStateWithLifecycle()
        ChoiceRow(
            Res.string.settings_crossfade,
            current = seconds,
            options = listOf(0, 1, 2, 3, 4, 5, 6, 8, 10, 12, 15, 20, 25, 30),
            label = {
                if (it <= 0) stringResource(Res.string.settings_crossfade_off) else stringResource(Res.string.settings_crossfade_seconds, it)
            },
            note = Res.string.energy_saver_paused.takeIf { seconds > 0 && saver },
        ) { scope.launch { settings.put(AppSettings.crossfadeSeconds, it) } }
        ToggleRow(graph, AppSettings.crossfadeSameAlbum, Res.string.settings_crossfade_same_album, Res.string.settings_crossfade_same_album_hint)
        if (graph.core.features.get<io.sonora.core.spi.SonoraEngineFeature>()?.active == true) {
            ToggleRow(graph, AppSettings.smartFades, Res.string.settings_smart_fades, Res.string.settings_smart_fades_hint)
            ToggleRow(graph, AppSettings.skipSilence, Res.string.settings_skip_silence, Res.string.settings_skip_silence_hint)
        }
        ToggleRow(graph, AppSettings.fadeOnPause, Res.string.settings_fade_on_pause, Res.string.settings_fade_on_pause_hint)
    }
}

@Composable
internal fun StreamingSettings(graph: AppGraph) {
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    SettingsSection(Res.string.settings_section_streaming) {
        for ((title, setting) in listOf(
            Res.string.settings_stream_wifi to AppSettings.streamKbps,
            Res.string.settings_stream_mobile to AppSettings.streamKbpsMobile,
        )) {
            val kbps by remember(graph, setting) { settings.flow(setting) }.collectAsStateWithLifecycle()
            ChoiceRow(
                title,
                current = kbps,
                options = listOf(0, 320, 256, 192, 128, 96),
                label = { if (it <= 0) stringResource(Res.string.settings_stream_original) else stringResource(Res.string.settings_stream_kbps, it) },
            ) { scope.launch { settings.put(setting, it) } }
        }
    }
}

@Composable
internal fun QueueSettings(graph: AppGraph) {
    SettingsSection(Res.string.settings_section_queue) {
        ToggleRow(graph, AppSettings.skipUnplayable, Res.string.settings_skip_unplayable, Res.string.settings_skip_unplayable_hint)
        if (graph.castPlatform != null) {
            ToggleRow(graph, AppSettings.castYields, Res.string.settings_cast_yields, Res.string.settings_cast_yields_hint)
            ToggleRow(graph, AppSettings.sonosMatchVolume, Res.string.settings_sonos_match_volume, Res.string.settings_sonos_match_volume_hint)
        }
    }
}

private val NormalizationLabels = linkedMapOf(
    "off" to Res.string.settings_normalization_off,
    "track" to Res.string.settings_normalization_track,
    "album" to Res.string.settings_normalization_album,
)

/** A setting with a few values: the title over the current value, a menu of the others on tap. */
@Composable
internal fun <T> ChoiceRow(
    title: StringResource,
    current: T,
    options: List<T>,
    label: @Composable (T) -> String,
    hint: StringResource? = null,
    note: StringResource? = null,
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Column(
            Modifier
                .fillMaxWidth()
                .settingsHighlight(stringResource(title))
                .clickable { open = true }
                .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        ) {
            Text(stringResource(title), style = ListTileTitleStyle)
            Text(
                label(current),
                style = ListTileSupportingStyle,
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
            if (hint != null) {
                Text(stringResource(hint), style = ListTileSupportingStyle, modifier = Modifier.padding(top = DesignSpacing.Space2))
            }
            if (note != null) {
                Text(
                    stringResource(note),
                    style = ListTileSupportingStyle,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = DesignSpacing.Space2),
                )
            }
        }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { value ->
                DropdownMenuItem(
                    text = { Text(label(value)) },
                    trailingIcon = selectedCheck(value == current),
                    onClick = {
                        open = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
