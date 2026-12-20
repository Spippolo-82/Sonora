package io.sonora.ui.nowplaying

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackState
import io.ymusic.player.Player
import io.ymusic.player.Progress
import io.ymusic.ui.LocalSeekStyle
import io.ymusic.ui.SeekStyle
import io.ymusic.ui.SliderA11y
import io.ymusic.ui.SlimSeekBar
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_behind_live
import io.ymusic.ui.resources.a11y_playback_position
import io.ymusic.ui.resources.a11y_x_of_y
import io.ymusic.ui.resources.badge_live
import io.ymusic.ui.skipSegmentFractions
import io.ymusic.ui.spokenDuration
import org.jetbrains.compose.resources.stringResource

/** The Material 3 Expressive seek bar in the theme's color; the m:ss / h:mm:ss labels underneath. */
@Composable
internal fun SeekBar(player: io.ymusic.player.Player, progressOf: () -> Progress) {
    val progress = progressOf()
    var scrubMs by remember { mutableStateOf<Long?>(null) }
    val labelProgress = scrubMs?.let { progress.copy(positionMs = it) } ?: progress
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 2.dp)) {
        SeekSlider(player, progress, trackColor = MaterialTheme.colorScheme.outlineVariant, onScrubMs = { scrubMs = it }, expressive = true)
        MediaLtr {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val timeStyle = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(labelProgress.progressLabel.orEmpty(), style = timeStyle, modifier = Modifier.a11ySilent())
                Spacer(Modifier.weight(1f))
                DurationLabel(player, progress, timeStyle)
            }
        }
    }
}

@Composable
internal fun DurationLabel(
    player: io.ymusic.player.Player,
    progress: Progress,
    style: TextStyle,
) {
    val item = player.queue.collectAsStateWithLifecycle().value.currentItem
    val text = if (progress.durationIsLive) {
        stringResource(Res.string.badge_live)
    } else {
        // Until the engine reports it, the source's own duration stands in.
        progress.durationLabel
            ?: item?.durationMs?.takeIf { it > 0L }?.let { Progress(durationMs = it).durationLabel }
            ?: item?.displayDuration
            ?: "--:--"
    }
    Text(
        text,
        style = if (progress.highlightDuration) style.copy(color = MaterialTheme.colorScheme.primary) else style,
        modifier = if (progress.durationIsLive && progress.seekable) {
            Modifier.clickable(role = Role.Button) { player.seekTo(progress.durationMs.coerceAtLeast(0L)) }
        } else {
            Modifier.a11ySilent()
        },
    )
}

/** The bare slider (3dp [trackColor] track, orange fill + thumb) — SeekBar's core, reused by the
 *  landscape video overlay. */
@Composable
internal fun SeekSlider(
    player: io.ymusic.player.Player,
    progress: Progress,
    trackColor: Color,
    bufferedColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
    onScrubMs: ((Long?) -> Unit)? = null,
    modifier: Modifier = Modifier,
    expressive: Boolean = false,
) {
    val status by player.status.collectAsStateWithLifecycle()
    val playing = (status.state as? PlaybackState.Prepared)?.let { it.playWhenReady && !it.buffering && !it.ended } == true
    val durationMs = progress.durationMs
    val skipSegments by player.skipSegments.collectAsStateWithLifecycle()
    val queue by player.queue.collectAsStateWithLifecycle()
    val streamed = queue.currentItem !is PlayableItem.LocalMedia
    val skipFractions = remember(skipSegments, durationMs) { skipSegmentFractions(skipSegments, durationMs) }
    val style = if (expressive) LocalSeekStyle.current else SeekStyle.Wavy
    val barLevels = if (style == SeekStyle.Bars) measuredLevels(queue.currentItem) else null
    MediaLtr {
        SlimSeekBar(
            fraction = if (durationMs > 0) progress.positionMs.toFloat() / durationMs else 0f,
            bufferedFraction = if (streamed && durationMs > 0) progress.bufferedPositionMs.toFloat() / durationMs else 0f,
            bufferedColor = bufferedColor,
            enabled = progress.seekable && durationMs > 0,
            onSeek = { f -> player.seekTo((f * durationMs).toLong()) },
            onScrub = { f -> onScrubMs?.invoke(if (f == null || durationMs <= 0) null else (f * durationMs).toLong()) },
            trackColor = trackColor,
            skipFractions = skipFractions,
            modifier = modifier.fillMaxWidth(),
            a11y = seekBarA11y(progress),
            expressive = expressive,
            playing = playing,
            barHeight = if (expressive) 28.dp else 20.dp,
            style = style,
            barSeed = queue.currentItem?.displayTitle.hashCode(),
            barLevels = barLevels,
        )
    }
}

/** The seek bar for screen readers: "Playback position, 1 minute 5 seconds of 3 minutes 45 seconds";
 *  the arrow keys step it 5 seconds. */
@Composable
fun seekBarA11y(progress: Progress): SliderA11y {
    val durationMs = progress.durationMs
    val value = when {
        progress.isLive && progress.atLiveHead() -> stringResource(Res.string.badge_live)
        progress.isLive -> stringResource(Res.string.a11y_behind_live, spokenDuration(durationMs - progress.positionMs))
        durationMs > 0 -> stringResource(Res.string.a11y_x_of_y, spokenDuration(progress.positionMs), spokenDuration(durationMs))
        else -> spokenDuration(progress.positionMs)
    }
    val keyStep = if (durationMs > 0) SEEK_KEY_STEP_MS.toFloat() / durationMs else 0f
    return SliderA11y(stringResource(Res.string.a11y_playback_position), value, keyStep)
}

private const val SEEK_KEY_STEP_MS = 5_000L

/** Media controls and the seek bar stay left-to-right in RTL locales: time runs left to right. */
@Composable
internal fun MediaLtr(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}
