package io.sonora.ui.eq

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.eq.EqCurve
import io.sonora.core.spi.eq.EqFilter
import io.sonora.core.spi.eq.EqFilterType
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.SheetHeader
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.SliderTile
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.eq_add_band
import io.ymusic.ui.resources.eq_empty
import io.ymusic.ui.resources.eq_find_headphones
import io.ymusic.ui.resources.eq_preamp
import io.ymusic.ui.resources.eq_preamp_title
import io.ymusic.ui.resources.sound_db
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.resources.sound_ok
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The equalizer of Sonora's engine past its ten bands: the parametric editor and its two side pages. */
@Composable
internal fun ParametricEqSheet(eq: ParametricEqUi, page: EqPage, onPage: (EqPage) -> Unit, onDismiss: () -> Unit) {
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            when (page) {
                EqPage.Main -> ParametricEditor(eq, onPage, onDismiss)
                EqPage.Headphones -> HeadphoneSearchPage(eq.feature, onBack = { onPage(EqPage.Main) })
                EqPage.Profiles -> OutputProfilesPage(eq, onBack = { onPage(EqPage.Main) })
            }
        }
    }
}

@Composable
private fun ParametricEditor(eq: ParametricEqUi, onPage: (EqPage) -> Unit, onDismiss: () -> Unit) {
    val curve = eq.state.profile.curve
    var open by remember(eq.state.key) { mutableStateOf<Int?>(null) }
    var preampOpen by remember { mutableStateOf(false) }
    SheetHeader(stringResource(Res.string.sound_eq), profileSummary(eq.state.profile), icon = rememberVectorPainter(Symbols.Outlined.Equalizer))
    EqOutputHeader(eq, onProfiles = { onPage(EqPage.Profiles) })
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        EqCurveChart(curve, open, onSelect = { open = it }) { index, hz, db -> eq.feature.setCurve(curve.moved(index, hz, db)) }
    }
    if (curve.filters.isEmpty()) {
        Text(stringResource(Res.string.eq_empty), style = ListTileSupportingStyle, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
    } else {
        SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            curve.filters.forEachIndexed { index, filter ->
                EqBandTile(
                    index,
                    filter,
                    open = open == index,
                    onOpen = { open = index.takeIf { open != index } },
                    onChange = { changed -> eq.feature.setCurve(curve.copy(filters = curve.filters.toMutableList().also { it[index] = changed })) },
                    onRemove = {
                        open = null
                        eq.feature.setCurve(curve.copy(filters = curve.filters.filterIndexed { i, _ -> i != index }))
                    },
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            enabled = curve.filters.size < EqCurve.MAX_FILTERS,
            onClick = {
                eq.feature.setCurve(curve.copy(filters = curve.filters + EqFilter(EqFilterType.Peak, 1000f, 0f, 1f)))
                open = curve.filters.size
            },
        ) {
            Icon(Symbols.Outlined.Add, null, Modifier.size(18.dp))
            Text(stringResource(Res.string.eq_add_band), Modifier.padding(start = 8.dp))
        }
        Row(Modifier.weight(1f)) {}
        TextButton(onClick = { preampOpen = !preampOpen }) { Text(stringResource(Res.string.eq_preamp, gainLabel(curve.preampDb))) }
    }
    AnimatedVisibility(preampOpen) {
        SegmentedList(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            SliderTile(stringResource(Res.string.eq_preamp_title), stringResource(Res.string.sound_db, gainLabel(curve.preampDb)), curve.preampDb, -24f..6f, 0, true) {
                eq.feature.setCurve(curve.copy(preampDb = (it * 10f).roundToInt() / 10f))
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onPage(EqPage.Headphones) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(Symbols.Outlined.Headphones, null, Modifier.size(18.dp))
            Text(stringResource(Res.string.eq_find_headphones), Modifier.padding(start = 8.dp))
        }
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(Res.string.sound_ok)) }
    }
}
