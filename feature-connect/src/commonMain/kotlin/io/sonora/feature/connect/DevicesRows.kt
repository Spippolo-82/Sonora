@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.sonora.feature.connect

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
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
    val widgets = LocalSonoraWidgets.current
    if (linked.isEmpty()) {
        widgets.SegmentedList(TileGroup) {
            widgets.ListTile(stringResource(Res.string.devices_link), stringResource(Res.string.devices_link_hint), LinkIcon, { widgets.ListTileChevron() }, openPage)
        }
    } else {
        widgets.SectionLabel(stringResource(Res.string.connect_paired))
        LinkedDevices(connect, linked, onDone)
    }
}

/** The Devices sheet's Connect switches and rooms, under its other devices. */
@Composable
internal fun OtherDevicesRows(connect: DeviceConnect, openPage: () -> Unit) {
    val widgets = LocalSonoraWidgets.current
    val internet by connect.transport.internet.collectAsState()
    val scope = rememberCoroutineScope()
    val setInternet: (Boolean) -> Unit = { on -> scope.launch { connect.transport.setInternet(on) } }
    widgets.SegmentedList(TileGroup) {
        widgets.ListTile(
            stringResource(Res.string.connect_internet),
            stringResource(Res.string.connect_internet_hint),
            PublicIcon,
            { widgets.Switch(internet, setInternet) },
        ) { setInternet(!internet) }
        widgets.ListTile(stringResource(Res.string.devices_together), stringResource(Res.string.devices_together_hint), GroupsIcon, { widgets.ListTileChevron() }, openPage)
    }
}

private val TileGroup = Modifier.fillMaxWidth().padding(horizontal = 16.dp)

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

    val widgets = LocalSonoraWidgets.current
    widgets.SegmentedList(TileGroup) {
        linked.forEach { peer ->
            Column(Modifier.fillMaxWidth()) {
                val note = when {
                    !peer.online -> stringResource(Res.string.connect_offline)
                    peer.remote -> stringResource(Res.string.connect_via_internet)
                    else -> null
                }
                widgets.ListTile(
                    peer.name,
                    note,
                    DevicesIcon,
                    if (busy == peer.id) {
                        { LoadingIndicator(Modifier.size(20.dp)) }
                    } else {
                        null
                    },
                    null,
                )
                if (peer.online) {
                    ListenButtons(
                        onSend = { run(peer.id) { connect.sendTo(peer.id) } },
                        onTake = { run(peer.id) { connect.takeFrom(peer.id) } },
                        modifier = Modifier.padding(start = 72.dp, end = 16.dp, bottom = 12.dp),
                        enabled = busy == null,
                    )
                }
            }
        }
    }
    Column(Modifier.padding(horizontal = 28.dp)) {
        error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = colors.accent)) }
    }
}
