package io.sonora.ui.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.HoldRatingStar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlayerActionButtons
import io.ymusic.ui.PlayerActionSlots
import io.ymusic.ui.SleepChoice
import io.ymusic.ui.SleepTimerButton
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_close
import io.ymusic.ui.resources.np_from_downloads
import io.ymusic.ui.resources.np_from_library
import io.ymusic.ui.resources.np_from_radio
import io.ymusic.ui.resources.np_playing_from
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The chevron that closes the player and, centered, where the queue plays from; [trailing] balances the chevron. */
@Composable
internal fun PlayerTopBar(
    coordinator: PlaybackCoordinator,
    onClose: () -> Unit,
    background: Color = MaterialTheme.colorScheme.surface,
    trailing: @Composable () -> Unit = {},
) {
    val queue by coordinator.player.queue.collectAsStateWithLifecycle()
    val labels by coordinator.queueLabels.collectAsStateWithLifecycle()
    val from = queue.queueId?.let { labels[it] } ?: queueSourceLabel(queue)
    Row(
        Modifier.fillMaxWidth().background(background).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIcon(Symbols.Default.KeyboardArrowDown, stringResource(Res.string.cd_close), hitSize = PlayerActionHit, onClick = onClose)
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (from != null) {
                Text(
                    stringResource(Res.string.np_playing_from).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(
                    from,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box(Modifier.widthIn(min = PlayerActionHit), contentAlignment = Alignment.Center) { trailing() }
    }
}

/** The queue's album when every song shares one, else what kind of queue it is; null when that says nothing. */
@Composable
private fun queueSourceLabel(queue: io.ymusic.player.QueueState): String? {
    fun shared(of: (PlayableItem.LocalMedia) -> String?): String? {
        val values = queue.items.map { (it as? PlayableItem.LocalMedia)?.let(of)?.takeIf { v -> v.isNotBlank() } }
        return values.firstOrNull()?.takeIf { first -> queue.items.size > 1 && values.all { it == first } }
    }
    shared { it.album }?.let { return it }
    shared { it.artist }?.let { return it }
    return when (queue.origin) {
        io.ymusic.player.QueueOrigin.Library -> stringResource(Res.string.np_from_library)
        io.ymusic.player.QueueOrigin.Radio -> stringResource(Res.string.np_from_radio)
        io.ymusic.player.QueueOrigin.Downloads -> stringResource(Res.string.np_from_downloads)
        else -> null
    }
}

internal val PlayerActionHit = 48.dp

/**
 * The thumb's row under the controls: the user's first buttons, then ⋮ holding the rest.
 * [marked] adds the heart and the stars where the title has none beside it; [onQueue] null leaves the queue out.
 */
@Composable
internal fun PlayerActionRow(coordinator: PlaybackCoordinator, marked: Boolean, onQueue: (() -> Unit)?) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 12.dp, bottom = 8.dp)) {
        val mark = if (marked) io.ymusic.ui.server.rememberPlayingMark(coordinator) else null
        val fixed = 1 + listOfNotNull(mark?.liked, mark?.rating).size
        val slots = ((maxWidth / (PlayerActionHit + 8.dp)).toInt() - fixed).coerceIn(0, PlayerActionSlots)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            mark?.let { io.ymusic.ui.server.FavoriteButton(it, hitSize = PlayerActionHit) }
            mark?.rating?.let { stars -> HoldRatingStar(stars, mark.rate, hitSize = PlayerActionHit) }
            PlayerActionButtons(coordinator, onQueue, slots) { overflow -> PlayerMoreMenu(coordinator, overflow) }
        }
    }
}

/** [SleepTimerButton] driving the player, remembering the last minutes chosen. It reads the remaining time itself:
 *  that ticks every second while a timer runs. */
@Composable
internal fun PlayerSleepTimerButton(
    coordinator: PlaybackCoordinator,
    offTint: Color = DesignColors.InkMuted,
    iconSize: Dp = 24.dp,
    hitSize: Dp = 40.dp,
) {
    val player = coordinator.player
    val sleepMs by player.sleepTimerMs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val sleepAfterCurrent by player.sleepAfterCurrent.collectAsStateWithLifecycle()
    val settings = coordinator.graph.settings
    val lastSleepMinutes by remember(settings) { settings.flow(AppSettings.sleepTimerMinutes) }.collectAsStateWithLifecycle()
    SleepTimerButton(
        sleepMs = sleepMs,
        afterCurrent = sleepAfterCurrent,
        lastMinutes = lastSleepMinutes,
        offTint = offTint,
        iconSize = iconSize,
        hitSize = hitSize,
    ) { choice -> applySleepChoice(coordinator, scope, choice) }
}

internal fun applySleepChoice(coordinator: PlaybackCoordinator, scope: CoroutineScope, choice: SleepChoice) {
    val player = coordinator.player
    when (choice) {
        is SleepChoice.Timer -> {
            player.setSleepTimer(choice.minutes * 60_000L)
            scope.launch { coordinator.graph.settings.put(AppSettings.sleepTimerMinutes, choice.minutes) }
        }
        SleepChoice.EndOfTrack -> player.setSleepAfterCurrent(true)
        SleepChoice.Off -> player.setSleepTimer(null)
    }
}
