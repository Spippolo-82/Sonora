package io.sonora.ui.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.dp
import io.ymusic.ui.HomeBlock
import io.ymusic.ui.HomeLayoutEntry

/** Below this two shelves side by side would show too few cards each, so they stack. */
private val ShelfPairMinWidth = 960.dp

/** The Home's shelves by row: the playlists and the favorites, when next to each other, share one through [ShelfPair]. */
internal fun homeRows(entries: List<HomeLayoutEntry>): List<List<HomeLayoutEntry>> {
    val pair = setOf(HomeBlock.Playlists, HomeBlock.Favorites)
    val at = entries.zipWithNext().indexOfFirst { (a, b) -> setOf(a.block, b.block) == pair }
    if (at < 0) return entries.map(::listOf)
    return entries.take(at).map(::listOf) + listOf(entries.subList(at, at + 2)) + entries.drop(at + 2).map(::listOf)
}

/**
 * Two shelves side by side in a wide window, one under the other in a narrower one. The one at [lasting] (0 or 1)
 * takes the whole width while the other shows nothing.
 */
@Composable
internal fun ShelfPair(lasting: Int, start: @Composable () -> Unit, end: @Composable () -> Unit) {
    Layout(
        content = {
            Column { start() }
            Column { end() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { measurables, constraints ->
        val whole = constraints.copy(minWidth = constraints.maxWidth, minHeight = 0)
        if (constraints.maxWidth < ShelfPairMinWidth.roundToPx()) {
            val placed = measurables.map { it.measure(whole) }
            layout(constraints.maxWidth, placed.sumOf { it.height }) {
                placed[0].placeRelative(0, 0)
                placed[1].placeRelative(0, placed[0].height)
            }
        } else {
            val half = constraints.maxWidth / 2
            val halved = whole.copy(minWidth = half, maxWidth = half)
            val other = measurables[1 - lasting].measure(halved)
            val kept = measurables[lasting].measure(if (other.height == 0) whole else halved)
            layout(constraints.maxWidth, maxOf(kept.height, other.height)) {
                kept.placeRelative(if (lasting == 0 || other.height == 0) 0 else half, 0)
                other.placeRelative(if (lasting == 0) half else 0, 0)
            }
        }
    }
}
