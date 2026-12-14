package io.ymusic.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectFeature
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.resources.Res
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
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.error_generic
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val ROOM_FAILED = "E93003"

/** Group listening on the Connect page: open a room and share its code, or join one and play along with its host. */
@Composable
internal fun RoomsSection(graph: AppGraph) {
    val rooms = graph.playback.rooms
    val room by rooms.state.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var joining by remember { mutableStateOf(false) }

    suspend fun message(e: ConnectException): String =
        graph.core.features.get<ConnectFeature>()?.errorMessage(e) ?: getString(Res.string.error_generic, ROOM_FAILED)

    LaunchedEffect(rooms) {
        rooms.events.collect { event ->
            when (event) {
                RoomEvent.Closed -> snackbar(getString(Res.string.connect_room_closed))
                is RoomEvent.Failed -> snackbar(
                    (event.error as? ConnectException)?.let { message(it) } ?: getString(Res.string.error_generic, ROOM_FAILED),
                )
            }
        }
    }

    fun start(action: () -> Unit) {
        try {
            action()
        } catch (e: ConnectException) {
            scope.launch { snackbar(message(e)) }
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
