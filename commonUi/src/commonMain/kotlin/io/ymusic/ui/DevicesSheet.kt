package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.DevicesSheetSlot
import io.sonora.core.design.collectSlots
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
            Text(
                stringResource(Res.string.section_connect),
                style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkStrong),
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
            )
            SheetRow(
                Symbols.Outlined.PhoneAndroid,
                stringResource(Res.string.connect_this_device),
                selected = !casting,
                onClick = if (casting && cast != null) {
                    {
                        cast.stop()
                        onDismiss()
                    }
                } else {
                    null
                },
            )
            slots.forEach { it.Linked(onDone = onDismiss, openPage = openDevices) }
            if (cast != null) {
                Text(
                    stringResource(Res.string.devices_cast),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                )
                Column(Modifier.padding(horizontal = 24.dp)) { CastPanel(coordinator, cast) }
            }
            if (slots.isNotEmpty()) {
                HorizontalDivider(color = DesignColors.Divider, modifier = Modifier.padding(top = 8.dp))
                Text(
                    stringResource(Res.string.devices_other),
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                )
                slots.forEach { it.Other(openPage = openDevices) }
            }
        }
    }
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, selected: Boolean, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (selected) DesignColors.Accent else DesignColors.InkSecondary)
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontSize = 16.sp, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Icon(Symbols.Default.Check, null, tint = DesignColors.Accent)
    }
}
