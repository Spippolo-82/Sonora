package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.applySleepChoice
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_sleep_timer
import io.ymusic.ui.resources.ic_sleep_timer
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.quick_casting
import io.ymusic.ui.resources.quick_controls
import io.ymusic.ui.resources.quick_end_of_track
import io.ymusic.ui.resources.quick_off
import io.ymusic.ui.resources.quick_stop_after
import io.ymusic.ui.resources.quick_this_device
import io.ymusic.ui.resources.section_connect
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What a long press on the mini player opens: the playing item's heart and stars, and the controls reached most often. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickControlsSheet(coordinator: PlaybackCoordinator, onDismiss: () -> Unit) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val sleepMs by player.sleepTimerMs.collectAsStateWithLifecycle()
    val afterCurrent by player.sleepAfterCurrent.collectAsStateWithLifecycle()
    val speed = player.config.collectAsStateWithLifecycle().value.speed
    val settings = coordinator.graph.settings
    val lastSleepMinutes by remember(settings) { settings.flow(AppSettings.sleepTimerMinutes) }.collectAsStateWithLifecycle()
    val cast = coordinator.cast
    val connect = devicesSlots(coordinator.graph).isNotEmpty()
    val casting = cast?.session?.collectAsStateWithLifecycle()?.value != null
    val scope = rememberCoroutineScope()
    var sleepOpen by remember { mutableStateOf(false) }
    var speedOpen by remember { mutableStateOf(false) }
    var devicesOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                stringResource(Res.string.quick_controls),
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkStrong),
                modifier = Modifier.padding(start = 8.dp, bottom = 4.dp),
            )
            queue.currentItem?.let { item ->
                Text(
                    item.displayTitle,
                    style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
                MarkRow(rememberItemMark(coordinator, item))
            }
            val tiles = buildList<@Composable (Modifier) -> Unit> {
                add { m ->
                    QuickTile(
                        painterResource(Res.drawable.ic_sleep_timer),
                        stringResource(Res.string.cd_sleep_timer),
                        sleepMs?.let { spokenDuration((it + 59_999) / 60_000 * 60_000) } ?: stringResource(Res.string.quick_off),
                        on = sleepMs != null,
                        modifier = m,
                    ) { sleepOpen = true }
                }
                add { m ->
                    QuickTile(
                        rememberVectorPainter(Symbols.Outlined.Speed),
                        stringResource(Res.string.menu_speed_pitch),
                        "${trimFloat(speed)}×",
                        on = speed != 1f,
                        modifier = m,
                    ) { speedOpen = true }
                }
                if (cast != null || connect) {
                    add { m ->
                        QuickTile(
                            rememberVectorPainter(if (casting) Symbols.Default.CastConnected else Symbols.Outlined.Devices),
                            stringResource(Res.string.section_connect),
                            stringResource(if (casting) Res.string.quick_casting else Res.string.quick_this_device),
                            on = casting,
                            modifier = m,
                        ) { devicesOpen = true }
                    }
                }
                add { m ->
                    QuickTile(
                        rememberVectorPainter(Symbols.Default.SkipNext),
                        stringResource(Res.string.quick_end_of_track),
                        stringResource(if (afterCurrent) Res.string.quick_stop_after else Res.string.quick_off),
                        on = afterCurrent,
                        modifier = m,
                    ) { player.setSleepAfterCurrent(!afterCurrent) }
                }
            }
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                tiles.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { it(Modifier.weight(1f)) }
                        if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (sleepOpen) {
        SleepTimerDialog(
            sleepMs = sleepMs,
            afterCurrent = afterCurrent,
            lastMinutes = lastSleepMinutes,
            onDismiss = { sleepOpen = false },
            onChoose = { choice ->
                sleepOpen = false
                applySleepChoice(coordinator, scope, choice)
            },
        )
    }
    if (speedOpen) PlaybackFxSheet(player, onDismiss = { speedOpen = false })
    if (devicesOpen) DevicesSheet(coordinator, casting) { devicesOpen = false }
}

@Composable
private fun QuickTile(icon: Painter, label: String, value: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = 20.dp, pressed = 12.dp)
    val container = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Column(
        modifier
            .heightIn(min = 88.dp)
            .clip(shape)
            .background(container)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = ink)
        Text(label, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = TextStyle(fontSize = 12.sp, color = ink.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
