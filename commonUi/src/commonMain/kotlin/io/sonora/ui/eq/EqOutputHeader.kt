package io.sonora.ui.eq

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.eq.AudioOutput
import io.sonora.core.spi.eq.AudioOutputKind
import io.sonora.core.spi.eq.Crossfeed
import io.sonora.core.spi.eq.EqProfile
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.eqPresetLabel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.eq_crossfeed
import io.ymusic.ui.resources.eq_crossfeed_hint
import io.ymusic.ui.resources.eq_crossfeed_light
import io.ymusic.ui.resources.eq_crossfeed_medium
import io.ymusic.ui.resources.eq_crossfeed_strong
import io.ymusic.ui.resources.eq_mode_bands
import io.ymusic.ui.resources.eq_mode_parametric
import io.ymusic.ui.resources.eq_output_all
import io.ymusic.ui.resources.eq_output_all_hint
import io.ymusic.ui.resources.eq_output_own_hint
import io.ymusic.ui.resources.eq_output_phone
import io.ymusic.ui.resources.eq_output_unnamed
import io.ymusic.ui.resources.eq_output_wired
import io.ymusic.ui.resources.eq_summary_autoeq
import io.ymusic.ui.resources.eq_summary_bands
import io.ymusic.ui.resources.eq_summary_edited
import io.ymusic.ui.resources.eq_summary_parametric
import org.jetbrains.compose.resources.stringResource

/** The head of the equalizer on Sonora's engine: whose profile this is (it opens the profiles), the mode, the crossfeed. */
@Composable
internal fun EqOutputHeader(eq: ParametricEqUi, onProfiles: () -> Unit) {
    val state = eq.state
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SegmentedList {
            if (state.perOutput) {
                ListTile(
                    outputName(state.output),
                    supporting = stringResource(Res.string.eq_output_own_hint),
                    icon = outputIcon(state.output),
                    trailing = { ListTileChevron() },
                    onClick = onProfiles,
                )
            } else {
                ListTile(
                    stringResource(Res.string.eq_output_all),
                    supporting = stringResource(Res.string.eq_output_all_hint),
                    icon = Symbols.Outlined.Devices,
                    trailing = { ListTileChevron() },
                    onClick = onProfiles,
                )
            }
        }
        ConnectedChoice(
            options = listOf(false, true),
            selected = state.profile.parametric,
            label = { stringResource(if (it) Res.string.eq_mode_parametric else Res.string.eq_mode_bands) },
            contentPadding = PaddingValues(horizontal = 8.dp),
            onSelect = eq.feature::setParametric,
        )
        val crossfeed = state.profile.crossfeed
        SegmentedList {
            ToggleTile(
                stringResource(Res.string.eq_crossfeed),
                crossfeed != Crossfeed.Off,
                { on -> eq.feature.setCrossfeed(if (on) Crossfeed.Medium else Crossfeed.Off) },
                supporting = stringResource(Res.string.eq_crossfeed_hint),
                icon = Symbols.Outlined.Headphones,
            )
        }
        if (crossfeed != Crossfeed.Off) {
            ConnectedChoice(
                options = listOf(Crossfeed.Light, Crossfeed.Medium, Crossfeed.Strong),
                selected = crossfeed,
                label = {
                    stringResource(
                        when (it) {
                            Crossfeed.Light -> Res.string.eq_crossfeed_light
                            Crossfeed.Strong -> Res.string.eq_crossfeed_strong
                            else -> Res.string.eq_crossfeed_medium
                        },
                    )
                },
                contentPadding = PaddingValues(horizontal = 8.dp),
                onSelect = eq.feature::setCrossfeed,
            )
        }
    }
}

@Composable
internal fun outputName(output: AudioOutput): String = when {
    output.kind == AudioOutputKind.Phone -> stringResource(Res.string.eq_output_phone)
    output.kind == AudioOutputKind.Wired -> stringResource(Res.string.eq_output_wired)
    output.name.isBlank() -> stringResource(Res.string.eq_output_unnamed)
    else -> output.name
}

internal fun outputIcon(output: AudioOutput): ImageVector = when (output.kind) {
    AudioOutputKind.Phone -> Symbols.Outlined.PhoneAndroid
    AudioOutputKind.Wired, AudioOutputKind.Bluetooth, AudioOutputKind.Usb -> Symbols.Outlined.Headphones
    AudioOutputKind.Other -> Symbols.Outlined.Speaker
}

@Composable
internal fun profileSummary(profile: EqProfile): String {
    val headphone = profile.headphone
    return when {
        !profile.parametric -> stringResource(Res.string.eq_summary_bands, stringResource(eqPresetLabel(profile.bands.orEmpty())))
        headphone == null -> stringResource(Res.string.eq_summary_parametric, profile.curve.filters.size)
        profile.edited -> stringResource(Res.string.eq_summary_edited, headphone)
        else -> stringResource(Res.string.eq_summary_autoeq, headphone)
    }
}

/** What the equalizer is set to, for a menu's row: the bands' preset, or the parametric mode. */
@Composable
internal fun eqModeLabel(graph: AppGraph, bands: List<Float>): String =
    if (rememberParametricEq(graph)?.state?.profile?.parametric == true) stringResource(Res.string.eq_mode_parametric) else stringResource(eqPresetLabel(bands))
