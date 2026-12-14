package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.player.Player
import io.ymusic.player.Progress
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.VideoRotation
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_exit_fullscreen
import io.ymusic.ui.resources.cd_fullscreen
import io.ymusic.ui.resources.cd_hide_queue
import io.ymusic.ui.resources.cd_screen_rotation
import io.ymusic.ui.resources.cd_show_queue
import io.ymusic.ui.resources.rotation_free
import io.ymusic.ui.resources.rotation_lock_landscape
import io.ymusic.ui.resources.rotation_lock_portrait
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QueueToggle(shown: Boolean, iconSize: Dp, hitSize: Dp, onClick: () -> Unit) {
    ActionIcon(
        Symbols.AutoMirrored.Outlined.QueueMusic,
        stringResource(if (shown) Res.string.cd_hide_queue else Res.string.cd_show_queue),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = if (shown) DesignColors.Accent else OverlayInk,
        onClick = onClick,
    )
}

@Composable
internal fun FullscreenToggle(fullscreen: Boolean, iconSize: Dp, hitSize: Dp, onClick: () -> Unit) {
    ActionIcon(
        if (fullscreen) Symbols.Default.FullscreenExit else Symbols.Default.Fullscreen,
        stringResource(if (fullscreen) Res.string.cd_exit_fullscreen else Res.string.cd_fullscreen),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = OverlayInk,
        onClick = onClick,
    )
}

/** Opens a menu holding the video in landscape or portrait, or letting it rotate freely; its glyph shows the mode. */
@Composable
internal fun RotationMenuButton(rotation: VideoRotation, onSelect: (VideoRotation) -> Unit, iconSize: Dp, hitSize: Dp) {
    var menuOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(menuOpen)
    Box {
        ActionIcon(
            rotation.icon,
            "${stringResource(Res.string.cd_screen_rotation)}, ${stringResource(rotation.label)}",
            iconSize = iconSize,
            hitSize = hitSize,
            tint = OverlayInk,
            onClick = { menuOpen = true },
        )
        AppDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            listOf(VideoRotation.Landscape, VideoRotation.Portrait, VideoRotation.Free).forEach { option ->
                val selected = option == rotation
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(option.label),
                            color = if (selected) DesignColors.Accent else DesignColors.Ink,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    leadingIcon = { Icon(option.icon, contentDescription = null, Modifier.size(20.dp), tint = DesignColors.InkMuted) },
                    trailingIcon = selectedCheck(selected),
                    onClick = {
                        onSelect(option)
                        menuOpen = false
                    },
                    modifier = Modifier.menuChoice(selected),
                )
            }
        }
    }
}

private val VideoRotation.icon: ImageVector
    get() = when (this) {
        VideoRotation.Free -> Symbols.Default.ScreenRotation
        VideoRotation.Landscape -> Symbols.Default.StayCurrentLandscape
        VideoRotation.Portrait -> Symbols.Default.StayCurrentPortrait
    }

private val VideoRotation.label: StringResource
    get() = when (this) {
        VideoRotation.Free -> Res.string.rotation_free
        VideoRotation.Landscape -> Res.string.rotation_lock_landscape
        VideoRotation.Portrait -> Res.string.rotation_lock_portrait
    }

/** Glyphs and labels over the video. */
internal val OverlayInk = Color(0xFFEEEEEE)

/** "position / duration" over the video; [scrubMs] stands in for the position while the seek bar is dragged. Both are
 *  read here, the leaf: they change several times a second. */
@Composable
internal fun OverlayTimeLabel(
    player: io.ymusic.player.Player,
    progress: () -> Progress,
    scrubMs: () -> Long?,
    modifier: Modifier = Modifier,
) {
    val scale = LocalVideoOverlayScale.current
    val current = progress()
    val labelProgress = scrubMs()?.let { current.copy(positionMs = it) } ?: current
    val overlayStyle = TextStyle(fontSize = 10.sp * scale, fontWeight = FontWeight.Bold, color = OverlayInk)
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        labelProgress.progressLabel?.let {
            Text(it, style = overlayStyle, maxLines = 1, modifier = Modifier.a11ySilent())
            Text(" / ", style = overlayStyle, maxLines = 1, modifier = Modifier.a11ySilent())
        }
        DurationLabel(player, current, overlayStyle)
    }
}

@Composable
internal fun OverlaySeekSlider(
    player: io.ymusic.player.Player,
    progress: () -> Progress,
    onScrubMs: (Long?) -> Unit,
    modifier: Modifier = Modifier,
) {
    SeekSlider(
        player,
        progress(),
        trackColor = Color.White.copy(alpha = 0.32f),
        bufferedColor = Color.White.copy(alpha = 0.55f),
        onScrubMs = onScrubMs,
        modifier = modifier.then(LocalOverlaySeekFocus.current?.let { Modifier.focusRequester(it) } ?: Modifier),
    )
}
