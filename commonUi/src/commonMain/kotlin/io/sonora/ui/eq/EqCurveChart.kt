package io.sonora.ui.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.spi.eq.EqCurve
import io.sonora.core.spi.eq.EqFilter
import io.ymusic.ui.DesignColors
import io.ymusic.ui.a11ySilent
import kotlin.math.hypot

private val ChartHeight = 148.dp
private val DotRadius = 10.dp
private const val CHART_DB = 16f
private const val STEPS = 96

/**
 * What [curve] does to the sound from 20 Hz to 20 kHz, each band a numbered point at its frequency: dragging a
 * point moves its band's frequency and gain. The rows under the chart say the same to a screen reader.
 */
@Composable
internal fun EqCurveChart(curve: EqCurve, selected: Int?, onSelect: (Int) -> Unit, onMove: (index: Int, hz: Float, db: Float) -> Unit) {
    val line = MaterialTheme.colorScheme.primary
    val onLine = MaterialTheme.colorScheme.onPrimary
    val rule = DesignColors.OutlineSoft
    val measurer = rememberTextMeasurer()
    val current by rememberUpdatedState(curve)
    val move by rememberUpdatedState(onMove)
    val select by rememberUpdatedState(onSelect)
    Box(
        Modifier.fillMaxWidth().height(ChartHeight).clip(MaterialTheme.shapes.large).background(DesignColors.SettingsCard).a11ySilent(),
    ) {
        Canvas(
            Modifier.fillMaxSize().padding(bottom = 20.dp).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val reach = DotRadius.toPx() * 2.4f
                    fun xOf(hz: Float) = frequencyFraction(hz) * size.width
                    fun yOf(db: Float) = size.height / 2f - db / CHART_DB * size.height / 2f
                    val index = current.filters.indices
                        .map { it to hypot(xOf(current.filters[it].frequencyHz) - down.position.x, yOf(current.gainDbAt(current.filters[it].frequencyHz)) - down.position.y) }
                        .filter { it.second <= reach }
                        .minByOrNull { it.second }?.first ?: return@awaitEachGesture
                    down.consume()
                    select(index)
                    drag(down.id) { change ->
                        val hz = frequencyAt(change.position.x / size.width)
                        val db = roundedGain((size.height / 2f - change.position.y) / (size.height / 2f) * CHART_DB)
                        move(index, hz, db)
                        change.consume()
                    }
                }
            },
        ) {
            fun xOf(hz: Float) = frequencyFraction(hz) * size.width
            fun yOf(db: Float) = size.height / 2f - db.coerceIn(-CHART_DB, CHART_DB) / CHART_DB * size.height / 2f
            val zero = yOf(0f)
            drawLine(rule, Offset(0f, zero), Offset(size.width, zero), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            listOf(100f, 1000f, 10_000f).forEach { hz ->
                drawLine(rule.copy(alpha = 0.4f), Offset(xOf(hz), 0f), Offset(xOf(hz), size.height), 1.dp.toPx())
            }
            val path = Path()
            for (step in 0..STEPS) {
                val hz = frequencyAt(step / STEPS.toFloat())
                val x = step / STEPS.toFloat() * size.width
                val y = yOf(curve.gainDbAt(hz))
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val area = Path().apply {
                addPath(path)
                lineTo(size.width, zero)
                lineTo(0f, zero)
                close()
            }
            drawPath(area, line.copy(alpha = 0.16f))
            drawPath(path, line, style = Stroke(2.dp.toPx()))
            curve.filters.forEachIndexed { i, filter ->
                val center = Offset(xOf(filter.frequencyHz), yOf(curve.gainDbAt(filter.frequencyHz)))
                if (i == selected) drawCircle(line.copy(alpha = 0.3f), DotRadius.toPx() * 1.6f, center)
                drawCircle(line, DotRadius.toPx(), center)
                val label = measurer.measure("${i + 1}", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = onLine))
                drawText(label, topLeft = Offset(center.x - label.size.width / 2f, center.y - label.size.height / 2f))
            }
        }
        androidx.compose.runtime.CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("20", "100", "1k", "10k", "20k Hz").forEach { Text(it, style = TextStyle(fontSize = 10.sp, color = DesignColors.InkSecondary)) }
            }
        }
    }
}

internal fun EqCurve.moved(index: Int, hz: Float, db: Float): EqCurve {
    val filter = filters.getOrNull(index) ?: return this
    val at = hz.coerceIn(EqFilter.MIN_HZ, EqFilter.MAX_HZ)
    // The point sits on the whole curve, the band holds only its own share of it.
    val others = copy(filters = filters.filterIndexed { i, _ -> i != index }).gainDbAt(at)
    val gain = roundedGain(db - others)
    return copy(filters = filters.toMutableList().also { it[index] = filter.copy(frequencyHz = at, gainDb = gain) })
}
