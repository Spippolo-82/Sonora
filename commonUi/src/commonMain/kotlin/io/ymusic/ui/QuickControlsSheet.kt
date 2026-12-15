package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.nowplaying.SleepTimerSheet
import io.sonora.ui.nowplaying.applySleepChoice
import io.sonora.ui.widgets.ActionSheetHeader
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.ListTileIcon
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
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            val item = queue.currentItem
            ActionSheetHeader(
                stringResource(Res.string.quick_controls),
                item?.displayTitle,
                item?.displayThumbnailUrl,
                showArt = item != null,
                mark = item?.let { rememberItemMark(coordinator, it) },
            )
            SegmentedList(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                ListTile(
                    stringResource(Res.string.cd_sleep_timer),
                    supporting = sleepMs?.let { spokenDuration((it + 59_999) / 60_000 * 60_000) } ?: stringResource(Res.string.quick_off),
                    lead = { ListTileIcon(painterResource(Res.drawable.ic_sleep_timer)) },
                    trailing = { ListTileChevron() },
                ) { sleepOpen = true }
                ListTile(
                    stringResource(Res.string.quick_end_of_track),
                    supporting = stringResource(if (afterCurrent) Res.string.quick_stop_after else Res.string.quick_off),
                    icon = Symbols.Default.SkipNext,
                    trailing = { CompactSwitch(afterCurrent) { player.setSleepAfterCurrent(it) } },
                ) { player.setSleepAfterCurrent(!afterCurrent) }
                ListTile(
                    stringResource(Res.string.menu_speed_pitch),
                    supporting = "${trimFloat(speed)}×",
                    icon = Symbols.Outlined.Speed,
                    trailing = { ListTileChevron() },
                ) { speedOpen = true }
                if (cast != null || connect) {
                    ListTile(
                        stringResource(Res.string.section_connect),
                        supporting = stringResource(if (casting) Res.string.quick_casting else Res.string.quick_this_device),
                        icon = if (casting) Symbols.Default.CastConnected else Symbols.Outlined.Devices,
                        trailing = { ListTileChevron() },
                    ) { devicesOpen = true }
                }
            }
        }
    }
    if (sleepOpen) {
        SleepTimerSheet(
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
