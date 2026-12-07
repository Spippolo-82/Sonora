package io.ymusic.ui.connect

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.window.DialogProperties
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.connect_confirm
import io.ymusic.ui.resources.connect_enable
import io.ymusic.ui.resources.connect_error_busy
import io.ymusic.ui.resources.connect_error_nothing
import io.ymusic.ui.resources.connect_error_offline
import io.ymusic.ui.resources.connect_error_refused
import io.ymusic.ui.resources.connect_forget
import io.ymusic.ui.resources.connect_idle
import io.ymusic.ui.resources.connect_internet
import io.ymusic.ui.resources.connect_internet_hint
import io.ymusic.ui.resources.connect_intro
import io.ymusic.ui.resources.connect_link_code
import io.ymusic.ui.resources.connect_link_enter
import io.ymusic.ui.resources.connect_link_enter_hint
import io.ymusic.ui.resources.connect_link_show
import io.ymusic.ui.resources.connect_link_show_hint
import io.ymusic.ui.resources.connect_name_label
import io.ymusic.ui.resources.connect_nearby
import io.ymusic.ui.resources.connect_none_nearby
import io.ymusic.ui.resources.connect_offline
import io.ymusic.ui.resources.connect_pair
import io.ymusic.ui.resources.connect_paired
import io.ymusic.ui.resources.connect_pairing_hint
import io.ymusic.ui.resources.connect_pairing_title
import io.ymusic.ui.resources.connect_pairing_waiting
import io.ymusic.ui.resources.connect_relay
import io.ymusic.ui.resources.connect_relay_hint
import io.ymusic.ui.resources.connect_rename
import io.ymusic.ui.resources.connect_room_close
import io.ymusic.ui.resources.connect_room_closed
import io.ymusic.ui.resources.connect_room_code
import io.ymusic.ui.resources.connect_room_hosting_hint
import io.ymusic.ui.resources.connect_room_join
import io.ymusic.ui.resources.connect_room_join_button
import io.ymusic.ui.resources.connect_room_join_hint
import io.ymusic.ui.resources.connect_room_leave
import io.ymusic.ui.resources.connect_room_listening_with
import io.ymusic.ui.resources.connect_room_members
import io.ymusic.ui.resources.connect_room_nobody
import io.ymusic.ui.resources.connect_room_start
import io.ymusic.ui.resources.connect_room_unavailable
import io.ymusic.ui.resources.connect_room_waiting_host
import io.ymusic.ui.resources.connect_rooms
import io.ymusic.ui.resources.connect_rooms_hint
import io.ymusic.ui.resources.connect_save
import io.ymusic.ui.resources.connect_send
import io.ymusic.ui.resources.connect_server_queue
import io.ymusic.ui.resources.connect_server_queue_by
import io.ymusic.ui.resources.connect_server_queue_hint
import io.ymusic.ui.resources.connect_server_queue_save
import io.ymusic.ui.resources.connect_stay_reachable
import io.ymusic.ui.resources.connect_stay_reachable_hint
import io.ymusic.ui.resources.connect_sync_history
import io.ymusic.ui.resources.connect_sync_history_hint
import io.ymusic.ui.resources.connect_take
import io.ymusic.ui.resources.connect_this_device
import io.ymusic.ui.resources.connect_via_internet
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.error_generic
import io.ymusic.ui.resources.video_details_edit
import io.ymusic.ui.server.ServerPlayQueue
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val PLAYBACK_POLL_MS = 3_000L

/** The relay counts messages, so a device over the internet is asked far less often. */
private const val REMOTE_PLAYBACK_POLL_MS = 60_000L

