package io.sonora.feature.connect

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LocalSonoraColors
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectPeer
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.connect_internet
import io.sonora.feature.connect.resources.connect_internet_hint
import io.sonora.feature.connect.resources.connect_offline
import io.sonora.feature.connect.resources.connect_paired
import io.sonora.feature.connect.resources.connect_via_internet
import io.sonora.feature.connect.resources.devices_link
import io.sonora.feature.connect.resources.devices_link_hint
import io.sonora.feature.connect.resources.devices_together
import io.sonora.feature.connect.resources.devices_together_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The Devices sheet's linked devices, each with listen there and listen here; a link row while there are none. */
@Composable
internal fun LinkedDevicesRows(connect: DeviceConnect, onDone: () -> Unit, openPage: () -> Unit) {
    val peers by connect.transport.peers.collectAsState()
    val linked = peers.filter { it.paired }
    if (linked.isEmpty()) {
        SheetRow(LinkIcon, stringResource(Res.string.devices_link), stringResource(Res.string.devices_link_hint), onClick = openPage)
    } else {
        Heading(stringResource(Res.string.connect_paired))
        LinkedDevices(connect, linked, onDone)
    }
}

/** The Devices sheet's Connect switches and rooms, under its other devices. */
@Composable
internal fun OtherDevicesRows(connect: DeviceConnect, openPage: () -> Unit) {
    InternetRow(connect.transport)
    SheetRow(GroupsIcon, stringResource(Res.string.devices_together), stringResource(Res.string.devices_together_hint), onClick = openPage)
}

@Composable
private fun InternetRow(transport: ConnectTransport) {
    val internet by transport.internet.collectAsState()
    val scope = rememberCoroutineScope()
    val colors = LocalSonoraColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .toggleable(value = internet, role = Role.Switch) { on -> scope.launch { transport.setInternet(on) } }
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PublicIcon, null, tint = if (internet) colors.accent else colors.inkSecondary)
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.connect_internet), style = TextStyle(fontSize = 16.sp, color = colors.ink))
            Text(stringResource(Res.string.connect_internet_hint), style = TextStyle(fontSize = 13.sp, color = colors.inkSecondary))
        }
        LocalSonoraWidgets.current.Switch(internet, null)
    }
}

@Composable
private fun Heading(text: String) {
    Text(
        text,
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = LocalSonoraColors.current.accent),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SheetRow(icon: ImageVector, title: String, subtitle: String?, onClick: () -> Unit) {
    val colors = LocalSonoraColors.current
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = colors.inkSecondary)
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontSize = 16.sp, color = colors.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = colors.inkSecondary)) }
        }
    }
}

@Composable
private fun LinkedDevices(connect: DeviceConnect, linked: List<ConnectPeer>, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val colors = LocalSonoraColors.current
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
                    Icon(DevicesIcon, null, tint = colors.inkSecondary)
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(peer.name, style = TextStyle(fontSize = 16.sp, color = colors.ink))
                        val note = when {
                            !peer.online -> stringResource(Res.string.connect_offline)
                            peer.remote -> stringResource(Res.string.connect_via_internet)
                            else -> null
                        }
                        note?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = colors.inkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (busy == peer.id) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                }
                if (peer.online) {
                    ListenButtons(
                        onSend = { run(peer.id) { connect.sendTo(peer.id) } },
                        onTake = { run(peer.id) { connect.takeFrom(peer.id) } },
                        modifier = Modifier.padding(start = 40.dp),
                        enabled = busy == null,
                    )
                }
            }
        }
        error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = colors.accent)) }
    }
}
