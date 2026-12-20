package io.sonora.ui.eq

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.eq.EqFilter
import io.sonora.core.spi.eq.EqFilterType
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.SliderTile
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.eq_band_summary
import io.ymusic.ui.resources.eq_filter_high_shelf
import io.ymusic.ui.resources.eq_filter_low_shelf
import io.ymusic.ui.resources.eq_filter_peak
import io.ymusic.ui.resources.eq_frequency
import io.ymusic.ui.resources.eq_gain
import io.ymusic.ui.resources.eq_remove_band
import io.ymusic.ui.resources.eq_width
import io.ymusic.ui.resources.sound_db
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal fun EqFilterType.label(): StringResource = when (this) {
    EqFilterType.Peak -> Res.string.eq_filter_peak
    EqFilterType.LowShelf -> Res.string.eq_filter_low_shelf
    EqFilterType.HighShelf -> Res.string.eq_filter_high_shelf
}

/** One band as a tile: its number as on the chart, kind, frequency, gain and width; open, the controls that set them. */
@Composable
internal fun EqBandTile(index: Int, filter: EqFilter, open: Boolean, onOpen: () -> Unit, onChange: (EqFilter) -> Unit, onRemove: () -> Unit) {
    val kind = stringResource(filter.type.label())
    val summary = stringResource(Res.string.eq_band_summary, index + 1, kind, frequencyLabel(filter.frequencyHz), gainLabel(filter.gainDb), decimals(filter.q, 2))
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = 56.dp).padding(horizontal = 16.dp).semantics { contentDescription = summary },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                Text("${index + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
            }
            Text(kind, style = ListTileSupportingStyle, maxLines = 1, modifier = Modifier.weight(1f))
            BandValue(frequencyLabel(filter.frequencyHz), Modifier.weight(1.2f))
            BandValue(stringResource(Res.string.sound_db, gainLabel(filter.gainDb)), Modifier.weight(1f))
            BandValue("Q ${decimals(filter.q, 2)}", Modifier.weight(0.9f))
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                ConnectedChoice(
                    options = EqFilterType.entries,
                    selected = filter.type,
                    label = { stringResource(it.label()) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    onSelect = { onChange(filter.copy(type = it)) },
                )
                SliderTile(stringResource(Res.string.eq_frequency), frequencyLabel(filter.frequencyHz), frequencyFraction(filter.frequencyHz), 0f..1f, 0, true) {
                    onChange(filter.copy(frequencyHz = frequencyAt(it)))
                }
                SliderTile(
                    stringResource(Res.string.eq_gain),
                    stringResource(Res.string.sound_db, gainLabel(filter.gainDb)),
                    filter.gainDb,
                    -EqFilter.MAX_GAIN_DB..EqFilter.MAX_GAIN_DB,
                    0,
                    true,
                ) { onChange(filter.copy(gainDb = roundedGain(it))) }
                SliderTile(stringResource(Res.string.eq_width), decimals(filter.q, 2), qFraction(filter.q), 0f..1f, 0, true) {
                    onChange(filter.copy(q = qAt(it)))
                }
                TextButton(onClick = onRemove, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Icon(Symbols.Outlined.Delete, null, Modifier.size(18.dp))
                    Text(stringResource(Res.string.eq_remove_band, index + 1), Modifier.padding(start = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun BandValue(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        softWrap = false,
        textAlign = TextAlign.Center,
        modifier = modifier.clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = 4.dp, vertical = 8.dp),
    )
}
