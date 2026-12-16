package io.sonora.ui.nowplaying

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.SaveQueueDialog
import io.ymusic.ui.ShowcaseFactsPill
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.label
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_clear
import io.ymusic.ui.resources.cd_fullscreen
import io.ymusic.ui.resources.cd_more
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.connect_this_device
import io.ymusic.ui.resources.dialog_save
import io.ymusic.ui.resources.queue_closed
import io.ymusic.ui.resources.side_panel_queue
import org.jetbrains.compose.resources.stringResource

/** The user's first [room] buttons placed in the row that apply to what is playing, then the queue. */
internal fun playerGroup(actions: PlayerActionModel, room: Int, onQueue: () -> Unit): List<Pair<PlayerAction, () -> Unit>> {
    val own = actions.available.filter { (action) ->
        action != PlayerAction.Devices && action != PlayerAction.Queue && action !in actions.inMenu
    }
    return own.take(room.coerceIn(0, GROUP_OWN_MAX)) + (PlayerAction.Queue to onQueue)
}

/** How many of the user's buttons fit beside the device button, ⋯ and the queue in [width]. */
internal fun playerGroupRoom(width: Dp, devices: Boolean): Int {
    val fixed = (if (devices) PlayerActionHit + 8.dp else 0.dp) + (PlayerActionHit + ButtonGroupDefaults.ConnectedSpaceBetween) * 2
    return ((width - fixed) / (PlayerActionHit + ButtonGroupDefaults.ConnectedSpaceBetween)).toInt().coerceIn(0, GROUP_OWN_MAX)
}

/** The output in use, as an icon opening the devices sheet; nothing where there is nothing to pick. */
@Composable
internal fun DeviceButton(coordinator: PlaybackCoordinator, actions: PlayerActionModel) {
    if (actions.available.none { it.first == PlayerAction.Devices }) return
    val session = coordinator.cast?.session?.collectAsStateWithLifecycle()?.value
    val label = session?.device?.name ?: stringResource(Res.string.connect_this_device)
    FilledTonalIconButton(
        onClick = { actions.open = PlayerAction.Devices },
        modifier = Modifier.size(PlayerActionHit),
        colors = tonalColors(active = session != null),
    ) {
        Icon(if (session != null) Symbols.Default.CastConnected else Symbols.Outlined.Devices, label, Modifier.size(22.dp))
    }
}

/** [group] as one connected row of icon buttons, ⋯ ([onMore]) before the queue, which is last and filled. */
@Composable
internal fun PlayerButtonGroup(
    coordinator: PlaybackCoordinator,
    actions: PlayerActionModel,
    group: List<Pair<PlayerAction, () -> Unit>>,
    onMore: () -> Unit,
) {
    val own = group.dropLast(1)
    val count = group.size + 1
    val leading = ButtonGroupDefaults.connectedLeadingButtonShapes().shape
    val middle = ButtonGroupDefaults.connectedMiddleButtonShapes().shape
    val trailing = ButtonGroupDefaults.connectedTrailingButtonShapes().shape
    fun shapeAt(index: Int) = when (index) {
        0 -> leading
        count - 1 -> trailing
        else -> middle
    }
    Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        own.forEachIndexed { index, (action, run) ->
            val label = stringResource(action.label)
            Box {
                val quick = actions.quickAdd.takeIf { action == PlayerAction.AddToPlaylist }
                if (quick != null) {
                    LongPressTonalButton(action.painter, label, shapeAt(index), onClick = run, onLongClick = quick)
                } else {
                    FilledTonalIconButton(onClick = run, shape = shapeAt(index), modifier = Modifier.size(PlayerActionHit), colors = tonalColors(actions.active(action))) {
                        Icon(action.painter(actions.casting), label, Modifier.size(22.dp))
                    }
                }
                if (action == PlayerAction.Quality) PlayerQualityMenu(coordinator, actions)
            }
        }
        FilledTonalIconButton(onClick = onMore, shape = shapeAt(count - 2), modifier = Modifier.size(PlayerActionHit)) {
            Icon(Symbols.Outlined.MoreHoriz, stringResource(Res.string.cd_more), Modifier.size(22.dp))
        }
        val (queue, openQueue) = group.last()
        FilledIconButton(onClick = openQueue, shape = shapeAt(count - 1), modifier = Modifier.size(PlayerActionHit)) {
            Icon(queue.painter, stringResource(queue.label), Modifier.size(22.dp))
        }
    }
}

