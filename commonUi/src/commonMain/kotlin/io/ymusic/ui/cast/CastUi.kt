package io.ymusic.ui.cast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.errorText
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cast_casting_to
import io.ymusic.ui.resources.cast_connecting
import io.ymusic.ui.resources.cast_hint
import io.ymusic.ui.resources.cast_lost
import io.ymusic.ui.resources.cast_pick
import io.ymusic.ui.resources.cast_searching
import io.ymusic.ui.resources.cast_stop
import io.ymusic.ui.resources.cast_title
import io.ymusic.ui.resources.cast_unsupported
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Opens the device picker, or the remote controls while casting; hidden where the platform cannot cast. */
@Composable
internal fun CastButton(
    coordinator: PlaybackCoordinator,
    offTint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val cast = coordinator.cast ?: return
    val session by cast.session.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    ActionIcon(
        if (session != null) Icons.Default.CastConnected else Icons.Default.Cast,
        stringResource(Res.string.cast_title),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (session != null) DesignColors.Accent else offTint,
        onClick = { open = true },
    )
    if (open) CastDialog(coordinator, cast) { open = false }
}

/** Shows cast failures once, app-wide. */
@Composable
internal fun CastFailureReporter(coordinator: PlaybackCoordinator, showSnackbar: (String) -> Unit) {
    val cast = coordinator.cast ?: return
    LaunchedEffect(cast) {
        cast.failures.collect { e ->
            showSnackbar(
                when {
                    e is IOException -> getString(Res.string.cast_lost)
                    else -> errorText(e.errorCode() ?: "E96006").load()
                },
            )
        }
    }
}

@Composable
private fun CastDialog(coordinator: PlaybackCoordinator, cast: CastController, onDismiss: () -> Unit) {
    val session by cast.session.collectAsStateWithLifecycle()
    val connecting by cast.connecting.collectAsStateWithLifecycle()
    val current = session
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    current != null -> stringResource(Res.string.cast_casting_to, current.device.name)
                    else -> stringResource(Res.string.cast_pick)
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            when {
                current != null -> RemoteControls(coordinator, cast)
                connecting != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                    Text(stringResource(Res.string.cast_connecting), Modifier.padding(start = 16.dp))
                }
                else -> DeviceList(cast)
            }
        },
        confirmButton = {
            if (current != null || connecting != null) {
                TextButton(onClick = { cast.stop() }) { Text(stringResource(Res.string.cast_stop)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cd_close)) } },
    )
}

@Composable
private fun DeviceList(cast: CastController) {
    val devices by remember(cast) { cast.devices }.collectAsState(emptyList())
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.cast_hint), style = MaterialTheme.typography.bodySmall, color = DesignColors.InkMuted)
        if (devices.isEmpty()) {
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(Res.string.cast_searching), Modifier.padding(start = 16.dp))
            }
        }
        LazyColumn(Modifier.heightIn(max = 320.dp)) {
            items(devices, key = { it.id }) { device ->
                Row(
                    Modifier.fillMaxWidth().clickable { cast.start(device) }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(if (device.kind == CastKind.Chromecast) Icons.Outlined.Tv else Icons.Outlined.Speaker, null)
                    Column(Modifier.padding(start = 16.dp)) {
                        Text(device.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (device.kind == CastKind.Chromecast) "Chromecast" else "DLNA / UPnP",
                            style = MaterialTheme.typography.bodySmall,
                            color = DesignColors.InkMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteControls(coordinator: PlaybackCoordinator, cast: CastController) {
    val status by cast.status.collectAsStateWithLifecycle()
    val unsupported by cast.unsupported.collectAsStateWithLifecycle()
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    var seeking by remember { mutableStateOf<Float?>(null) }
    var volume by remember { mutableStateOf<Float?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        queue.currentItem?.let { Text(it.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall) }
        if (unsupported) {
            Text(stringResource(Res.string.cast_unsupported), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        val s = status
        if (s != null && s.durationMs > 0) {
            Slider(
                value = seeking ?: (s.positionMs.toFloat() / s.durationMs).coerceIn(0f, 1f),
                onValueChange = { seeking = it },
                onValueChangeFinished = {
                    seeking?.let { cast.seek((it * s.durationMs).toLong()) }
                    seeking = null
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clock(seeking?.let { (it * s.durationMs).toLong() } ?: s.positionMs), style = MaterialTheme.typography.bodySmall)
                Text(clock(s.durationMs), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            val playing = s?.state == CastState.Playing || s?.state == CastState.Buffering
            FilledIconButton(onClick = { cast.togglePlay() }) {
                Icon(
                    if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    stringResource(if (playing) Res.string.cd_pause else Res.string.cd_play),
                )
            }
        }
        s?.volume?.let { level ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = DesignColors.InkMuted)
                Slider(
                    value = volume ?: level,
                    onValueChange = { volume = it },
                    onValueChangeFinished = {
                        volume?.let(cast::setVolume)
                        volume = null
                    },
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

private fun clock(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s / 60 % 60).toString().padStart(if (h > 0) 2 else 1, '0')
    val sec = (s % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:$m:$sec" else "$m:$sec"
}
