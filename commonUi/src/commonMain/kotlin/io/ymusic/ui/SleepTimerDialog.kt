package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.ui.nowplaying.SleepTimerSheet
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_sleep_timer
import io.ymusic.ui.resources.ic_sleep_timer
import io.ymusic.ui.resources.sleep_pausing_after_track
import io.ymusic.ui.resources.sleep_pausing_in
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What the sleep-timer dialog asks the player for. */
internal sealed interface SleepChoice {
    data class Timer(val minutes: Int) : SleepChoice

    data object EndOfTrack : SleepChoice

    data object Off : SleepChoice
}

private const val MIN_MINUTES = 5
private const val MAX_MINUTES = 180
private const val STEP_MINUTES = 5
private const val EXTEND_MINUTES = 5
private val PresetMinutes = listOf(15, 30, 45, 60, 90)
private val ArmedIconSize = 20.dp

/** The Now Playing bed icon (accent while armed) opening [SleepTimerSheet]. */
@Composable
internal fun SleepTimerButton(
    sleepMs: Long?,
    afterCurrent: Boolean,
    lastMinutes: Int,
    offTint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
    /** While a timer runs, shows the time left beside the glyph. */
    countdown: Boolean = false,
    onChoose: (SleepChoice) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    HoldVideoOverlay(open)
    val armed = when {
        sleepMs != null -> stringResource(Res.string.sleep_pausing_in, spokenDuration((sleepMs + 59_999) / 60_000 * 60_000))
        afterCurrent -> stringResource(Res.string.sleep_pausing_after_track)
        else -> null
    }
    val label = listOfNotNull(stringResource(Res.string.cd_sleep_timer), armed).joinToString(", ")
    if (countdown && sleepMs != null) {
        Row(
            Modifier.height(hitSize).clip(RoundedCornerShape(hitSize / 2))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable(role = Role.Button) { open = true }
                .clearAndSetSemantics { contentDescription = label; role = Role.Button }
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(Res.drawable.ic_sleep_timer), null, Modifier.size(iconSize * 0.8f), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            val seconds = (sleepMs + 999) / 1000
            Text(
                "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer),
            )
        }
    } else {
        ActionIcon(
            painterResource(Res.drawable.ic_sleep_timer),
            label,
            iconSize = iconSize,
            hitSize = hitSize,
            tint = if (sleepMs != null || afterCurrent) DesignColors.Accent else offTint,
            onClick = { open = true },
        )
    }
    if (open) {
        SleepTimerSheet(
            sleepMs = sleepMs,
            afterCurrent = afterCurrent,
            lastMinutes = lastMinutes,
            onDismiss = { open = false },
            onChoose = { choice ->
                open = false
                onChoose(choice)
            },
        )
    }
}
