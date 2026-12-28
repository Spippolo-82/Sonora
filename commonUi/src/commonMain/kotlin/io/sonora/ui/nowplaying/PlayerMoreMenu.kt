package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.sonora.ui.eq.eqModeLabel
import io.sonora.ui.eq.rememberEqPaused
import io.sonora.ui.widgets.ActionSheetHeader
import io.sonora.ui.widgets.ActionTile
import io.sonora.ui.widgets.ActionTiles
import io.sonora.ui.widgets.ActionTilesPerRow
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.EqualizerFxSheet
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.NowPlayingToggles
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaybackFxSheet
import io.ymusic.ui.PlayerOverflow
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.displayName
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberItemMark
import io.ymusic.ui.rememberTrackActions
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.auto_dj
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.cd_more
import io.ymusic.ui.resources.download_audio_track
import io.ymusic.ui.resources.download_quality
import io.ymusic.ui.resources.energy_saver_eq_paused
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.settings_section_playback
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.trimFloat
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private enum class MorePage { Main, Quality, AudioTrack }

/** One action of the ⋯ sheet, a tile among the first [ActionTilesPerRow] and a row after them. */
private class MoreAction(val painter: Painter, val label: String, val onClick: () -> Unit)

/**
 * The ⋯ of the player's rows: a sheet from the bottom headed by the song, its first actions as tonal tiles and the
 * rest as rows, then the playback settings with their values. Quality and audio track open as pages of the same
 * sheet, with a back arrow. Captions live on the video CC control; audio-only is a quality option.
 */
@Composable
internal fun PlayerMoreMenu(
    coordinator: PlaybackCoordinator,
    overflow: List<PlayerOverflow>,
    openState: MutableState<Boolean> = remember { mutableStateOf(false) },
    trigger: Boolean = true,
) {
    val player = coordinator.player
    var open by openState
    var page by remember { mutableStateOf(MorePage.Main) }
    var playbackOpen by remember { mutableStateOf(false) }
    var eqOpen by remember { mutableStateOf(false) }
    val current = player.queue.collectAsStateWithLifecycle().value.currentItem
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val shown = remember(overflow) { overflow.map { MenuEntry(it.label, Symbols.Outlined.MoreHoriz, it.onClick) } }
    val trackActions = rememberTrackActions(coordinator.graph, current, shown)
    HoldVideoOverlay(open || playbackOpen || eqOpen)

    if (trigger) ActionIcon(Symbols.Outlined.MoreHoriz, stringResource(Res.string.cd_more), hitSize = PlayerActionHit, onClick = { open = true })
    if (open) {
        val close = {
            open = false
            page = MorePage.Main
        }
        SonoraSheet(onDismiss = close) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp).navigationBarsPadding()) {
                when (page) {
                    MorePage.Main -> {
                        if (current != null) {
                            ActionSheetHeader(current.displayTitle, current.displaySubtitle, current.displayThumbnailUrl, showArt = true, mark = rememberItemMark(coordinator, current))
                        }
                        val all = overflow.map { MoreAction(it.painter, it.label, it.onClick) } +
                            trackActions.map { MoreAction(rememberVectorPainter(it.icon), it.label, it.onClick) }
                        MoreActions(all, close)
                        PlaybackOptions(
                            coordinator,
                            onPage = { page = it },
                            onSpeed = {
                                close()
                                playbackOpen = true
                            },
                            onEqualizer = {
                                close()
                                eqOpen = true
                            },
                        )
                    }
                    MorePage.Quality -> QualityPage(coordinator) { page = MorePage.Main }
                    MorePage.AudioTrack -> AudioTrackPage(coordinator) { page = MorePage.Main }
                }
            }
        }
    }
    if (playbackOpen) PlaybackFxSheet(player, onDismiss = { playbackOpen = false })
    if (eqOpen) EqualizerFxSheet(coordinator.graph, onDismiss = { eqOpen = false })
}

