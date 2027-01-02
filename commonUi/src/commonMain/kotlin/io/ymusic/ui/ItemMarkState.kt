package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.MediaUri
import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.flow.flowOf

/** What the heart and the stars of one item show and do; a null [liked] or [rating] hides that control. */
internal class ItemMarkState(
    val liked: Boolean?,
    val rating: Int?,
    val toggleLike: () -> Unit,
    val rate: (Int) -> Unit,
    /** Whether there is a rating to take away: several items together show none when theirs differ. */
    val rated: Boolean = (rating ?: 0) > 0,
)

/** The app's playback, for the heart and stars of an item's menu; null where no app is around it, as in a preview. */
internal val LocalPlayback = staticCompositionLocalOf<PlaybackCoordinator?> { null }

/** The heart and stars of [item]; see the [MediaUri] one. */
@Composable
internal fun rememberItemMark(coordinator: PlaybackCoordinator, item: PlayableItem?): ItemMarkState {
    val sources by coordinator.graph.core.sources.activeSources.collectAsStateWithLifecycle()
    val episodes by coordinator.graph.episodeFiles.collectAsStateWithLifecycle()
    return rememberItemMark(coordinator, remember(item, sources, episodes) { item?.let(coordinator.graph::markUriOf) })
}

/**
 * The heart and stars of the song, album or artist [uri] names, the same for every source: kept on this device and in
 * the source, for what it keeps itself ([io.sonora.core.marks.SourceMarks]). A downloaded copy has its song's.
 */
@Composable
internal fun rememberItemMark(coordinator: PlaybackCoordinator, uri: MediaUri?): ItemMarkState {
    val graph = coordinator.graph
    val marks = graph.marks
    val snackbar = LocalSnackbar.current
    var target by remember(uri) { mutableStateOf(uri) }
    LaunchedEffect(uri) {
        val origin = graph.tracks.originOf(uri ?: return@LaunchedEffect)
        if (origin != uri) marks.move(uri, origin)
        target = origin
        marks.refresh(origin)
    }
    val stored by remember(target) { target?.let(marks::mark) ?: flowOf(null) }.collectAsState(null)
    val refused: suspend (Throwable) -> Unit = { snackbar(errorText(it).load()) }
    return ItemMarkState(
        liked = stored?.liked,
        rating = stored?.rating,
        toggleLike = { target?.let { coordinator.setLiked(it, !(stored?.liked ?: false), refused) } },
        rate = { stars -> target?.let { marks.setRating(it, stars, refused) } },
    )
}

/** The heart and stars heading the menu of [actions], of one item or of several together; null where it has none. */
@Composable
internal fun rememberMenuMark(actions: ItemActions): ItemMarkState? {
    val playback = LocalPlayback.current ?: return null
    return when {
        actions.marks.isNotEmpty() -> rememberGroupMark(playback, actions.marks)
        actions.mark != null -> rememberItemMark(playback, actions.mark)
        else -> null
    }
}

/**
 * The heart and stars of [items] together: the heart is on when each has it, and a tap gives it to those without, or
 * takes it from all; the stars are the ones all have alike.
 */
@Composable
private fun rememberGroupMark(coordinator: PlaybackCoordinator, items: List<MarkedItem>): ItemMarkState {
    val graph = coordinator.graph
    val snackbar = LocalSnackbar.current
    val targets by produceState(emptyList<MarkedItem>(), graph, items) {
        value = items.map { it.copy(uri = graph.tracks.originOf(it.uri)) }.distinctBy { it.uri }
    }
    val shown by remember(graph) { graph.marks.listed() }.collectAsState(null)
    val marks = shown?.let { listed -> targets.associate { it.uri to listed.of(it) } }.orEmpty()
    val liked = marks.isNotEmpty() && marks.values.all { it.liked }
    // One message for the lot, however many a source refuses.
    fun onRefused(): suspend (Throwable) -> Unit {
        var told = false
        return { failure ->
            if (!told) {
                told = true
                snackbar(errorText(failure).load())
            }
        }
    }
    return ItemMarkState(
        liked = liked,
        rating = marks.values.map { it.stars }.distinct().singleOrNull() ?: 0,
        toggleLike = {
            val refused = onRefused()
            marks.forEach { (uri, mark) -> if (mark.liked == liked) coordinator.setLiked(uri, !liked, refused) }
        },
        rate = { stars ->
            val refused = onRefused()
            marks.forEach { (uri, mark) -> if (mark.stars != stars) graph.marks.setRating(uri, stars, refused) }
        },
        rated = marks.values.any { it.stars > 0 },
    )
}
