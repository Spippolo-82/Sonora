package io.sonora.ui.nowplaying

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.a11yActionLabel
import io.ymusic.ui.expressivePressShape
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_forward10
import io.ymusic.ui.resources.cd_next
import io.ymusic.ui.resources.cd_pause
import io.ymusic.ui.resources.cd_play
import io.ymusic.ui.resources.cd_previous
import io.ymusic.ui.resources.cd_rewind10
import io.ymusic.ui.resources.np_stop_after_off
import io.ymusic.ui.resources.sleep_pausing_after_track
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** rewind · prev · [play] · next · forward, in the theme's color: a filled play button, tonal skip buttons.
 *  The video overlay passes white glyphs on a translucent play circle and no skip containers. */
@Composable
internal fun TransportRow(
    holder: NowPlayingStateHolder,
    playing: Boolean,
    iconTint: Color = DesignColors.Accent,
    playBackground: Color = DesignColors.Accent,
    playForeground: Color = DesignColors.OnAccent,
    skipContainer: Color? = MaterialTheme.colorScheme.secondaryContainer,
    playSize: Dp = 64.dp,
    scale: Float = 1f,
    /** Take the places of rewind and fast-forward, as shuffle and repeat do. */
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        MediaLtr { TransportButtons(holder, playing, iconTint, playBackground, playForeground, skipContainer, playSize, scale, leading, trailing) }
    }
}

/** [this] at an even pixel count, so nested centred boxes split their difference exactly — an odd
 *  difference rounds half a pixel down at every level. */
@Composable
private fun Dp.evenPx(): Dp {
    val density = LocalDensity.current.density
    return ((value * density / 2).roundToInt() * 2 / density).dp
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TransportButtons(
    holder: NowPlayingStateHolder,
    playing: Boolean,
    iconTint: Color,
    playBackground: Color,
    playForeground: Color,
    skipContainer: Color?,
    playSize: Dp,
    scale: Float,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
) {
    val iconSize = (24.dp * scale).evenPx()
    val hitSize = (40.dp * scale).evenPx()
    val skipHit = if (skipContainer != null) (52.dp * scale).evenPx() else hitSize
    val circle = playSize.evenPx()
    Row(
        // SpaceEvenly inside a capped width: the gaps grow with the window (≈ the mockup's 26dp
        // at phone width) up to the cap, instead of a fixed cluster.
        Modifier
            .widthIn(max = 480.dp * scale)
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke() ?: ActionIcon(
            Symbols.Default.FastRewind,
            stringResource(Res.string.cd_rewind10),
            iconSize = iconSize,
            hitSize = hitSize,
            tint = iconTint,
            onClick = holder::rewind,
        )
        GroupedSkip(Symbols.Default.SkipPrevious, stringResource(Res.string.cd_previous), skipContainer, iconSize, skipHit, 16.dp * scale, iconTint) { holder.skipPrevious() }
        // Material 3 Expressive: round while paused, a rounded square while playing, morphing on a spring.
        val playInteraction = remember { MutableInteractionSource() }
        val playPressed by playInteraction.collectIsPressedAsState()
        val stopAfter by holder.stopAfterCurrent.collectAsStateWithLifecycle()
        val snackbar = LocalSnackbar.current
        val haptic = LocalHapticFeedback.current
        val stopAfterOn = stringResource(Res.string.sleep_pausing_after_track)
        val stopAfterOff = stringResource(Res.string.np_stop_after_off)
        val ringSpring by animateDpAsState(if (stopAfter) 4.dp else 0.dp, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stopAfterRing")
        // The spring overshoots below zero on the way out; padding and border reject negative widths.
        val ring = ringSpring.coerceAtLeast(0.dp)
        val corner by animateFloatAsState(if (playing || playPressed) 24f else 50f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "playShape")
        val playWidth by animateDpAsState(if (playPressed) circle * GroupPressGrowth else circle, MaterialTheme.motionScheme.fastSpatialSpec(), label = "playWidth")
        Box(
            Modifier.size(playWidth, circle)
                .border(ring, playBackground.copy(alpha = 0.35f), RoundedCornerShape(CornerSize(corner)))
                .padding(ring)
                .clip(RoundedCornerShape(CornerSize(corner))).background(playBackground)
                .then(LocalOverlayEntryFocus.current?.let { Modifier.focusRequester(it) } ?: Modifier)
                .combinedClickable(
                    interactionSource = playInteraction,
                    indication = ripple(),
                    role = Role.Button,
                    onLongClickLabel = stopAfterOn,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        holder.setStopAfterCurrent(!stopAfter)
                        snackbar(if (stopAfter) stopAfterOff else stopAfterOn)
                    },
                ) { holder.togglePlay() }
                .a11yActionLabel(stringResource(if (playing) Res.string.cd_pause else Res.string.cd_play)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Symbols.Default.Pause else Symbols.Default.PlayArrow,
                null,
                Modifier.size((26.dp * scale).evenPx()),
                tint = playForeground,
            )
        }
        GroupedSkip(Symbols.Default.SkipNext, stringResource(Res.string.cd_next), skipContainer, iconSize, skipHit, 16.dp * scale, iconTint) { holder.skipNext() }
        trailing?.invoke() ?: ActionIcon(
            Symbols.Default.FastForward,
            stringResource(Res.string.cd_forward10),
            iconSize = iconSize,
            hitSize = hitSize,
            tint = iconTint,
            onClick = holder::forward,
        )
    }
}

/** How much a pressed control of the transport group widens, as M3 Expressive's button groups do. */
private const val GroupPressGrowth = 1.18f

/** Previous / next: a tonal tile in [container] that widens and squares off while pressed; a plain icon when null. */
@Composable
private fun GroupedSkip(
    icon: ImageVector,
    label: String,
    container: Color?,
    iconSize: Dp,
    size: Dp,
    corner: Dp,
    tint: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val width by animateDpAsState(if (pressed && container != null) size * GroupPressGrowth else size, MaterialTheme.motionScheme.fastSpatialSpec(), label = "skipWidth")
    val shape = expressivePressShape(interaction, rest = corner, pressed = corner / 2)
    Box(
        Modifier.size(width, size).clip(shape)
            .then(if (container != null) Modifier.background(container) else Modifier)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .a11yActionLabel(label),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}