/** The first [ActionTilesPerRow] actions as tiles, the others as rows under them. */
@Composable
private fun MoreActions(all: List<MoreAction>, onDismiss: () -> Unit) {
    val tiles = all.take(ActionTilesPerRow)
    ActionTiles(tiles.map { ActionTile(it.painter, it.label, onClick = it.onClick) }, onDismiss)
    val rows = all.drop(ActionTilesPerRow)
    if (rows.isEmpty()) return
    SegmentedList(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        rows.forEach { action ->
            ListTile(
                action.label,
                lead = { Icon(action.painter, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                onClick = {
                    onDismiss()
                    action.onClick()
                },
            )
        }
    }
}

@Composable
private fun PlaybackOptions(coordinator: PlaybackCoordinator, onPage: (MorePage) -> Unit, onSpeed: () -> Unit, onEqualizer: () -> Unit) {
    val player = coordinator.player
    val config by player.config.collectAsStateWithLifecycle()
    val audioTracks by player.audioTracks.collectAsStateWithLifecycle()
    val autoDjAvailable by coordinator.autoDj.available.collectAsStateWithLifecycle()
    val autoDjOn by coordinator.autoDj.enabled.collectAsStateWithLifecycle()
    val quality = qualityChoices(player)
    val scope = rememberCoroutineScope()
    SheetSectionLabel(stringResource(Res.string.settings_section_playback))
    SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OptionRow(Symbols.Outlined.Speed, stringResource(Res.string.menu_speed_pitch), "${trimFloat(config.speed)}×", onClick = onSpeed)
        if (rememberEqPaused(coordinator.graph)) {
            OptionRow(
                Symbols.Outlined.Equalizer,
                stringResource(Res.string.sound_eq),
                stringResource(Res.string.energy_saver_eq_paused),
                valueColor = MaterialTheme.colorScheme.primary,
                onClick = onEqualizer,
            )
        } else {
            val preset = if (config.inAppAudioFx) eqModeLabel(coordinator.graph, config.eqBands) else null
            OptionRow(Symbols.Outlined.Equalizer, stringResource(Res.string.sound_eq), preset, onClick = onEqualizer)
        }
        quality?.let { choices ->
            OptionRow(Symbols.Outlined.HighQuality, stringResource(Res.string.download_quality), choices.label) { onPage(MorePage.Quality) }
        }
        if (audioTracks.tracks.size > 1) {
            val selected = audioTracks.tracks.firstOrNull { it.id == audioTracks.selectedId }?.displayName
            OptionRow(Symbols.Outlined.GraphicEq, stringResource(Res.string.download_audio_track), selected) { onPage(MorePage.AudioTrack) }
        }
        if (autoDjAvailable) {
            SwitchRow(rememberVectorPainter(Symbols.Outlined.Radio), stringResource(Res.string.auto_dj), autoDjOn) {
                scope.launch { coordinator.autoDj.setEnabled(!autoDjOn) }
            }
        }
        NowPlayingToggles(coordinator.graph) { slot, toggle ->
            SwitchRow(rememberVectorPainter(slot.icon), stringResource(slot.label), toggle.on, onToggle = toggle.onToggle)
        }
    }
}

@Composable
private fun QualityPage(coordinator: PlaybackCoordinator, onBack: () -> Unit) {
    val player = coordinator.player
    val choices = qualityChoices(player)
    SubPageHeader(stringResource(Res.string.download_quality), onBack)
    if (choices == null) return
    ChoiceRows(choices.options, choices.selectedId) {
        player.selectVideoQuality(it)
        onBack()
    }
}

@Composable
private fun AudioTrackPage(coordinator: PlaybackCoordinator, onBack: () -> Unit) {
    val player = coordinator.player
    val tracks by player.audioTracks.collectAsStateWithLifecycle()
    SubPageHeader(stringResource(Res.string.download_audio_track), onBack)
    ChoiceRows(tracks.tracks.map { it.id to it.displayName }, tracks.selectedId) {
        player.selectAudioTrack(it)
        onBack()
    }
}

/** The head of a page inside the ⋯ sheet: back to its first page, then the page's title. */
@Composable
private fun SubPageHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp).semantics { heading() },
        )
    }
}

@Composable
private fun OptionRow(icon: ImageVector, label: String, value: String?, valueColor: Color = Color.Unspecified, onClick: () -> Unit) {
    ListTile(
        label,
        supporting = value,
        supportingColor = valueColor,
        lead = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailing = { ListTileChevron() },
        onClick = onClick,
    )
}

@Composable
private fun SwitchRow(painter: Painter, label: String, checked: Boolean, onToggle: () -> Unit) {
    ListTile(
        label,
        lead = { Icon(painter, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch) { onToggle() },
        trailing = { CompactSwitch(checked) },
    )
}
