package io.sonora.feature.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.HandoffIcons
import io.sonora.core.design.HandoffTiles
import io.sonora.core.design.LocalSonoraWidgets
import io.sonora.core.spi.ConnectException
import io.sonora.core.spi.ConnectPeer
import io.sonora.feature.connect.resources.Res
import io.sonora.feature.connect.resources.cd_next
import io.sonora.feature.connect.resources.cd_pause
import io.sonora.feature.connect.resources.cd_play
import io.sonora.feature.connect.resources.cd_previous
import io.sonora.feature.connect.resources.connect_forget
import io.sonora.feature.connect.resources.connect_idle
import io.sonora.feature.connect.resources.connect_offline
import io.sonora.feature.connect.resources.connect_send
import io.sonora.feature.connect.resources.connect_take
import io.sonora.feature.connect.resources.connect_via_internet
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val PLAYBACK_POLL_MS = 3_000L

/** The relay counts messages, so a device over the internet is asked far less often. */
private const val REMOTE_PLAYBACK_POLL_MS = 60_000L

internal val DeviceHandoff: HandoffIcons get() = HandoffIcons(PhoneIcon, SpeakerIcon, ChevronRightIcon)

/** Listen there and listen here, labelled for a linked device. */
@Composable
internal fun ListenButtons(onSend: (() -> Unit)?, onTake: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) =
    HandoffTiles(
        DeviceHandoff,
        sendLabel = stringResource(Res.string.connect_send),
        takeLabel = stringResource(Res.string.connect_take),
        onSend = onSend,
        onTake = onTake,
        modifier = modifier,
        enabled = enabled,
    )

/** A linked device: what it plays, its controls, and moving the music there or here. */
@Composable
internal fun PairedPeerCard(connect: DeviceConnect, peer: ConnectPeer, act: (suspend () -> Unit) -> Unit) {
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
                else -> NowPlayingRow(now, control = { action -> then { connect.control(peer.id, action) } })
            }
            if (reachable) {
                ListenButtons(
                    onSend = { then { connect.sendTo(peer.id) } },
                    onTake = if (now != null) ({ then { connect.takeFrom(peer.id) } }) else null,
                    modifier = Modifier.align(Alignment.End),
                )
            }
        }
    }
}

@Composable
private fun NowPlayingRow(now: RemotePlayback, control: (RemoteControl) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LocalSonoraWidgets.current.Artwork(now.thumbnailUrl, RoundedCornerShape(10.dp), Modifier.size(48.dp)) {
            Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
            Icon(MusicNoteIcon, null, Modifier.size(20.dp).align(Alignment.Center), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(now.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            now.subtitle?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            }
        }
        IconButton(onClick = { control(RemoteControl.Previous) }) {
            Icon(SkipPreviousIcon, stringResource(Res.string.cd_previous))
        }
        IconButton(onClick = { control(RemoteControl.Toggle) }) {
            if (now.playing) {
                Icon(PauseIcon, stringResource(Res.string.cd_pause))
            } else {
                Icon(PlayIcon, stringResource(Res.string.cd_play))
            }
        }
        IconButton(onClick = { control(RemoteControl.Next) }) {
            Icon(SkipNextIcon, stringResource(Res.string.cd_next))
        }
    }
}
