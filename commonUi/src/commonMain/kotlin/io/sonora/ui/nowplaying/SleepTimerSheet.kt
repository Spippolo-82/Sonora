package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.sonora.ui.library.LibraryChip
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.ElevatedBarDialog
import io.ymusic.ui.SleepChoice
import io.ymusic.ui.SliderA11y
import io.ymusic.ui.SlimSeekBar
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.formatMillis
import io.ymusic.ui.formatTimeOfDay
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_sleep_timer
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.ic_sleep_timer
import io.ymusic.ui.resources.sleep_add_minutes
import io.ymusic.ui.resources.sleep_end_of_track
import io.ymusic.ui.resources.sleep_hours
import io.ymusic.ui.resources.sleep_hours_minutes
import io.ymusic.ui.resources.sleep_minutes
import io.ymusic.ui.resources.sleep_pausing_after_track
import io.ymusic.ui.resources.sleep_pausing_in
import io.ymusic.ui.resources.sleep_restart
import io.ymusic.ui.resources.sleep_start
import io.ymusic.ui.resources.sleep_stops_at
import io.ymusic.ui.resources.sleep_turn_off
import io.ymusic.ui.spokenAs
import io.ymusic.ui.spokenDuration
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt
import kotlin.time.Clock

private const val MIN_MINUTES = 5
private const val MAX_MINUTES = 180
private const val STEP_MINUTES = 5
private const val EXTEND_MINUTES = 5
private val PresetMinutes = listOf(15, 30, 45, 60, 90)

/**
 * The sleep timer: preset pills, a custom length on the slider, and Start; while one runs, a card with the time left,
 * +5 min and Turn off.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SleepTimerSheet(
    sleepMs: Long?,
    afterCurrent: Boolean,
    lastMinutes: Int,
    onDismiss: () -> Unit,
    onChoose: (SleepChoice) -> Unit,
) {
    var minutes by remember { mutableStateOf(lastMinutes.coerceIn(MIN_MINUTES, MAX_MINUTES)) }
    var endOfTrack by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            nowMs = Clock.System.now().toEpochMilliseconds()
        }
    }
    val armed = sleepMs != null || afterCurrent
    ElevatedBarDialog(
        title = stringResource(Res.string.cd_sleep_timer),
        onDismiss = onDismiss,
        canScrollBackward = false,
        canScrollForward = false,
        icon = painterResource(Res.drawable.ic_sleep_timer),
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss)
            DialogPrimaryButton(stringResource(if (armed) Res.string.sleep_restart else Res.string.sleep_start)) {
                onChoose(if (endOfTrack) SleepChoice.EndOfTrack else SleepChoice.Timer(minutes))
            }
        },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (armed) {
                ArmedCard(
                    sleepMs = sleepMs,
                    nowMs = nowMs,
                    onExtend = sleepMs?.let {
                        { onChoose(SleepChoice.Timer(((it + 59_999) / 60_000).toInt() + EXTEND_MINUTES)) }
                    },
                    onTurnOff = { onChoose(SleepChoice.Off) },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PresetMinutes.forEach { preset ->
                    LibraryChip(stringResource(Res.string.sleep_minutes, preset), selected = !endOfTrack && minutes == preset) {
                        minutes = preset
                        endOfTrack = false
                    }
                }
                LibraryChip(stringResource(Res.string.sleep_end_of_track), selected = endOfTrack) { endOfTrack = true }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (endOfTrack) stringResource(Res.string.sleep_end_of_track) else durationLabel(minutes),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.a11ySilent(),
                )
                Text(
                    if (endOfTrack) {
                        stringResource(Res.string.sleep_pausing_after_track)
                    } else {
                        stringResource(Res.string.sleep_stops_at, formatTimeOfDay(nowMs + minutes * 60_000L))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            val pickMinutes = { fraction: Float ->
                minutes = MIN_MINUTES + (fraction * (MAX_MINUTES - MIN_MINUTES) / STEP_MINUTES).roundToInt() * STEP_MINUTES
                endOfTrack = false
            }
            val fill = if (endOfTrack) DesignColors.InkFaint else MaterialTheme.colorScheme.primary
            SlimSeekBar(
                fraction = (minutes - MIN_MINUTES).toFloat() / (MAX_MINUTES - MIN_MINUTES),
                enabled = true,
                onSeek = pickMinutes,
                onScrub = { fraction -> fraction?.let(pickMinutes) },
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
                fillColor = fill,
                thumbColor = fill,
                barHeight = 36.dp,
                expressive = true,
                expressiveTrack = 16.dp,
                modifier = Modifier.fillMaxWidth(),
                a11y = SliderA11y(
                    stringResource(Res.string.cd_sleep_timer),
                    if (endOfTrack) stringResource(Res.string.sleep_end_of_track) else spokenDuration(minutes * 60_000L),
                    STEP_MINUTES.toFloat() / (MAX_MINUTES - MIN_MINUTES),
                ),
            )
        }
    }
}

@Composable
private fun ArmedCard(sleepMs: Long?, nowMs: Long, onExtend: (() -> Unit)?, onTurnOff: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.extraLarge, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (sleepMs != null) {
                    stringResource(Res.string.sleep_pausing_in, formatMillis(sleepMs))
                } else {
                    stringResource(Res.string.sleep_pausing_after_track)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = if (sleepMs != null) {
                    Modifier.spokenAs(stringResource(Res.string.sleep_pausing_in, spokenDuration(sleepMs)))
                } else {
                    Modifier
                },
            )
            if (sleepMs != null) {
                Text(stringResource(Res.string.sleep_stops_at, formatTimeOfDay(nowMs + sleepMs)), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onExtend != null) {
                    FilledTonalButton(onClick = onExtend) { Text(stringResource(Res.string.sleep_add_minutes, EXTEND_MINUTES)) }
                }
                FilledTonalButton(onClick = onTurnOff) { Text(stringResource(Res.string.sleep_turn_off)) }
            }
        }
    }
}

@Composable
private fun durationLabel(minutes: Int): String {
    val hours = minutes / 60
    val rest = minutes % 60
    return when {
        hours == 0 -> stringResource(Res.string.sleep_minutes, minutes)
        rest == 0 -> stringResource(Res.string.sleep_hours, hours)
        else -> stringResource(Res.string.sleep_hours_minutes, hours, rest)
    }
}
