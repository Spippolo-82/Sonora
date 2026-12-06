package io.ymusic.ui.connect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.connect_handoff_title
import io.ymusic.ui.resources.connect_offline
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_take
import io.ymusic.ui.resources.connect_via_internet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Moves playback to or from a linked device; hidden until a device is linked. */
@Composable
internal fun HandoffButton(
    coordinator: PlaybackCoordinator,
    offTint: androidx.compose.ui.graphics.Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val connect = coordinator.graph.deviceConnect ?: return
    val peers by connect.transport.peers.collectAsState()
    val linked = peers.filter { it.paired }
    if (linked.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    ActionIcon(
        Icons.Outlined.Devices,
        stringResource(Res.string.connect_handoff_title),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = offTint,
        onClick = { open = true },
    )
    if (open) HandoffDialog(connect, linked) { open = false }
}

@Composable
private fun HandoffDialog(connect: DeviceConnect, linked: List<ConnectPeer>, onDismiss: () -> Unit) {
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
                onDismiss()
            } catch (e: ConnectException) {
                error = errorText(e)
            } finally {
                busy = null
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_handoff_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                linked.forEach { peer ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    peer.name,
                                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val note = when {
                                    !peer.online -> stringResource(Res.string.connect_offline)
                                    peer.remote -> stringResource(Res.string.connect_via_internet)
                                    else -> null
                                }
                                note?.let { Text(it, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary)) }
                            }
                            if (busy == peer.id) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                        if (peer.online) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                error?.let { Text(it, Modifier.padding(top = 4.dp), style = TextStyle(fontSize = 13.sp, color = DesignColors.Accent)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cd_close)) } },
    )
}
