package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.MediaUri
import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.flow.flowOf

/** What the heart and the stars of one item show and do; a null [liked] or [rating] hides that control. */
internal class ItemMarkState(val liked: Boolean?, val rating: Int?, val toggleLike: () -> Unit, val rate: (Int) -> Unit)

/** The app's playback, for the heart and stars of an item's menu; null where no app is around it, as in a preview. */
internal val LocalPlayback = staticCompositionLocalOf<PlaybackCoordinator?> { null }

/** The heart and stars of [item]; see the [MediaUri] one. */
@Composable
internal fun rememberItemMark(coordinator: PlaybackCoordinator, item: PlayableItem?): ItemMarkState {
    val sources by coordinator.graph.core.sources.activeSources.collectAsStateWithLifecycle()
    return rememberItemMark(coordinator, remember(item, sources) { item?.let(coordinator.graph.tracks::uriOf) })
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
