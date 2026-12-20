package io.ymusic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.ymusic.player.SkipSegment
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Amber marks on the seek track — contrast against the orange fill, like the legacy skip overlay. */
val DefaultSkipSegmentColor = Color(0xFFFFC107)

fun skipSegmentFractions(segments: List<SkipSegment>, durationMs: Long): List<Pair<Float, Float>> {
    if (durationMs <= 0L || segments.isEmpty()) return emptyList()
    return segments.map { seg ->
        val start = (seg.startMs.toFloat() / durationMs).coerceIn(0f, 1f)
        val endMs = seg.startMs + seg.lengthMs
        val end = if (endMs >= durationMs - 1_000L) {
            1f
        } else {
            (endMs.toFloat() / durationMs).coerceIn(0f, 1f)
        }
        start to end
    }
}

/** What a screen reader says for a [SlimSeekBar]: [label] names it, [value] says in words where it
 *  stands. Focused, the left/right arrow keys move it by [keyStep] of its length. */
class SliderA11y(val label: String?, val value: String, val keyStep: Float)

/**
 * The app's slim seek bar, built from scratch: the M3 `Slider`'s internal layout does not center
 * its thumb/track slots inside a height-constrained row — the thumb clips into a floating dot and
 * the bar sits off the row's centerline. Here the track and thumb are children of ONE CenterStart
 * box, so everything sits on the centerline by construction, at any [barHeight].
 *
 * Tap seeks. A drag scrubs — the shown position holds locally so the live tick doesn't fight the
 * thumb — and [onSeek] fires ONCE on release (a cancelled drag discards), so scrubbing never
 * floods the engine with intermediate seeks.
 */
