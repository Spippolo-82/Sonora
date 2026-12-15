package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.DevicesSheetSlot
import io.sonora.core.design.collectSlots
import io.sonora.ui.widgets.ActionSheetHeader
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SheetSectionLabel
import io.ymusic.ui.cast.CastPanel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_this_device
import io.ymusic.ui.resources.devices_cast
import io.ymusic.ui.resources.devices_other
import io.ymusic.ui.resources.section_connect
import org.jetbrains.compose.resources.stringResource

/** The features' rows of the Devices sheet; empty while none is installed. */
@Composable
internal fun devicesSlots(graph: AppGraph): List<DevicesSheetSlot> = graph.core.uiExtensions.collectSlots<DevicesSheetSlot>().value

/**
 * Where the music plays, as one button: this device, the linked Sonora devices, Chromecast and DLNA, and rooms to
 * listen together. Hidden where none of them is available; each part shows only where it works.
 */
@Composable
internal fun DevicesButton(
    coordinator: PlaybackCoordinator,
    offTint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val cast = coordinator.cast
    if (cast == null && devicesSlots(coordinator.graph).isEmpty()) return
    val casting = cast?.session?.collectAsStateWithLifecycle()?.value != null
    var open by remember { mutableStateOf(false) }
    ActionIcon(
        if (casting) Symbols.Default.CastConnected else Symbols.Outlined.Devices,
        stringResource(Res.string.section_connect),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (casting) DesignColors.Accent else offTint,
        onClick = { open = true },
    )
    if (open) DevicesSheet(coordinator, casting) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicesSheet(coordinator: PlaybackCoordinator, casting: Boolean, onDismiss: () -> Unit) {
    val cast = coordinator.cast
    val slots = devicesSlots(coordinator.graph)
    val openDevices: () -> Unit = {
        onDismiss()
        coordinator.goTo.tryEmit(GoToRequest.Devices)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            ActionSheetHeader(stringResource(Res.string.section_connect), null, null, showArt = false, mark = null)
            SegmentedList(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                ListTile(
                    stringResource(Res.string.connect_this_device),
                    icon = Symbols.Outlined.PhoneAndroid,
                    trailing = if (casting) null else { { Icon(Symbols.Default.Check, null, tint = MaterialTheme.colorScheme.primary) } },
                    onClick = if (casting && cast != null) {
                        {
                            cast.stop()
                            onDismiss()
                        }
                    } else {
                        null
                    },
                )
            }
            slots.forEach { it.Linked(onDone = onDismiss, openPage = openDevices) }
            if (cast != null) {
                SheetSectionLabel(stringResource(Res.string.devices_cast))
                CastPanel(coordinator, cast)
            }
            if (slots.isNotEmpty()) {
                SheetSectionLabel(stringResource(Res.string.devices_other))
                slots.forEach { it.Other(openPage = openDevices) }
            }
        }
    }
}