@Composable
fun ConnectScreen(graph: AppGraph) {
    val connect = graph.deviceConnect ?: return
    val transport = connect.transport
    val enabled by transport.enabled.collectAsState()
    val name by transport.deviceName.collectAsState()
    val peers by transport.peers.collectAsState()
    val internet by transport.internet.collectAsState()
    val relayServer by transport.relayServer.collectAsState()
    val stayReachable by remember(graph) { graph.settings.flow(AppSettings.connectStayReachable) }.collectAsState()
    var editingRelay by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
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
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = enabled, onCheckedChange = { on -> scope.launch { transport.setEnabled(on) } })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.connect_internet), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(Res.string.connect_internet_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = internet, onCheckedChange = { on -> scope.launch { transport.setInternet(on) } })
                }
                if (graph.stayReachable && (enabled || internet)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.connect_stay_reachable), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(Res.string.connect_stay_reachable_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = stayReachable,
                            onCheckedChange = { on -> scope.launch { graph.settings.put(AppSettings.connectStayReachable, on) } },
                        )
                    }
                }
                if (internet) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.connect_relay), style = MaterialTheme.typography.labelMedium)
                            Text(relayServer, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { editingRelay = true }) { Text(stringResource(Res.string.video_details_edit)) }
                    }
                    OutlinedButton(onClick = { linking = true }) { Text(stringResource(Res.string.connect_link_code)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.connect_this_device), style = MaterialTheme.typography.labelMedium)
                        Text(name, style = MaterialTheme.typography.titleMedium)
                    }
                    TextButton(onClick = { renaming = true }) { Text(stringResource(Res.string.connect_rename)) }
                }
                graph.historySync?.let { sync ->
                    val syncing by sync.enabled.collectAsState()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.connect_sync_history), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(Res.string.connect_sync_history_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(checked = syncing, onCheckedChange = { on -> scope.launch { sync.setEnabled(on) } })
                    }
                }
            }
            HorizontalDivider()
        }
        item { RoomsSection(graph) }
        item { ServerQueueSection(graph) }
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

    if (editingRelay) {
        RelayDialog(relayServer, onDismiss = { editingRelay = false }) { url ->
            editingRelay = false
            act { transport.setRelayServer(url) }
        }
    }
    if (linking) {
        LinkCodeDialog(transport, onDismiss = { linking = false }) { failure ->
            linking = false
            if (failure != null) scope.launch { snackbar(errorText(failure)) }
        }
    }
    if (renaming) {
        RenameDialog(name, onDismiss = { renaming = false }) { newName ->
            renaming = false
            scope.launch { transport.setDeviceName(newName) }
        }
    }
}

