package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.AppSheet
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.EqualizerFxSheet
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.LocalYtPlaylistActions
import io.ymusic.ui.NowPlayingToggles
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaybackFxSheet
import io.ymusic.ui.PlayerOverflow
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.displayName
import io.ymusic.ui.eqPresetLabel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_dj
import io.ymusic.ui.resources.cd_more
import io.ymusic.ui.resources.download_audio_track
import io.ymusic.ui.resources.download_quality
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.settings_section_playback
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.trimFloat
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

internal fun Modifier.menuChoice(selected: Boolean) = semantics {
    this.selected = selected
    role = Role.RadioButton
}

internal fun selectedCheck(selected: Boolean): (@Composable () -> Unit)? = if (selected) {
    { Icon(Symbols.Default.Check, contentDescription = null, tint = DesignColors.Accent) }
} else {
    null
}

/** Material's menu-item width cap; fixed so labels wrap instead of setting the menu's width. */
private val MoreMenuWidth = 280.dp

@Composable
internal fun MoreMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = DesignSpacing.Space4), color = DesignColors.StackNear)
}

/**
 * The ⋮ at the end of [PlayerActionRow]: a sheet from the bottom headed by the song, its actions as tonal tiles
 * (add to playlist, radio, download, details), then the playback settings with their values and the queue's.
 * Captions live on the video CC control; audio-only is a quality option.
 */
@Composable
internal fun PlayerMoreMenu(coordinator: PlaybackCoordinator, overflow: List<PlayerOverflow>) {
    val player = coordinator.player
    val audioTracks by player.audioTracks.collectAsStateWithLifecycle()
    var open by remember { mutableStateOf(false) }
    var playbackOpen by remember { mutableStateOf(false) }
    var eqOpen by remember { mutableStateOf(false) }
    val current = player.queue.collectAsStateWithLifecycle().value.currentItem
    val video = current as? PlayableItem.YtMedia
    val ytPlaylists = LocalYtPlaylistActions.current
    val quality = qualityChoices(player)
    var qualityOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var tracksOpen by remember { mutableStateOf(false) }
    val config by player.config.collectAsStateWithLifecycle()
    val autoDjAvailable by coordinator.autoDj.available.collectAsStateWithLifecycle()
    val autoDjOn by coordinator.autoDj.enabled.collectAsStateWithLifecycle()
    HoldVideoOverlay(open || tracksOpen || playbackOpen || eqOpen || qualityOpen)

    ActionIcon(Symbols.Default.MoreVert, stringResource(Res.string.cd_more), hitSize = PlayerActionHit, onClick = { open = true })
    if (open) {
        AppSheet(title = null, onDismiss = { open = false }, buttons = null) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding()) {
                if (current != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))) {
                            ArtImage(current.displayThumbnailUrl, RoundedCornerShape(10.dp)) { ThumbPlaceholder(Symbols.Default.MusicNote, 24.dp) }
                        }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(current.displayTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            current.displaySubtitle?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                overflow.chunked(OverflowTilesPerRow).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { tile ->
                            OptionTileButton(tile, Modifier.weight(1f)) {
                                open = false
                                tile.onClick()
                            }
                        }
                        repeat(OverflowTilesPerRow - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                OptionsHeader(stringResource(Res.string.settings_section_playback))
                SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    OptionRow(Symbols.Outlined.Speed, stringResource(Res.string.menu_speed_pitch), "${trimFloat(config.speed)}×") {
                        open = false
                        playbackOpen = true
                    }
                    OptionRow(Symbols.Outlined.Equalizer, stringResource(Res.string.sound_eq), if (config.inAppAudioFx) stringResource(eqPresetLabel(config.eqBands)) else null) {
                        open = false
                        eqOpen = true
                    }
                    quality?.let { choices ->
                        Box {
                            OptionRow(Symbols.Outlined.HighQuality, stringResource(Res.string.download_quality), choices.label) { qualityOpen = true }
                            QualityMenu(qualityOpen, choices.options, choices.selectedId, onSelect = {
                                player.selectVideoQuality(it)
                                qualityOpen = false
                            }, onDismiss = { qualityOpen = false })
                        }
                    }
                    if (audioTracks.tracks.size > 1) {
                        Box {
                            OptionRow(
                                Symbols.Outlined.GraphicEq,
                                stringResource(Res.string.download_audio_track),
                                audioTracks.tracks.firstOrNull { it.id == audioTracks.selectedId }?.displayName,
                            ) { tracksOpen = true }
                            AppDropdownMenu(expanded = tracksOpen, onDismissRequest = { tracksOpen = false }, modifier = Modifier.width(MoreMenuWidth)) {
                                audioTracks.tracks.forEach { track ->
                                    val selected = track.id == audioTracks.selectedId
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                track.displayName,
                                                color = if (selected) DesignColors.Accent else DesignColors.Ink,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        trailingIcon = selectedCheck(selected),
                                        onClick = { player.selectAudioTrack(track.id); tracksOpen = false },
                                        modifier = Modifier.menuChoice(selected),
                                    )
                                }
                            }
                        }
                    }
                    if (autoDjAvailable) {
                        OptionSwitchRow(Symbols.Outlined.Radio, stringResource(Res.string.auto_dj), autoDjOn) {
                            scope.launch { coordinator.autoDj.setEnabled(!autoDjOn) }
                        }
                    }
                    NowPlayingToggles(coordinator.graph) { slot, toggle ->
                        OptionSwitchRow(slot.icon, stringResource(slot.label), toggle.on, onToggle = toggle.onToggle)
                    }
                }
            }
        }
    }
    if (playbackOpen) {
        PlaybackFxSheet(player, onDismiss = { playbackOpen = false })
    }
    if (eqOpen) {
        EqualizerFxSheet(coordinator.graph, onDismiss = { eqOpen = false })
    }
}

private const val OverflowTilesPerRow = 4

/** One of the sheet's song actions: its icon on a tonal tile, the label under it. */
@Composable
private fun OptionTileButton(tile: PlayerOverflow, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick)
            .background(MaterialTheme.colorScheme.secondaryContainer).padding(vertical = 14.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tile.painter, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        Text(
            tile.label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun OptionsHeader(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = DesignColors.Accent,
        modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
    )
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, value: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = DesignColors.InkMuted)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 16.dp))
        value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
        Icon(Symbols.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.padding(start = 4.dp).size(20.dp), tint = DesignColors.InkMuted)
    }
}

@Composable
private fun OptionSwitchRow(
    icon: ImageVector?,
    label: String,
    checked: Boolean,
    painter: androidx.compose.ui.graphics.painter.Painter? = null,
    onToggle: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch) { onToggle() }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            icon != null -> Icon(icon, null, Modifier.size(22.dp), tint = DesignColors.InkMuted)
            painter != null -> Icon(painter, null, Modifier.size(22.dp), tint = DesignColors.InkMuted)
        }
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 16.dp))
        CompactSwitch(checked)
    }
}