@Composable
private fun tonalColors(active: Boolean) = if (active) {
    IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
} else {
    IconButtonDefaults.filledTonalIconButtonColors()
}

/** A tonal group button that also answers a long press, which Material's icon buttons do not. */
@Composable
private fun LongPressTonalButton(painter: Painter, label: String, shape: Shape, onClick: () -> Unit, onLongClick: () -> Unit) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.size(PlayerActionHit).clip(shape)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(painter, null, Modifier.size(22.dp)) }
    }
}

/** Year-free facts the player knows: where the song plays from and, for a file, its format. */
@Composable
internal fun NowPlayingFacts(coordinator: PlaybackCoordinator, current: PlayableItem?) {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val facts = when (current) {
        null -> emptyList()
        is PlayableItem.YtMedia -> listOf(ShowcaseFact("YouTube"))
        is PlayableItem.LocalMedia -> listOfNotNull(
            formatOf(current.uri)?.let(::ShowcaseFact),
            ShowcaseFact(sourceName(server, current) ?: stringResource(Res.string.connect_this_device)),
        )
        else -> emptyList()
    }
    ShowcaseFactsPill(facts, MaterialTheme.colorScheme.onSurface)
}

private fun sourceName(server: MusicServer?, item: PlayableItem.LocalMedia): String? =
    server?.takeIf { it.songIdOf(item.uri) != null }?.account?.let { it.name.ifBlank { it.kind.label } }

private fun formatOf(uri: String): String? =
    uri.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").uppercase().takeIf { it in AudioFormats }

private val AudioFormats = setOf("MP3", "FLAC", "M4A", "AAC", "OGG", "OPUS", "WAV", "ALAC", "AIFF", "WMA", "APE", "DSF")

@Composable
internal fun ShuffleToggle(holder: NowPlayingStateHolder, on: Boolean) {
    IconToggleButton(
        checked = on,
        onCheckedChange = holder::setShuffle,
        colors = IconButtonDefaults.iconToggleButtonColors(
            checkedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
            checkedContentColor = MaterialTheme.colorScheme.primary,
        ),
    ) {
        Icon(Symbols.Default.Shuffle, stringResource(Res.string.cd_shuffle))
    }
}

@Composable
internal fun RepeatToggle(holder: NowPlayingStateHolder, mode: LoopMode) {
    val on = mode != LoopMode.None
    IconButton(
        onClick = holder::cycleLoopMode,
        colors = if (on) {
            IconButtonDefaults.iconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                contentColor = MaterialTheme.colorScheme.primary,
            )
        } else {
            IconButtonDefaults.iconButtonColors()
        },
    ) {
        Icon(if (mode == LoopMode.One) Symbols.Default.RepeatOne else Symbols.Default.Repeat, stringResource(mode.label()))
    }
}

@Composable
internal fun FullscreenButton(onClick: () -> Unit) {
    ActionIcon(Symbols.Default.Fullscreen, stringResource(Res.string.cd_fullscreen), tint = Color(0xFFDCDCDC), onClick = onClick)
}

/** The queue, opened from its button, in a sheet over the player: Clear and Save at its foot. */
@Composable
internal fun QueueSheet(coordinator: PlaybackCoordinator, onDismiss: () -> Unit) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    var saving by remember { mutableStateOf(false) }
    if (saving) {
        SaveQueueDialog(coordinator, queue) {
            saving = false
            onDismiss()
        }
        return
    }
    val showUndo = LocalUndoSnackbar.current
    val closed = stringResource(Res.string.queue_closed)
    val canSave = coordinator.graph.mixedPlaylists != null && queue.items.isNotEmpty()
    SonoraSheet(
        onDismiss = onDismiss,
        title = stringResource(Res.string.side_panel_queue),
        icon = rememberVectorPainter(Symbols.AutoMirrored.Outlined.QueueMusic),
        actions = if (queue.items.isEmpty()) null else {
            {
                DialogSecondaryButton(stringResource(Res.string.cd_clear)) {
                    onDismiss()
                    showUndo(closed, coordinator.clearQueueUndoable())
                }
                DialogPrimaryButton(stringResource(Res.string.dialog_save), enabled = canSave) { saving = true }
            }
        },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
            QueuePane(coordinator, largeRows = false, focusCurrent = true)
        }
    }
}

private const val GROUP_OWN_MAX = 4
