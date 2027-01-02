package io.ymusic.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.home_size_comfortable
import io.ymusic.ui.resources.home_size_compact
import io.ymusic.ui.resources.home_size_default
import io.ymusic.ui.resources.home_size_large
import io.ymusic.ui.resources.home_spacing_small
import io.ymusic.ui.resources.home_spacing_wide
import org.jetbrains.compose.resources.StringResource

/** How big the Home's covers are, as a factor of their usual size. */
internal enum class HomeSize(val key: String, val label: StringResource, val scale: Float) {
    Compact("compact", Res.string.home_size_compact, 0.8f),
    Default("default", Res.string.home_size_default, 1f),
    Comfortable("comfortable", Res.string.home_size_comfortable, 1.15f),
    Large("large", Res.string.home_size_large, 1.3f),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** The gap between the Home's covers. */
internal enum class HomeSpacing(val key: String, val label: StringResource, val gap: Dp) {
    Small("small", Res.string.home_spacing_small, 6.dp),
    Default("default", Res.string.home_size_default, 12.dp),
    Wide("wide", Res.string.home_spacing_wide, 20.dp),
    ;

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Default
    }
}

/** A shelf's cards: at most [items] (all when null), stacked in [rows], [scale] times their size, [gap] apart. */
internal data class ShelfLayout(val items: Int? = null, val rows: Int = 1, val scale: Float = 1f, val gap: Dp = 12.dp)

internal val LocalShelfLayout = compositionLocalOf { ShelfLayout() }

/**
 * A shelf's cards as [LocalShelfLayout] lays them out: one scrolling row, or columns of several rows filled top to
 * bottom. [gapTrim] comes off the gap for cards that carry their own inset. Fresh content moves in with [refreshMotion].
 */
@Composable
internal fun <T> ShelfItems(
    items: List<T>,
    key: (T) -> Any,
    horizontalPadding: Dp = 16.dp,
    gapTrim: Dp = 0.dp,
    content: @Composable (T) -> Unit,
) {
    val layout = LocalShelfLayout.current
    val shown = layout.items?.let { items.take(it) } ?: items
    val gap = (layout.gap - gapTrim).coerceAtLeast(0.dp)
    val firstKeys = remember { shown.map(key).toSet() }
    if (layout.rows <= 1 || shown.size <= 1) {
        LazyRow(contentPadding = PaddingValues(horizontal = horizontalPadding), horizontalArrangement = Arrangement.spacedBy(gap)) {
            items(shown, key = key) { Box(refreshMotion()) { content(it) } }
        }
        return
    }
    // A few dozen cards at most, so all of them are composed.
    CardGrid(layout.rows, gap, Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = horizontalPadding)) {
        shown.forEach { item ->
            key(key(item)) { Box(Modifier.refreshMotion(new = key(item) !in firstKeys)) { content(item) } }
        }
    }
}

/** Cards filled top to bottom in columns of [rows]; each row is as tall as its tallest card, so its covers line up. */
@Composable
private fun CardGrid(rows: Int, gap: Dp, modifier: Modifier, cards: @Composable () -> Unit) {
    Layout(cards, modifier) { measurables, _ ->
        val columns = measurables.map { it.measure(Constraints()) }.chunked(rows)
        val space = gap.roundToPx()
        val widths = columns.map { column -> column.maxOf { it.width } }
        val heights = List(columns.firstOrNull()?.size ?: 0) { row -> columns.maxOf { it.getOrNull(row)?.height ?: 0 } }
        layout(widths.sum() + space * (widths.size - 1).coerceAtLeast(0), heights.sum() + space * (heights.size - 1).coerceAtLeast(0)) {
            var x = 0
            columns.forEachIndexed { index, column ->
                var y = 0
                column.forEachIndexed { row, card ->
                    card.placeRelative(x, y)
                    y += heights[row] + space
                }
                x += widths[index] + space
            }
        }
    }
}

/** Keeps a card's text clear of the rounded corners its whole-card press area is clipped to. */
internal val CardTextInset = 4.dp
internal val CardTextBottom = 6.dp
