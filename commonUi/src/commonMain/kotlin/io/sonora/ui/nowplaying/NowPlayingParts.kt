package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.spi.server.MusicServer
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.ShowcaseFactsPill
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.label
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_fullscreen
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.connect_this_device
import org.jetbrains.compose.resources.stringResource

/** The buttons beside the device: the user's first ones, a video's quality always among them (audio only too), the queue last. */
@Composable
internal fun playerGroup(actions: PlayerActionModel, video: Boolean, onQueue: () -> Unit): List<Pair<PlayerAction, () -> Unit>> {
    val own = actions.available.filter { it.first != PlayerAction.Devices && it.first != PlayerAction.Queue && it.first != PlayerAction.Quality }
    val quality = if (video && actions.quality != null) PlayerAction.Quality to { actions.open = PlayerAction.Quality } else null
    val room = GROUP_MAX - 1 - (if (quality != null) 1 else 0)
    return listOfNotNull(quality) + own.take(room) + (PlayerAction.Queue to onQueue)
}

/** The output in use, opening the devices sheet; empty room where there is nothing to pick. */
@Composable
internal fun DevicePill(coordinator: PlaybackCoordinator, actions: PlayerActionModel, modifier: Modifier) {
    if (actions.available.none { it.first == PlayerAction.Devices }) {
        Spacer(modifier)
        return
    }
    val session = coordinator.cast?.session?.collectAsStateWithLifecycle()?.value
    FilledTonalButton(onClick = { actions.open = PlayerAction.Devices }, modifier = modifier.height(PlayerActionHit)) {
        Icon(
            if (session != null) Symbols.Default.CastConnected else Symbols.Outlined.Devices,
            null,
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            session?.device?.name ?: stringResource(Res.string.connect_this_device),
            modifier = Modifier.padding(start = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [group] as one connected row of icon buttons; the queue, last, filled. */
@Composable
internal fun PlayerButtonGroup(coordinator: PlaybackCoordinator, actions: PlayerActionModel, group: List<Pair<PlayerAction, () -> Unit>>) {
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        group.forEachIndexed { index, (action, run) ->
            val shape = when {
                group.size == 1 -> CircleShape
                index == 0 -> RoundedCornerShape(CornerSize(50), CornerSize(8.dp), CornerSize(8.dp), CornerSize(50))
                index == group.lastIndex -> RoundedCornerShape(CornerSize(8.dp), CornerSize(50), CornerSize(50), CornerSize(8.dp))
                else -> RoundedCornerShape(8.dp)
            }
            val label = stringResource(action.label)
            Box {
                if (action == PlayerAction.Queue) {
                    FilledIconButton(onClick = run, shape = shape, modifier = Modifier.size(PlayerActionHit)) {
                        Icon(action.painter, label, Modifier.size(22.dp))
                    }
                } else {
                    val active = actions.active(action)
                    FilledTonalIconButton(
                        onClick = run,
                        shape = shape,
                        modifier = Modifier.size(PlayerActionHit),
                        colors = if (active) {
                            IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        } else {
                            IconButtonDefaults.filledTonalIconButtonColors()
                        },
                    ) {
                        Icon(action.painter(actions.casting), label, Modifier.size(22.dp))
                    }
                }
                if (action == PlayerAction.Quality) PlayerQualityMenu(coordinator, actions)
            }
        }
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

/** The queue, opened from its button, in a sheet over the player. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QueueSheet(coordinator: PlaybackCoordinator, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.9f)) {
            QueuePane(coordinator, largeRows = false, focusCurrent = true)
        }
    }
}

private const val GROUP_MAX = 4
