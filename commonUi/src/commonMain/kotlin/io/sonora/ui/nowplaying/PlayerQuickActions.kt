package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.eq.eqModeLabel
import io.sonora.ui.eq.rememberEqPaused
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.EqualizerFxSheet
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.LocalDownloadLauncher
import io.ymusic.ui.LocalShareYoutube
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaybackFxSheet
import io.ymusic.ui.VideoDetailsDialog
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.energy_saver_eq_paused
import io.ymusic.ui.resources.menu_details_comments
import io.ymusic.ui.resources.menu_speed_pitch
import io.ymusic.ui.resources.sound_eq
import io.ymusic.ui.trimFloat
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Only for a downloadable item (a non-live YouTube video) where there is a download service. */
@Composable
internal fun DownloadAction(
    coordinator: PlaybackCoordinator,
    tint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val downloadLauncher = LocalDownloadLauncher.current ?: return
    val downloadable = coordinator.downloadable(queue.currentItem) ?: return
    ActionIcon(
        Symbols.Outlined.FileDownload,
        stringResource(Res.string.cd_download),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = tint,
        onClick = { downloadLauncher.launch(downloadable) },
    )
}

/** Opens the current YouTube video's details and comments, as the ⋮ menu does; hidden for any other item. */
@Composable
internal fun VideoDetailsAction(coordinator: PlaybackCoordinator, current: PlayableItem?, tint: Color, iconSize: Dp, hitSize: Dp) {
    val video = current as? PlayableItem.YtMedia ?: return
    var detailsOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(detailsOpen)
    ActionIcon(
        Symbols.Outlined.Info,
        stringResource(Res.string.menu_details_comments),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = tint,
        onClick = { detailsOpen = true },
    )
    if (detailsOpen) VideoDetails(coordinator, video.videoId) { detailsOpen = false }
}

/** Opens the speed and pitch sheet, as the ⋮ menu does; a speed other than 1× shows beside it. */
@Composable
internal fun SpeedAction(player: io.ymusic.player.Player, tint: Color, iconSize: Dp, hitSize: Dp, scale: Float) {
    var speedOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(speedOpen)
    val speed = player.config.collectAsStateWithLifecycle().value.speed
    val speedValue = if (speed != 1f) "${trimFloat(speed)}×" else null
    ActionIcon(
        Symbols.Outlined.Speed,
        listOfNotNull(stringResource(Res.string.menu_speed_pitch), speedValue).joinToString(", "),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = tint,
        onClick = { speedOpen = true },
    )
    speedValue?.let {
        Text(
            it,
            style = TextStyle(fontSize = 10.sp * scale, fontWeight = FontWeight.Bold, color = tint),
            modifier = Modifier.a11ySilent().padding(end = DesignSpacing.Space4 * scale),
        )
    }
    if (speedOpen) PlaybackFxSheet(player, onDismiss = { speedOpen = false })
}

/** Opens the equalizer sheet, as the ⋮ menu does. */
@Composable
internal fun EqualizerAction(coordinator: PlaybackCoordinator, tint: Color, iconSize: Dp, hitSize: Dp) {
    var eqOpen by remember { mutableStateOf(false) }
    HoldVideoOverlay(eqOpen)
    val config by coordinator.player.config.collectAsStateWithLifecycle()
    val preset = when {
        rememberEqPaused(coordinator.graph) -> stringResource(Res.string.energy_saver_eq_paused)
        config.inAppAudioFx -> eqModeLabel(coordinator.graph, config.eqBands)
        else -> null
    }
    ActionIcon(
        Symbols.Outlined.Equalizer,
        listOfNotNull(stringResource(Res.string.sound_eq), preset).joinToString(", "),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = tint,
        onClick = { eqOpen = true },
    )
    if (eqOpen) EqualizerFxSheet(coordinator.graph, onDismiss = { eqOpen = false })
}

/** Shares the current video's link, as the ⋮ menu does; hidden for an item with no video id. */
@Composable
internal fun ShareAction(current: PlayableItem?, tint: Color, iconSize: Dp, hitSize: Dp) {
    val shareYoutube = LocalShareYoutube.current ?: return
    val videoId = current?.videoId ?: return
    ActionIcon(
        Symbols.Outlined.Share,
        stringResource(Res.string.cd_share),
        iconSize = iconSize,
        hitSize = hitSize,
        tint = tint,
        onClick = { shareYoutube(YtFeedItem.KIND_VIDEO, videoId) },
    )
}

@Composable
internal fun VideoDetails(coordinator: PlaybackCoordinator, videoId: String, onDismiss: () -> Unit) {
    val openChannel = LocalOpenChannel.current
    VideoDetailsDialog(
        coordinator.graph,
        videoId,
        onOpenChannel = { url, title -> onDismiss(); openChannel(url, title) },
        onDismiss = onDismiss,
    )
}
