package io.ymusic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import io.ymusic.ui.resources.rating_menu
import io.ymusic.ui.resources.rating_remove
import io.ymusic.ui.resources.rating_stars
import io.ymusic.ui.server.RatingGold
import io.ymusic.ui.server.RatingStars
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

internal val HeartRed = Color(0xFFFF5A6E)

/** The heart: a tap toggles it; turning it on pops it with a ring and a burst of sparks. */
@Composable
internal fun AnimatedHeart(liked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, iconSize: Dp = 24.dp, hitSize: Dp = 40.dp, offTint: Color = DesignColors.InkMuted) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    val haptic = LocalHapticFeedback.current
    var seen by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked == seen) return@LaunchedEffect
        seen = liked
        if (liked) {
            launch { burst.snapTo(0f); burst.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
            scale.animateTo(1f, keyframes { durationMillis = 450; 0.7f at 120; 1.3f at 290; 1f at 450 })
        } else {
            scale.animateTo(1f, keyframes { durationMillis = 260; 0.8f at 110; 1f at 260 })
        }
    }
    val label = stringResource(if (liked) Res.string.favorite_remove else Res.string.favorite_add)
    Box(
        modifier.size(hitSize).clip(CircleShape)
            .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onToggle()
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val progress = burst.value
        if (progress < 1f) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2, size.height / 2)
                val reach = size.minDimension / 2
                drawCircle(HeartRed.copy(alpha = 0.55f * (1 - progress)), radius = reach * (0.35f + 0.75f * progress), center = center, style = Stroke(width = 2.dp.toPx() * (1 - progress) + 0.5f))
                for (i in 0 until 8) {
                    val angle = (i * 45.0 - 90.0) * PI / 180.0
                    val distance = reach * (0.45f + 0.65f * progress)
                    val dot = Offset(center.x + (cos(angle) * distance).toFloat(), center.y + (sin(angle) * distance).toFloat())
                    drawCircle(if (i % 2 == 0) HeartRed else RatingGold, radius = 2.4.dp.toPx() * (1 - progress), center = dot, alpha = 1 - progress)
                }
            }
        }
        Icon(
            if (liked) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
            null,
            Modifier.size(iconSize).scale(scale.value),
            tint = if (liked) HeartRed else offTint,
        )
    }
}

/**
 * The star beside a title: it shows the rating given, as a number. Holding it opens a bar of five stars above; sliding
 * along the bar picks, lifting the finger gives that many. A plain tap opens the bar to tap a star in; tapping the
 * rating already given, or the entry under the stars, takes it away.
 */
