package io.ymusic.ui.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.connect_confirm
import io.ymusic.ui.resources.connect_enable
import io.ymusic.ui.resources.connect_error_nothing
import io.ymusic.ui.resources.connect_error_offline
import io.ymusic.ui.resources.connect_error_refused
import io.ymusic.ui.resources.connect_forget
import io.ymusic.ui.resources.connect_idle
import io.ymusic.ui.resources.connect_in_development
import io.ymusic.ui.resources.connect_internet
import io.ymusic.ui.resources.connect_internet_hint
import io.ymusic.ui.resources.connect_intro
import io.ymusic.ui.resources.connect_name_label
import io.ymusic.ui.resources.connect_nearby
import io.ymusic.ui.resources.connect_none_nearby
import io.ymusic.ui.resources.connect_offline
import io.ymusic.ui.resources.connect_pair
import io.ymusic.ui.resources.connect_paired
import io.ymusic.ui.resources.connect_pairing_hint
import io.ymusic.ui.resources.connect_pairing_title
import io.ymusic.ui.resources.connect_pairing_waiting
import io.ymusic.ui.resources.connect_rename
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_take
import io.ymusic.ui.resources.connect_this_device
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.error_generic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val PLAYBACK_POLL_MS = 3_000L

@Composable
fun ConnectScreen(graph: AppGraph) {
    val connect = graph.deviceConnect ?: return
    val transport = connect.transport
    val enabled by transport.enabled.collectAsState()
    val name by transport.deviceName.collectAsState()
    val peers by transport.peers.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var renaming by remember { mutableStateOf(false) }

    /** Runs [action], showing why it failed. */
    fun act(action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: ConnectException) {
                snackbar(errorText(e))
            }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.connect_intro), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(Res.string.connect_enable), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = enabled, onCheckedChange = { on -> scope.launch { transport.setEnabled(on) } })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.connect_internet),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            stringResource(Res.string.connect_internet_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        stringResource(Res.string.connect_in_development),
                        Modifier
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.connect_this_device), style = MaterialTheme.typography.labelMedium)
                        Text(name, style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = { renaming = true }) { Text(stringResource(Res.string.connect_rename)) }
                }
            }
            HorizontalDivider()
        }
        val paired = peers.filter { it.paired }
        if (paired.isNotEmpty()) {
            item { SectionTitle(stringResource(Res.string.connect_paired)) }
            items(paired, key = { "paired-${it.id}" }) { peer ->
                PairedPeerCard(connect, peer, ::act)
            }
        }
        if (enabled) {
            val nearby = peers.filter { !it.paired && it.online }
            item { SectionTitle(stringResource(Res.string.connect_nearby)) }
            if (nearby.isEmpty()) {
                item {
                    Text(
                        stringResource(Res.string.connect_none_nearby),
                        Modifier.padding(horizontal = 16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(nearby, key = { "nearby-${it.id}" }) { peer ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(peer.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { act { transport.pair(peer.id) } }) { Text(stringResource(Res.string.connect_pair)) }
                }
            }
        }
    }

    if (renaming) {
        RenameDialog(name, onDismiss = { renaming = false }) { newName ->
            renaming = false
            scope.launch { transport.setDeviceName(newName) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun PairedPeerCard(connect: DeviceConnect, peer: ConnectPeer, act: (suspend () -> Unit) -> Unit) {
    var playback by remember(peer.id) { mutableStateOf<RemotePlayback?>(null) }
    var reachable by remember(peer.id) { mutableStateOf(peer.online) }
    var refresh by remember(peer.id) { mutableStateOf(0) }
    LaunchedEffect(peer.id, peer.online, refresh) {
        reachable = peer.online
        if (!peer.online) return@LaunchedEffect
        while (true) {
            reachable = try {
                playback = connect.playback(peer.id)
                true
            } catch (e: ConnectException) {
                false
            }
            delay(PLAYBACK_POLL_MS)
        }
    }

    fun then(action: suspend () -> Unit) = act {
        try {
            action()
        } finally {
            refresh++
        }
    }

    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(peer.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { act { connect.transport.forget(peer.id) } }) { Text(stringResource(Res.string.connect_forget)) }
            }
            val now = playback
            when {
                !reachable -> Text(stringResource(Res.string.connect_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                now == null -> Text(stringResource(Res.string.connect_idle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp)) {
                        ArtImage(now.thumbnailUrl, RoundedCornerShape(6.dp)) { ThumbPlaceholder(Icons.Outlined.MusicNote, 20.dp) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        now.subtitle?.let {
                            Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Previous) } }) {
                        Icon(Icons.Default.SkipPrevious, stringResource(Res.string.cd_previous))
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Toggle) } }) {
                        if (now.playing) {
                            Icon(Icons.Default.Pause, stringResource(Res.string.cd_pause))
                        } else {
                            Icon(Icons.Default.PlayArrow, stringResource(Res.string.cd_play))
                        }
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Next) } }) {
                        Icon(Icons.Default.SkipNext, stringResource(Res.string.cd_next))
                    }
                }
            }
            if (reachable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (now != null) {
                        OutlinedButton(onClick = { then { connect.takeFrom(peer.id) } }) { Text(stringResource(Res.string.connect_take)) }
                    }
                    OutlinedButton(onClick = { then { connect.sendTo(peer.id) } }) { Text(stringResource(Res.string.connect_send)) }
                }
            }
        }
    }
}

/** The pairing dialog, over whichever screen is open when another device asks to pair. */
@Composable
fun ConnectPairingHost(graph: AppGraph) {
    val transport = graph.deviceConnect?.transport ?: return
    val pairing by transport.pairing.collectAsState()
    pairing?.let { PairingDialog(it, transport) }
}

@Composable
private fun PairingDialog(pairing: ConnectPairing, transport: ConnectTransport) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text(stringResource(Res.string.connect_pairing_title, pairing.peerName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(pairing.code, Modifier.fillMaxWidth(), fontSize = 40.sp, textAlign = TextAlign.Center)
                Text(
                    stringResource(
                        if (pairing.confirmedHere) Res.string.connect_pairing_waiting else Res.string.connect_pairing_hint,
                        pairing.peerName,
                    ),
                )
            }
        },
        confirmButton = {
            if (!pairing.confirmedHere) {
                Button(onClick = transport::confirmPairing) { Text(stringResource(Res.string.connect_confirm)) }
            }
        },
        dismissButton = { TextButton(onClick = transport::cancelPairing) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_name_label)) },
        text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true) },
        confirmButton = {
            Button(onClick = { onRename(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(Res.string.connect_rename)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

private suspend fun errorText(e: ConnectException): String = when (e.reason) {
    ConnectException.Reason.Offline -> getString(Res.string.connect_error_offline)
    ConnectException.Reason.NotPaired -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.NothingToPlay -> getString(Res.string.connect_error_nothing)
    ConnectException.Reason.Refused -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.Failed -> getString(Res.string.error_generic, CONNECT_FAILED)
}

/** The code a technical Connect failure shows; the transport logs the detail where it failed. */
private const val CONNECT_FAILED = "E93001"
