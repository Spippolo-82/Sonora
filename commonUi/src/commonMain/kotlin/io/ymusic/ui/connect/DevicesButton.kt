package io.ymusic.ui.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.GoToRequest
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.cast.CastPanel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_internet
import io.ymusic.ui.resources.connect_internet_hint
import io.ymusic.ui.resources.connect_offline
import io.ymusic.ui.resources.connect_paired
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_take
import io.ymusic.ui.resources.connect_this_device
import io.ymusic.ui.resources.connect_via_internet
import io.ymusic.ui.resources.devices_cast
import io.ymusic.ui.resources.devices_link
import io.ymusic.ui.resources.devices_link_hint
import io.ymusic.ui.resources.devices_other
import io.ymusic.ui.resources.devices_together
import io.ymusic.ui.resources.devices_together_hint
import io.ymusic.ui.resources.section_connect
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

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
    val connect = coordinator.graph.deviceConnect
    if (cast == null && connect == null) return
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

/** Where the music plays, named: this device or the cast target; a tap opens the same sheet as [DevicesButton]. */
@Composable
internal fun OutputPill(coordinator: PlaybackCoordinator, modifier: Modifier = Modifier) {
    val cast = coordinator.cast
    val connect = coordinator.graph.deviceConnect
    if (cast == null && connect == null) return
    val session = cast?.session?.collectAsStateWithLifecycle()?.value
    var open by remember { mutableStateOf(false) }
    val tint = if (session != null) DesignColors.Accent else DesignColors.InkSecondary
    Row(
        modifier.heightIn(min = 40.dp).widthIn(max = 220.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(DesignColors.FieldPill)
            .clickable(role = Role.Button) { open = true }
            .padding(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (session != null) Symbols.Default.CastConnected else Symbols.Outlined.PhoneAndroid, null, Modifier.size(18.dp), tint = tint)
        Text(
            session?.device?.name ?: stringResource(Res.string.connect_this_device),
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (open) DevicesSheet(coordinator, session != null) { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DevicesSheet(coordinator: PlaybackCoordinator, casting: Boolean, onDismiss: () -> Unit) {
    val cast = coordinator.cast
    val connect = coordinator.graph.deviceConnect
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
                null,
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
            if (connect != null) {
                val peers by connect.transport.peers.collectAsState()
                val linked = peers.filter { it.paired }
                if (linked.isEmpty()) {
                    SheetRow(Symbols.Outlined.Link, stringResource(Res.string.devices_link), stringResource(Res.string.devices_link_hint), onClick = openDevices)
                } else {
                    Heading(stringResource(Res.string.connect_paired))
                    LinkedDevices(connect, linked, onDismiss)
                }
            }
            if (cast != null) {
                Heading(stringResource(Res.string.devices_cast))
                Column(Modifier.padding(horizontal = 24.dp)) { CastPanel(coordinator, cast) }
            }
            if (connect != null) {
                HorizontalDivider(color = DesignColors.Divider, modifier = Modifier.padding(top = 8.dp))
                Heading(stringResource(Res.string.devices_other))
                InternetRow(connect.transport)
                SheetRow(Symbols.Outlined.Groups, stringResource(Res.string.devices_together), stringResource(Res.string.devices_together_hint), onClick = openDevices)
            }
        }
    }
}

@Composable
private fun InternetRow(transport: ConnectTransport) {
    val internet by transport.internet.collectAsState()
    val scope = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = internet, role = Role.Switch) { on -> scope.launch { transport.setInternet(on) } }
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Symbols.Outlined.Public, null, tint = if (internet) DesignColors.Accent else DesignColors.InkSecondary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.connect_internet), style = TextStyle(fontSize = 16.sp, color = DesignColors.Ink))
            Text(stringResource(Res.string.connect_internet_hint), style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary))
        }
        CompactSwitch(internet)
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, subtitle: String?, selected: Boolean = false, onClick: (() -> Unit)?) {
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
            subtitle?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary)) }
        }
        if (selected) Icon(Symbols.Default.Check, null, tint = DesignColors.Accent)
    }
}

@Composable
private fun LinkedDevices(connect: DeviceConnect, linked: List<ConnectPeer>, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun run(peerId: String, action: suspend () -> Unit) {
        if (busy != null) return
        busy = peerId
        error = null
        scope.launch {
            try {
                action()
                onDone()
            } catch (e: ConnectException) {
                error = errorText(e)
            } finally {
                busy = null
            }
        }
    }

    Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        linked.forEach { peer ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Symbols.Outlined.Devices, null, tint = DesignColors.InkSecondary)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(peer.name, style = TextStyle(fontSize = 16.sp, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val note = when {
                            !peer.online -> stringResource(Res.string.connect_offline)
                            peer.remote -> stringResource(Res.string.connect_via_internet)
                            else -> null
                        }
                        note?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary)) }
                    }
                    if (busy == peer.id) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                if (peer.online) {
                    Row(Modifier.padding(start = 40.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = busy == null, onClick = { run(peer.id) { connect.sendTo(peer.id) } }) {
                            Text(stringResource(Res.string.connect_send))
                        }
                        OutlinedButton(enabled = busy == null, onClick = { run(peer.id) { connect.takeFrom(peer.id) } }) {
                            Text(stringResource(Res.string.connect_take))
                        }
                    }
                }
            }
        }
        error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.Accent)) }
    }
}