@Composable
internal fun HoldRatingStar(rating: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier, hitSize: Dp = 40.dp, iconSize: Dp = 24.dp, offTint: Color = DesignColors.InkMuted) {
    val haptic = LocalHapticFeedback.current
    var open by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var hover by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val placement = remember(density) { AboveEndPosition(with(density) { 6.dp.roundToPx() }) }
    val barPad = with(density) { 8.dp.toPx() }

    fun pick(x: Float): Int {
        val barWidth = placement.barWidth.coerceAtLeast(1) - 2 * barPad
        return ceil((placement.anchorX + x - placement.barX - barPad) / (barWidth / 5f)).toInt().coerceIn(1, 5)
    }

    fun hoverTo(stars: Int) {
        if (stars != hover) {
            hover = stars
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    val label = stringResource(Res.string.rating_menu)
    Box(
        modifier
            .height(hitSize)
            .clip(RoundedCornerShape(hitSize / 2))
            .pointerInput(rating) {
                awaitEachGesture {
                    awaitFirstDown()
                    val tapped = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                    if (tapped != null) {
                        hover = rating
                        dragging = false
                        open = true
                        return@awaitEachGesture
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    hover = rating.coerceAtLeast(1)
                    dragging = true
                    open = true
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        hoverTo(pick(change.position.x))
                        change.consume()
                    }
                    dragging = false
                    open = false
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRate(hover)
                }
            }
            .semantics {
                contentDescription = label
                role = Role.Button
                onClick { hover = rating; open = true; true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val starScale by animateFloatAsState(if (open) 1.2f else 1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "starScale")
            Icon(
                if (rating > 0) Symbols.Filled.Star else Symbols.Outlined.StarBorder,
                null,
                Modifier.size(iconSize).scale(starScale),
                tint = if (rating > 0) RatingGold else offTint,
            )
            AnimatedContent(
                rating,
                transitionSpec = { (slideInHorizontally { -it / 2 } + fadeIn()) togetherWith fadeOut() },
                label = "ratingNumber",
            ) { shown ->
                if (shown > 0) Text("$shown", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = DesignColors.InkStrong))
            }
        }
        if (open) {
            Popup(
                popupPositionProvider = placement,
                onDismissRequest = { open = false },
                properties = PopupProperties(focusable = !dragging),
            ) {
                fun rate(stars: Int) {
                    open = false
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onRate(stars)
                }
                RatingBar(
                    shown = hover,
                    tappable = !dragging,
                    below = placement.below,
                    modifier = Modifier,
                    onRemove = { rate(0) }.takeIf { rating > 0 && !dragging },
                    onTap = { stars -> rate(if (stars == rating) 0 else stars) },
                )
            }
        }
    }
}

/** The bar of five stars over a [HoldRatingStar]: it grows out of the star, the star under the finger swells. [onRemove] where there is a rating to take away. */
@Composable
private fun RatingBar(shown: Int, tappable: Boolean, below: Boolean, modifier: Modifier, onRemove: (() -> Unit)?, onTap: (Int) -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val grow by animateFloatAsState(if (entered) 1f else 0.2f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "barGrow")
    Surface(
        modifier.graphicsLayer {
            scaleX = grow
            alpha = ((grow - 0.2f) / 0.8f).coerceIn(0f, 1f)
            transformOrigin = TransformOrigin(1f, if (below) 0f else 1f)
        },
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.width(IntrinsicSize.Max)) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                for (star in 1..5) {
                    val on = star <= shown
                    val swell by animateFloatAsState(
                        when {
                            star == shown -> 1.35f
                            on -> 1f
                            else -> 0.85f
                        },
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "starSwell",
                    )
                    val starLabel = pluralStringResource(Res.plurals.rating_stars, star, star)
                    Box(
                        Modifier.size(44.dp).clip(CircleShape)
                            .then(
                                if (tappable) {
                                    Modifier.pointerInput(star) {
                                        awaitEachGesture {
                                            awaitFirstDown()
                                            if (waitForUpOrCancellation() != null) onTap(star)
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .semantics {
                                contentDescription = starLabel
                                role = Role.Button
                                onClick { onTap(star); true }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (on) Symbols.Filled.Star else Symbols.Outlined.StarBorder,
                            null,
                            Modifier.size(28.dp).scale(swell),
                            tint = if (on) RatingGold else MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            onRemove?.let {
                val ink = MaterialTheme.colorScheme.inverseOnSurface
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = ink.copy(alpha = 0.15f))
                TextButton(it, Modifier.fillMaxWidth().height(48.dp), shape = RectangleShape, colors = ButtonDefaults.textButtonColors(contentColor = ink)) {
                    Icon(Symbols.Outlined.StarOff, null, Modifier.padding(end = 8.dp).size(20.dp))
                    Text(stringResource(Res.string.rating_remove))
                }
            }
        }
    }
}

/**
 * Puts a popup above its anchor, or below where there is no room above, its end edge on the anchor's, kept inside the window. It keeps where it put both, in
 * the anchor's window: on Android the popup is a window of its own, so the bar cannot measure itself against the star.
 */
private class AboveEndPosition(private val gap: Int) : PopupPositionProvider {
    var anchorX = 0
    var barX = 0
    var barWidth = 0
    var below by mutableStateOf(false)
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val y = anchorBounds.top - popupContentSize.height - gap
        val placedX = x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        anchorX = anchorBounds.left
        barX = placedX
        barWidth = popupContentSize.width
        below = y < 0
        return IntOffset(placedX, if (y >= 0) y else (anchorBounds.bottom + gap).coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0)))
    }
}

/**
 * An item's heart and five stars side by side, heading its menu, and under them the entry taking away a rating given; a
 * control the item's source cannot keep is left out.
 */
@Composable
internal fun MarkRow(mark: ItemMarkState, modifier: Modifier = Modifier) {
    if (mark.liked == null && mark.rating == null) return
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            mark.rating?.let { RatingStars(it, mark.rate, size = 26.dp) }
            Spacer(Modifier.weight(1f))
            mark.liked?.let { AnimatedHeart(it, mark.toggleLike, iconSize = 26.dp, hitSize = 48.dp) }
        }
        if (mark.rated) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.rating_remove)) },
                leadingIcon = { Icon(Symbols.Outlined.StarOff, null) },
                onClick = { mark.rate(0) },
                contentPadding = PaddingValues(horizontal = 8.dp),
            )
        }
    }
}
