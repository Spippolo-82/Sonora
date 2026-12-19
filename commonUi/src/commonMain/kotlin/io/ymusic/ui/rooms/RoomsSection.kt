package io.ymusic.ui.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.SheetSectionLabel
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.connect_room_close
import io.ymusic.ui.resources.connect_room_closed
import io.ymusic.ui.resources.connect_room_code
import io.ymusic.ui.resources.connect_room_hosting_hint
import io.ymusic.ui.resources.connect_room_join
import io.ymusic.ui.resources.connect_room_join_button
import io.ymusic.ui.resources.connect_room_join_hint
import io.ymusic.ui.resources.connect_room_join_short_hint
import io.ymusic.ui.resources.connect_room_leave
import io.ymusic.ui.resources.connect_room_listening_with
import io.ymusic.ui.resources.connect_room_members
import io.ymusic.ui.resources.connect_room_nobody
import io.ymusic.ui.resources.connect_room_start
import io.ymusic.ui.resources.connect_room_start_hint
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

    SheetSectionLabel(stringResource(Res.string.connect_rooms))
    val current = room
    SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        if (current == null) {
            ListTile(
                stringResource(Res.string.connect_room_start),
                supporting = stringResource(Res.string.connect_room_start_hint),
                icon = Symbols.Outlined.Groups,
                trailing = { ListTileChevron() },
                onClick = { start { rooms.host() } },
            )
            ListTile(
                stringResource(Res.string.connect_room_join),
                supporting = stringResource(Res.string.connect_room_join_short_hint),
                icon = Symbols.AutoMirrored.Outlined.Login,
                trailing = { ListTileChevron() },
                onClick = { joining = true },
            )
        } else {
            ListTile(
                when {
                    current.hosting -> stringResource(Res.string.connect_room_code, current.code)
                    else -> current.hostName?.let { stringResource(Res.string.connect_room_listening_with, it) } ?: stringResource(Res.string.connect_room_waiting_host)
                },
                supporting = if (current.hosting) stringResource(Res.string.connect_room_hosting_hint) else null,
                icon = Symbols.Outlined.Groups,
            )
            ListTile(
                if (current.members.isEmpty()) stringResource(Res.string.connect_room_nobody) else stringResource(Res.string.connect_room_members, current.members.joinToString(", ")),
                supporting = current.unavailable?.let { stringResource(Res.string.connect_room_unavailable, it) },
                icon = Symbols.Outlined.Headphones,
            )
            ListTile(
                stringResource(if (current.hosting) Res.string.connect_room_close else Res.string.connect_room_leave),
                icon = Symbols.AutoMirrored.Outlined.Logout,
                onClick = { rooms.leave() },
            )
        }
    }
    if (current == null) {
        Text(
            stringResource(Res.string.connect_rooms_hint),
            Modifier.padding(start = 28.dp, end = 28.dp, top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
        dismissButton = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss) },
    )
}