/** Group listening: open a room and share its code, or join one and play along with its host. */
@Composable
private fun RoomsSection(graph: AppGraph) {
    val rooms = graph.playback.rooms ?: return
    val room by rooms.state.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var joining by remember { mutableStateOf(false) }
    LaunchedEffect(rooms) {
        rooms.events.collect { event ->
            when (event) {
                RoomEvent.Closed -> snackbar(getString(Res.string.connect_room_closed))
                is RoomEvent.Failed -> snackbar(
                    (event.error as? ConnectException)?.let { errorText(it) } ?: getString(Res.string.error_generic, ROOM_FAILED),
                )
            }
        }
    }

    fun start(action: () -> Unit) {
        try {
            action()
        } catch (e: ConnectException) {
            scope.launch { snackbar(errorText(e)) }
        }
    }

    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.connect_rooms), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        val current = room
        if (current == null) {
            Text(stringResource(Res.string.connect_rooms_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { start { rooms.host() } }) { Text(stringResource(Res.string.connect_room_start)) }
                OutlinedButton(onClick = { joining = true }) { Text(stringResource(Res.string.connect_room_join)) }
            }
        } else {
            if (current.hosting) {
                Text(stringResource(Res.string.connect_room_code, current.code), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(Res.string.connect_room_hosting_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    current.hostName?.let { stringResource(Res.string.connect_room_listening_with, it) } ?: stringResource(Res.string.connect_room_waiting_host),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Text(
                if (current.members.isEmpty()) stringResource(Res.string.connect_room_nobody) else stringResource(Res.string.connect_room_members, current.members.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
            )
            current.unavailable?.let { title ->
                Text(stringResource(Res.string.connect_room_unavailable, title), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            OutlinedButton(onClick = { rooms.leave() }) {
                Text(stringResource(if (current.hosting) Res.string.connect_room_close else Res.string.connect_room_leave))
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
    }
    if (joining) {
        JoinRoomDialog(onDismiss = { joining = false }) { code ->
            joining = false
            start { rooms.join(code) }
        }
    }
}

@Composable
private fun JoinRoomDialog(onDismiss: () -> Unit, onJoin: (String) -> Unit) {
    var entered by remember { mutableStateOf("") }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_room_join)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.connect_room_join_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(entered, { entered = it.uppercase().take(9) }, singleLine = true, placeholder = { Text("ABCD-EFGH") })
            }
        },
        confirmButton = {
            Button(
                onClick = { onJoin(entered) },
                enabled = entered.count { it in 'A'..'Z' || it in '0'..'9' } == 8,
            ) { Text(stringResource(Res.string.connect_room_join_button)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

/** The queue the music server keeps: saved as it plays, picked up by any of the user's devices. */
@Composable
private fun ServerQueueSection(graph: AppGraph) {
    val sync = graph.playback.serverQueue
    val server by sync.server.collectAsState()
    val current = server?.takeIf { it.keepsPlayQueue } ?: return
    val enabled by sync.enabled.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var saved by remember(current) { mutableStateOf<ServerPlayQueue?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(current, reload) {
        saved = try {
            sync.saved()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("server-queue")?.log(Logger.Level.INFO, "reading the server's play queue failed", e)
            null
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.connect_server_queue), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.connect_server_queue_save, current.account.kind.label), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(Res.string.connect_server_queue_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = enabled, onCheckedChange = { on -> scope.launch { sync.setEnabled(on) } })
        }
        saved?.let { queue ->
            val song = queue.songs.firstOrNull { it.id == queue.currentId } ?: queue.songs.first()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        listOfNotNull(song.artist, queue.changedBy?.let { stringResource(Res.string.connect_server_queue_by, it) }).joinToString(" · "),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = {
                    scope.launch {
                        try {
                            sync.resume()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            graph.logger?.fork("server-queue")?.log(Logger.Level.WARN, "resuming the server's play queue failed", e)
                            snackbar(getString(Res.string.error_generic, SERVER_QUEUE_FAILED))
                        } finally {
                            reload++
                        }
                    }
                }) { Text(stringResource(Res.string.connect_take)) }
            }
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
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
            delay(if (peer.remote) REMOTE_PLAYBACK_POLL_MS else PLAYBACK_POLL_MS)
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
                Column(Modifier.weight(1f)) {
                    Text(peer.name, style = MaterialTheme.typography.titleMedium)
                    if (peer.remote) {
                        Text(
                            stringResource(Res.string.connect_via_internet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { act { connect.transport.forget(peer.id) } }) { Text(stringResource(Res.string.connect_forget)) }
            }
            val now = playback
            when {
                !reachable -> Text(stringResource(Res.string.connect_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                now == null -> Text(stringResource(Res.string.connect_idle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp)) {
                        ArtImage(now.thumbnailUrl, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Outlined.MusicNote, 20.dp) }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                        now.subtitle?.let {
                            Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Previous) } }) {
                        Icon(Symbols.Default.SkipPrevious, stringResource(Res.string.cd_previous))
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Toggle) } }) {
                        if (now.playing) {
                            Icon(Symbols.Default.Pause, stringResource(Res.string.cd_pause))
                        } else {
                            Icon(Symbols.Default.PlayArrow, stringResource(Res.string.cd_play))
                        }
                    }
                    IconButton(onClick = { then { connect.control(peer.id, RemoteControl.Next) } }) {
                        Icon(Symbols.Default.SkipNext, stringResource(Res.string.cd_next))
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
    AppAlertDialog(
        onDismissRequest = {},
        modifier = Modifier.fillMaxWidth(0.94f).widthIn(max = 560.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(Res.string.connect_pairing_title, pairing.peerName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Rows of three, each with its own line height: wrapped emoji at this size overlap the line above.
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    pairing.code.split(' ').filter { it.isNotEmpty() }.chunked(3).forEach { row ->
                        Text(
                            row.joinToString("   "),
                            Modifier.fillMaxWidth(),
                            fontSize = 44.sp,
                            lineHeight = 60.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                        )
                    }
                }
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
private fun RelayDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_relay)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.connect_relay_hint), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(text, { text = it }, singleLine = true, placeholder = { Text("https://ntfy.sh") })
            }
        },
        confirmButton = { Button(onClick = { onSave(text) }) { Text(stringResource(Res.string.connect_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

/**
 * Pairing over the internet: this device shows a code to enter on the other one, or takes the other one's code.
 * The emoji check then follows in the pairing dialog. [onDone] gets the failure, or null once paired.
 */
@Composable
private fun LinkCodeDialog(transport: ConnectTransport, onDismiss: () -> Unit, onDone: (ConnectException?) -> Unit) {
    var showing by remember { mutableStateOf(true) }
    val code = remember { transport.newLinkCode() }
    var entered by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showing, submitted) {
        val target = if (showing) code else submitted ?: return@LaunchedEffect
        try {
            transport.pairWithCode(target, showing)
            onDone(null)
        } catch (e: ConnectException) {
            onDone(e)
        }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_link_code)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(showing, onClick = { showing = true; submitted = null }, label = { Text(stringResource(Res.string.connect_link_show)) })
                    FilterChip(!showing, onClick = { showing = false }, label = { Text(stringResource(Res.string.connect_link_enter)) })
                }
                if (showing) {
                    Text(stringResource(Res.string.connect_link_show_hint), style = MaterialTheme.typography.bodyMedium)
                    Text(code, Modifier.fillMaxWidth(), fontSize = 32.sp, lineHeight = 44.sp, textAlign = TextAlign.Center, letterSpacing = 2.sp)
                    Text(
                        stringResource(Res.string.connect_pairing_waiting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(stringResource(Res.string.connect_link_enter_hint), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(
                        entered,
                        { entered = it.uppercase().take(9) },
                        singleLine = true,
                        enabled = submitted == null,
                        placeholder = { Text("ABCD-EFGH") },
                    )
                }
            }
        },
        confirmButton = {
            if (!showing && submitted == null) {
                Button(
                    onClick = { submitted = entered },
                    enabled = entered.count { it in 'A'..'Z' || it in '0'..'9' } == 8,
                ) { Text(stringResource(Res.string.connect_pair)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

@Composable
private fun RenameDialog(current: String, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.connect_name_label)) },
        text = { OutlinedTextField(text, { text = it.take(40) }, singleLine = true) },
        confirmButton = {
            Button(onClick = { onRename(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(Res.string.connect_rename)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

internal suspend fun errorText(e: ConnectException): String = when (e.reason) {
    ConnectException.Reason.Offline -> getString(Res.string.connect_error_offline)
    ConnectException.Reason.NotPaired -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.NothingToPlay -> getString(Res.string.connect_error_nothing)
    ConnectException.Reason.Refused -> getString(Res.string.connect_error_refused)
    ConnectException.Reason.Busy -> getString(Res.string.connect_error_busy)
    ConnectException.Reason.Failed -> getString(Res.string.error_generic, CONNECT_FAILED)
}

/** The code a technical Connect failure shows; the transport logs the detail where it failed. */
private const val CONNECT_FAILED = "E93001"

private const val SERVER_QUEUE_FAILED = "E93002"
private const val ROOM_FAILED = "E93003"
