package io.sonora.core.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The row a search of the settings opened, by its title: pointed out once, the first time a row of that title shows. */
class SettingsHighlight(val title: String) {
    internal var done = false
}

val LocalSettingsHighlight = compositionLocalOf<SettingsHighlight?> { null }

/** Scrolls this row into view and flashes it when it is the one [LocalSettingsHighlight] asks for. */
@Composable
fun Modifier.settingsHighlight(title: String): Modifier {
    val target = LocalSettingsHighlight.current
    if (target == null || target.title != title) return this
    val requester = remember { BringIntoViewRequester() }
    val glow = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (target.done) return@LaunchedEffect
        target.done = true
        delay(HIGHLIGHT_SETTLE_MS)
        requester.bringIntoView()
        glow.animateTo(1f, tween(250))
        delay(HIGHLIGHT_HOLD_MS)
        glow.animateTo(0f, tween(700))
    }
    val color = MaterialTheme.colorScheme.primary
    return this.bringIntoViewRequester(requester).drawBehind {
        val level = glow.value
        if (level > 0f) {
            val stroke = 2.dp.toPx()
            drawRect(color.copy(alpha = 0.12f * level))
            drawRect(
                color.copy(alpha = level),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(stroke),
            )
        }
    }
}

private const val HIGHLIGHT_SETTLE_MS = 300L
private const val HIGHLIGHT_HOLD_MS = 1400L
