package io.ymusic.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.settingsHighlight
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One Settings group: an accent header over its rows, each row its own tile of a segmented list. */
@Composable
internal fun SettingsSection(title: StringResource, content: @Composable () -> Unit) {
    Text(
        stringResource(title),
        style = MaterialTheme.typography.titleSmall.copy(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.semantics { heading() }.settingsHighlight(stringResource(title)).padding(
            start = DesignSpacing.SettingsCardInset + DesignSpacing.SettingsRowHorizontal,
            end = DesignSpacing.SettingsCardInset + DesignSpacing.SettingsRowHorizontal,
            top = DesignSpacing.SettingsSectionGap,
            bottom = DesignSpacing.Space8,
        ),
    )
    SegmentedList(
        Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsCardInset),
        content = content,
    )
}

/**
 * Stacks [content]'s children [gap] apart and draws a tile behind each: [outer] corners at the ends of the group,
 * [inner] between tiles. A child that measures zero tall gets no tile.
 */
@Composable
internal fun SegmentedList(
    modifier: Modifier = Modifier,
    gap: Dp = 2.dp,
    outer: Dp = DesignSpacing.SettingsCardCorner,
    inner: Dp = 6.dp,
    content: @Composable () -> Unit,
) {
    val color = DesignColors.SettingsCard
    // State, so the tiles are drawn again when heights change between rows and the group's own stays.
    var drawn by remember { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    Layout(
        content = content,
        modifier = modifier.drawBehind {
            val o = outer.toPx()
            val i = inner.toPx()
            drawn.forEachIndexed { index, (top, height) ->
                val t = if (index == 0) o else i
                val b = if (index == drawn.lastIndex) o else i
                val path = Path().apply {
                    addRoundRect(
                        RoundRect(
                            rect = androidx.compose.ui.geometry.Rect(Offset(0f, top.toFloat()), Size(size.width, height.toFloat())),
                            topLeft = CornerRadius(t),
                            topRight = CornerRadius(t),
                            bottomRight = CornerRadius(b),
                            bottomLeft = CornerRadius(b),
                        ),
                    )
                }
                drawPath(path, color)
            }
        },
    ) { measurables, constraints ->
        val child = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val placeables = measurables.map { it.measure(child) }
        val gapPx = gap.roundToPx()
        val tiles = ArrayList<Pair<Int, Int>>()
        var y = 0
        val tops = placeables.map { p ->
            if (p.height == 0) return@map y
            if (tiles.isNotEmpty()) y += gapPx
            tiles += y to p.height
            y.also { y += p.height }
        }
        drawn = tiles
        val o = outer.toPx()
        val i = inner.toPx()
        var tile = 0
        layout(constraints.maxWidth, y) {
            placeables.forEachIndexed { k, p ->
                if (p.height == 0) return@forEachIndexed p.place(0, tops[k])
                val t = if (tile == 0) o else i
                val b = if (tile == tiles.lastIndex) o else i
                tile++
                p.placeWithLayer(0, tops[k]) {
                    clip = true
                    shape = RoundedCornerShape(topStart = t, topEnd = t, bottomEnd = b, bottomStart = b)
                }
            }
        }
    }
}
