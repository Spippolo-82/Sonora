package io.ymusic.ui.server

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.rating_stars
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.ceil

internal val RatingGold = Color(0xFFFFC94D)

/**
 * Five stars; a tap on the star already given takes the rating away. A finger sliding along them picks as it goes and
 * rates on release.
 */
@Composable
internal fun RatingStars(stars: Int, onRate: (Int) -> Unit, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    val haptic = LocalHapticFeedback.current
    var hover by remember { mutableIntStateOf(0) }
    var width by remember { mutableFloatStateOf(1f) }
    val shown = if (hover > 0) hover else stars

    fun at(x: Float) = ceil(x / (width / 5f)).toInt().coerceIn(1, 5)

    Row(
        modifier
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(stars) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    var sliding = false
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            if (sliding) {
                                change.consume()
                                onRate(hover)
                            }
                            break
                        }
                        if (!sliding && abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) sliding = true
                        if (sliding) {
                            change.consume()
                            val picked = at(change.position.x)
                            if (picked != hover) {
                                hover = picked
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                        }
                    }
                    hover = 0
                }
            },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (star in 1..5) {
            val label = stringResource(Res.string.rating_stars, star)
            val pop = remember { Animatable(1f) }
            LaunchedEffect(stars) {
                if (star > stars) return@LaunchedEffect
                delay((star - 1) * 40L)
                pop.snapTo(0.7f)
                pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
            }
            val swell by animateFloatAsState(if (star == hover) 1.3f else 1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow), label = "starSwell")
            val tint by animateColorAsState(if (star <= shown) RatingGold else DesignColors.InkFaint.copy(alpha = 0.45f), label = "starTint")
            Box(
                Modifier
                    .size(size + 12.dp)
                    .clip(CircleShape)
                    .selectable(selected = star <= stars, role = Role.RadioButton) { onRate(if (star == stars) 0 else star) }
                    .semantics { contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Symbols.Filled.Star,
                    null,
                    Modifier.size(size).graphicsLayer {
                        scaleX = pop.value * swell
                        scaleY = pop.value * swell
                    },
                    tint = tint,
                )
            }
        }
    }
}

/**
 * The user's stars for a song, album or artist on [server], read once and written as they change; null while unknown
 * or where the server keeps no ratings. [known] is the rating a list already gave, shown until the server answers.
 */
@Composable
internal fun rememberRating(server: MusicServer, kind: RatedKind, id: String?, known: Int? = null): Pair<Int?, (Int) -> Unit> {
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    var stars by remember(server, kind, id) { mutableStateOf(known.takeIf { server.ratesItems && id != null }) }
    LaunchedEffect(server, kind, id) {
        if (!server.ratesItems || id == null) return@LaunchedEffect
        stars = try {
            server.rating(kind, id) ?: 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            stars
        }
    }
    val rate: (Int) -> Unit = rate@{ next ->
        val before = stars
        if (id == null) return@rate
        stars = next
        scope.launch {
            try {
                server.setRating(kind, id, next)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                stars = before
                snackbar(getString(errorText(e)))
            }
        }
    }
    return stars to rate
}