@Composable
fun SlimSeekBar(
    fraction: Float,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    trackColor: Color,
    modifier: Modifier = Modifier,
    fillColor: Color = DesignColors.Accent,
    bufferedFraction: Float = 0f,
    bufferedColor: Color = fillColor.copy(alpha = 0.35f),
    thumbColor: Color = DesignColors.Accent,
    thumbSize: Dp = 13.dp,
    trackHeight: Dp = 3.dp,
    barHeight: Dp = 20.dp,
    thumbShadow: Dp = 1.dp,
    /** Live fraction while dragging. Null on release or cancel. */
    onScrub: ((Float?) -> Unit)? = null,
    skipFractions: List<Pair<Float, Float>> = emptyList(),
    skipColor: Color = DefaultSkipSegmentColor,
    a11y: SliderA11y? = null,
    /** Material 3 Expressive: a thick track, wavy up to the position while [playing], and a bar for a thumb. */
    expressive: Boolean = false,
    playing: Boolean = false,
    /** The expressive track's thickness: thin for a seek bar, thick for a value slider (volume, timers). */
    expressiveTrack: Dp = TrackStroke,
    /** How the expressive seek track draws; the bars of [SeekStyle.Bars] take [barLevels], the song's measured
     *  levels, or heights made up from [barSeed] without them. */
    style: SeekStyle = SeekStyle.Wavy,
    barSeed: Int = 0,
    barLevels: FloatArray? = null,
) {
    var widthPx by remember { mutableStateOf(0) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    val shown = (dragging ?: fraction).coerceIn(0f, 1f)
    val buffered = bufferedFraction.coerceIn(0f, 1f)
    val seek = rememberUpdatedState(onSeek)
    val scrub = rememberUpdatedState(onScrub)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Pointer x is physical; the fill grows from the start edge.
    fun fractionAt(x: Float, width: Int) = ((if (rtl) width - x else x) / width).coerceIn(0f, 1f)
    val focus = remember { MutableInteractionSource() }
    val focused by focus.collectIsFocusedAsState()
    Box(
        modifier
            .height(barHeight)
            .then(
                if (a11y == null) {
                    Modifier
                } else {
                    Modifier.adjustable(a11y.label, a11y.value, shown, a11y.keyStep, enabled, focus, rtl = rtl) { seek.value(it) }
                },
            )
            .onSizeChanged { widthPx = it.width }
            .pointerInput(enabled, rtl) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> seek.value(fractionAt(offset.x, size.width)) }
            }
            .pointerInput(enabled, rtl) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val f = fractionAt(offset.x, size.width)
                        dragging = f
                        scrub.value?.invoke(f)
                        VideoOverlayNative.scrubbing = true
                        VideoOverlayNative.show()
                    },
                    onHorizontalDrag = { change, _ ->
                        val f = fractionAt(change.position.x, size.width)
                        dragging = f
                        scrub.value?.invoke(f)
                    },
                    onDragEnd = {
                        dragging?.let { seek.value(it) }
                        dragging = null
                        scrub.value?.invoke(null)
                        VideoOverlayNative.scrubbing = false
                    },
                    onDragCancel = {
                        dragging = null
                        scrub.value?.invoke(null)
                        VideoOverlayNative.scrubbing = false
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (expressive) {
            ExpressiveTrack(
                shown,
                buffered,
                playing && dragging == null && style == SeekStyle.Wavy,
                fillColor,
                skipFractions,
                skipColor,
                focused,
                rtl,
                expressiveTrack,
                barSeed.takeIf { style == SeekStyle.Bars },
                barLevels,
            )
            return@Box
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .clip(RoundedCornerShape(trackHeight / 2))
                .background(trackColor)
                .drawWithContent {
                    drawContent()
                    skipFractions.forEach { (begin, end) ->
                        val startPx = size.width * begin.coerceIn(0f, 1f)
                        val endPx = size.width * end.coerceIn(0f, 1f)
                        val left = if (rtl) size.width - endPx else startPx
                        val right = if (rtl) size.width - startPx else endPx
                        if (right > left) {
                            drawRect(
                                skipColor,
                                topLeft = Offset(left, 0f),
                                size = Size(right - left, size.height),
                            )
                        }
                    }
                },
        ) {
            if (buffered > 0f) {
                Box(Modifier.fillMaxWidth(buffered).fillMaxHeight().background(bufferedColor))
            }
            Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(fillColor))
        }
        Box(
            Modifier
                .offset { IntOffset((shown * (widthPx - thumbSize.toPx())).roundToInt().coerceAtLeast(0), 0) }
                .size(thumbSize)
                .then(
                    if (focused) {
                        Modifier.drawBehind { drawCircle(thumbColor.copy(alpha = 0.3f), size.minDimension / 2 + FocusRing.toPx()) }
                    } else {
                        Modifier
                    },
                )
                .shadow(thumbShadow, CircleShape)
                .background(thumbColor, CircleShape),
        )
    }
}

private val FocusRing = 5.dp

/**
 * The Material 3 Expressive seek track, drawn in one pass: the played part as a wave (flattening out while
 * paused or dragged), a gap, an upright bar for the thumb, a gap, the rest as a tonal line ending in a stop dot.
 */
