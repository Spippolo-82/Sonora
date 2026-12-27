package io.ymusic.ui.cast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSlider
import io.sonora.ui.widgets.ToggleTile
import io.ymusic.ui.DesignColors
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cast_casting_to
import io.ymusic.ui.resources.cast_connecting
import io.ymusic.ui.resources.cast_group_of
import io.ymusic.ui.resources.cast_hint
import io.ymusic.ui.resources.cast_lost
import io.ymusic.ui.resources.cast_room
import io.ymusic.ui.resources.cast_rooms
import io.ymusic.ui.resources.cast_searching
import io.ymusic.ui.resources.cast_sonos
import io.ymusic.ui.resources.cast_stop
import io.ymusic.ui.resources.cast_taken_over
import io.ymusic.ui.resources.cast_unsupported
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.devices_cast
import okio.IOException
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Shows cast failures once, app-wide. */
@Composable
internal fun CastFailureReporter(coordinator: PlaybackCoordinator, showSnackbar: (String) -> Unit) {
    val cast = coordinator.cast ?: return
    LaunchedEffect(cast) {
        cast.failures.collect { e ->
            showSnackbar(
                when {
                    e is CastTakenOver -> getString(Res.string.cast_taken_over, e.device)
                    e is IOException -> getString(Res.string.cast_lost)
                    else -> errorText(e.errorCode() ?: "E96006").load()
                },
            )
        }
    }
}

/**
 * The cast part of the Devices sheet: the network's devices under their kinds, or the remote controls while casting,
 * with the rooms of a multi-room device.
 */
@Composable
internal fun CastPanel(coordinator: PlaybackCoordinator, cast: CastController) {
    val session by cast.session.collectAsStateWithLifecycle()
    val connecting by cast.connecting.collectAsStateWithLifecycle()
    val rooms by cast.rooms.collectAsStateWithLifecycle()
    val current = session
    val device = current?.device ?: connecting
    if (device == null) {
        DeviceList(cast)
        return
    }
    SheetSectionLabel(stringResource(if (device.kind == CastKind.Sonos) Res.string.cast_sonos else Res.string.devices_cast))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (current != null) {
            Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val playingOn = rooms.filter { it.joined }.takeIf { it.isNotEmpty() }?.joinToString(" + ") { it.name } ?: current.device.name
                Text(
                    stringResource(Res.string.cast_casting_to, playingOn),
                    style = MaterialTheme.typography.titleSmall,
                    color = DesignColors.Accent,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                RemoteControls(coordinator, cast)
            }
            if (rooms.isNotEmpty()) Rooms(cast, rooms)
        } else {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                PageLoadingIndicator(Modifier.size(24.dp))
                Text(stringResource(Res.string.cast_connecting), Modifier.padding(start = 16.dp))
            }
        }
        FilledTonalButton(onClick = { cast.stop() }, Modifier.padding(horizontal = 24.dp)) { Text(stringResource(Res.string.cast_stop)) }
    }
}

@Composable
private fun DeviceList(cast: CastController) {
    val devices by remember(cast) { cast.devices }.collectAsState(emptyList())
    val (sonos, others) = devices.partition { it.kind == CastKind.Sonos }
    if (sonos.isNotEmpty()) {
        SheetSectionLabel(stringResource(Res.string.cast_sonos))
        SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            sonos.forEach { device ->
                ListTile(
                    device.name,
                    supporting = if (device.rooms > 1) stringResource(Res.string.cast_group_of, device.rooms) else stringResource(Res.string.cast_room),
                    icon = Symbols.Outlined.Speaker,
                    trailing = { ListTileChevron() },
                ) { cast.start(device) }
            }
        }
    }
    SheetSectionLabel(stringResource(Res.string.devices_cast))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.cast_hint),
            Modifier.padding(horizontal = 28.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (devices.isEmpty()) {
                ListTile(
                    stringResource(Res.string.cast_searching),
                    lead = { Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator(Modifier.size(22.dp)) } },
                )
            }
            others.forEach { device ->
                ListTile(
                    device.name,
                    supporting = if (device.kind == CastKind.Chromecast) "Chromecast" else "DLNA / UPnP",
                    icon = if (device.kind == CastKind.Chromecast) Symbols.Outlined.Tv else Symbols.Outlined.Speaker,
                    trailing = { ListTileChevron() },
                ) { cast.start(device) }
            }
        }
    }
}

/** Each room with the switch that adds it to what plays and, while it plays, its own volume. The last room stays. */
@Composable
private fun Rooms(cast: CastController, rooms: List<CastRoom>) {
    val joined = rooms.count { it.joined }
    SheetSectionLabel(stringResource(Res.string.cast_rooms))
    SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        rooms.forEach { room ->
            key(room.id) {
                Column {
                    ToggleTile(
                        room.name,
                        checked = room.joined,
                        onCheckedChange = { cast.setRoomJoined(room.id, it) },
                        icon = Symbols.Outlined.Speaker,
                        enabled = !room.joined || joined > 1,
                    )
                    val level = room.volume
                    if (room.joined && level != null) {
                        var moving by remember { mutableStateOf<Float?>(null) }
                        Row(Modifier.padding(start = 72.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Symbols.AutoMirrored.Filled.VolumeUp, null, Modifier.size(20.dp), tint = DesignColors.InkMuted)
                            SonoraSlider(
                                value = moving ?: level,
                                onValueChange = { moving = it },
                                onValueChangeFinished = {
                                    moving?.let { cast.setRoomVolume(room.id, it) }
                                    moving = null
                                },
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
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
            SonoraSlider(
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
                    if (playing) Symbols.Default.Pause else Symbols.Default.PlayArrow,
                    stringResource(if (playing) Res.string.cd_pause else Res.string.cd_play),
                )
            }
        }
        s?.volume?.let { level ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Symbols.AutoMirrored.Filled.VolumeUp, null, tint = DesignColors.InkMuted)
                SonoraSlider(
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
