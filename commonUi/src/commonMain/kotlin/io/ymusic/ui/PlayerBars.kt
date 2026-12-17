package io.ymusic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private const val BAR_COUNT = 28
private const val REST_LEVEL = 0.12f

/**
 * A row of bars that rise and fall at random while [playing], and settle low when paused. [alpha] goes into the
 * bars' own color: a Modifier.alpha would redraw them through an offscreen layer every frame.
 */
@Composable
internal fun PlayerBars(playing: Boolean, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val levels = remember { List(BAR_COUNT) { Animatable(REST_LEVEL) } }
    LaunchedEffect(playing) {
        coroutineScope {
            levels.forEachIndexed { index, level ->
                launch {
                    if (!playing) {
                        level.animateTo(REST_LEVEL, tween(400))
                        return@launch
                    }
                    delay(index * 17L)
                    while (true) {
                        val ms = Random.nextInt(140, 320)
                        level.animateTo(Random.nextFloat() * 0.85f + 0.15f, tween(ms))
                    }
                }
            }
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(28.dp)) {
        val gap = 3.dp.toPx()
        val width = (size.width - gap * (BAR_COUNT - 1)) / BAR_COUNT
        levels.forEachIndexed { index, level ->
            val height = size.height * level.value
            drawRoundRect(
                color.copy(alpha = (0.35f + 0.5f * level.value) * alpha),
                topLeft = Offset(index * (width + gap), size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2),
            )
        }
    }
}