@Composable
private fun ExpressiveTrack(
    fraction: Float,
    buffered: Float,
    waving: Boolean,
    color: Color,
    skipFractions: List<Pair<Float, Float>>,
    skipColor: Color,
    focused: Boolean,
    rtl: Boolean,
    trackStroke: Dp,
    barSeed: Int?,
    barLevels: FloatArray?,
) {
    val amplitudeState = animateFloatAsState(if (waving) 1f else 0f, tween(WAVE_SETTLE_MS), label = "waveAmplitude")
    val amplitude by amplitudeState
    // The phase only runs while a wave shows: a paused, flat or barred track asks for no frames.
    val waveDrawn = barSeed == null && trackStroke <= TrackStroke
    val flat by remember { derivedStateOf { amplitudeState.value == 0f } }
    val phaseAnim = remember { Animatable(0f) }
    val phase by phaseAnim.asState()
    LaunchedEffect(waveDrawn && !flat) {
        if (!waveDrawn || flat) return@LaunchedEffect
        while (true) {
            val left = ((1f - phaseAnim.value) * WAVE_PERIOD_MS).roundToInt().coerceAtLeast(1)
            phaseAnim.animateTo(1f, tween(left, easing = LinearEasing))
            phaseAnim.snapTo(0f)
        }
    }
    val wave = remember { Path() }
    Canvas(Modifier.fillMaxSize()) {
        val stroke = trackStroke.toPx()
        val thumbW = ThumbWidth.toPx()
        val thumbH = minOf(maxOf(ThumbHeight.toPx(), stroke + ThumbOverhang.toPx()), size.height)
        val gap = ThumbGap.toPx()
        val cy = size.height / 2
        val usable = size.width - thumbW
        val thumbStart = usable * fraction
        fun x(px: Float) = if (rtl) size.width - px else px
        val inactiveStart = thumbStart + thumbW + gap
        val end = size.width - stroke / 2
        val track = color.copy(alpha = TRACK_ALPHA)
        if (trackStroke > TrackStroke) {
            // A slab slider: round outer ends, tight corners against the thumb's gap, a stop dot at the end.
            val outer = CornerRadius(stroke / 2)
            val inner = CornerRadius(InnerCorner.toPx())
            fun slab(from: Float, to: Float, fill: Color, roundStart: Boolean, roundEnd: Boolean) {
                if (to - from < 1f) return
                val left = if (rtl) size.width - to else from
                val right = if (rtl) size.width - from else to
                val leftRound = if (rtl) roundEnd else roundStart
                val rightRound = if (rtl) roundStart else roundEnd
                val rect = androidx.compose.ui.geometry.RoundRect(
                    left, cy - stroke / 2, right, cy + stroke / 2,
                    topLeftCornerRadius = if (leftRound) outer else inner,
                    bottomLeftCornerRadius = if (leftRound) outer else inner,
                    topRightCornerRadius = if (rightRound) outer else inner,
                    bottomRightCornerRadius = if (rightRound) outer else inner,
                )
                drawPath(Path().apply { addRoundRect(rect) }, fill)
            }
            slab(inactiveStart, size.width, track, roundStart = false, roundEnd = true)
            slab(inactiveStart, minOf(size.width, size.width * buffered), color.copy(alpha = BUFFERED_ALPHA), roundStart = false, roundEnd = buffered >= 1f)
            if (inactiveStart < end) drawCircle(color, StopDot.toPx(), Offset(x(end), cy))
            slab(0f, thumbStart - gap, color, roundStart = true, roundEnd = false)
        } else if (barSeed != null) {
            val barW = BarWidth.toPx()
            val step = barW + BarGap.toPx()
            val count = (size.width / step).toInt().coerceAtLeast(1)
            val maxH = size.height * BAR_MAX_SHARE
            for (i in 0 until count) {
                val left = i * step
                val center = left + barW / 2
                val level = barLevels?.let { measuredLevel(it, i, count) } ?: barLevel(barSeed, i)
                val h = maxOf(barW, maxH * level)
                val fill = when {
                    center <= thumbStart -> color
                    center <= size.width * buffered -> color.copy(alpha = BUFFERED_ALPHA)
                    else -> track
                }
                val bx = if (rtl) size.width - left - barW else left
                drawRoundRect(fill, Offset(bx, cy - h / 2), Size(barW, h), CornerRadius(barW / 2))
            }
        } else if (inactiveStart < end) {
            drawLine(track, Offset(x(inactiveStart), cy), Offset(x(end), cy), stroke, StrokeCap.Round)
            val bufferedEnd = minOf(end, size.width * buffered)
            if (bufferedEnd > inactiveStart) {
                drawLine(color.copy(alpha = BUFFERED_ALPHA), Offset(x(inactiveStart), cy), Offset(x(bufferedEnd), cy), stroke, StrokeCap.Round)
            }
            drawCircle(color, stroke / 2, Offset(x(end), cy))
        }
        val activeEnd = thumbStart - gap
        val start = stroke / 2
        if (activeEnd > start && trackStroke <= TrackStroke && barSeed == null) {
            val amp = WaveAmplitude.toPx() * amplitude
            if (amp < 0.5f) {
                drawLine(color, Offset(x(start), cy), Offset(x(activeEnd), cy), stroke, StrokeCap.Round)
            } else {
                val wavelength = WaveLength.toPx()
                val path = wave.apply { reset() }
                var px = start
                while (true) {
                    val y = cy + amp * sin(2 * PI.toFloat() * (px / wavelength - phase))
                    if (px == start) path.moveTo(x(px), y) else path.lineTo(x(px), y)
                    if (px >= activeEnd) break
                    px = minOf(px + WAVE_STEP_PX, activeEnd)
                }
                drawPath(path, color, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        skipFractions.forEach { (begin, finish) ->
            val left = size.width * begin.coerceIn(0f, 1f)
            val right = size.width * finish.coerceIn(0f, 1f)
            if (right > left) drawLine(skipColor, Offset(x(left), cy), Offset(x(right), cy), stroke)
        }
        val thumbLeft = if (rtl) size.width - thumbStart - thumbW else thumbStart
        if (focused) {
            drawRoundRect(
                color.copy(alpha = 0.3f),
                Offset(thumbLeft - FocusRing.toPx() / 2, cy - thumbH / 2 - FocusRing.toPx() / 2),
                Size(thumbW + FocusRing.toPx(), thumbH + FocusRing.toPx()),
                CornerRadius(thumbW),
            )
        }
        drawRoundRect(color, Offset(thumbLeft, cy - thumbH / 2), Size(thumbW, thumbH), CornerRadius(thumbW / 2))
    }
}

/** How Now Playing's seek track draws its played part: a wave while playing, a straight line, or bars. */
enum class SeekStyle(internal val key: String) {
    Wavy("wavy"),
    Flat("flat"),
    Bars("bars"),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Wavy
    }
}

internal val LocalSeekStyle = androidx.compose.runtime.staticCompositionLocalOf { SeekStyle.Wavy }

/** A bar's height, 0.2–1, from [seed] and its index: a fixed, smooth-looking skyline per track, not its audio. */
private fun barLevel(seed: Int, index: Int): Float {
    fun noise(i: Int): Float {
        var h = seed * 31 + i * 0x9E3779B1.toInt()
        h = h xor (h ushr 16)
        h *= 0x45D9F3B
        h = h xor (h ushr 16)
        return (h and 0xFFFF) / 65535f
    }
    val smooth = (noise(index - 1) + 2 * noise(index) + noise(index + 1)) / 4
    val swell = 0.5f + 0.5f * sin(index / 7f + seed % 13)
    return (0.2f + 0.8f * (0.6f * smooth + 0.4f * swell)).coerceIn(0.2f, 1f)
}

/** The loudest of [levels] under bar [index] of [count], kept off the floor so a quiet passage still reads as a bar. */
private fun measuredLevel(levels: FloatArray, index: Int, count: Int): Float {
    if (levels.isEmpty()) return MIN_BAR_LEVEL
    val from = (index.toLong() * levels.size / count).toInt().coerceAtMost(levels.lastIndex)
    val to = ((index + 1).toLong() * levels.size / count).toInt().coerceIn(from + 1, levels.size)
    var top = 0f
    for (i in from until to) top = maxOf(top, levels[i])
    return MIN_BAR_LEVEL + (1f - MIN_BAR_LEVEL) * top.coerceIn(0f, 1f)
}

private const val MIN_BAR_LEVEL = 0.08f

private val BarWidth = 3.dp
private val BarGap = 2.dp
private const val BAR_MAX_SHARE = 0.8f

internal val TrackStroke = 4.dp
private val ThumbWidth = 4.dp
private val ThumbHeight = 22.dp
private val ThumbGap = 4.dp
private val ThumbOverhang = 16.dp
private val InnerCorner = 2.dp
private val StopDot = 2.dp
private val WaveAmplitude = 3.dp
private val WaveLength = 30.dp
private const val WAVE_STEP_PX = 2f
private const val WAVE_PERIOD_MS = 1_600
private const val WAVE_SETTLE_MS = 300
private const val TRACK_ALPHA = 0.24f
private const val BUFFERED_ALPHA = 0.42f
