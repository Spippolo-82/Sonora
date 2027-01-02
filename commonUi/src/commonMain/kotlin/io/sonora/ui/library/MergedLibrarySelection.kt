package io.sonora.ui.library

import androidx.compose.runtime.Composable
import io.sonora.core.marks.MarkedItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.toLocalMedia

/** The Library's [SongPickBar] over the songs of [hits], in the chips' place: every source's together. */
@Composable
internal fun LibrarySelectionBar(graph: AppGraph, coordinator: PlaybackCoordinator, selection: MultiSelection<String>, hits: List<SearchHit>) {
    val songs = hits.filter { it.track != null }
    val picked = songs.filter { it.key in selection.selected }
    val play = rememberLibraryPlayer(graph, coordinator, picked)
    val picks = SongPicks(
        marks = picked.mapNotNull { it.marked(graph) },
        download = libraryDownloadAll(graph, coordinator, picked),
        play = { play(0, null) },
    ) { libraryItems(picked, graph) }
    SongPickBar(coordinator, selection, songs.map { it.key }, picks)
}

private fun SearchHit.marked(graph: AppGraph): MarkedItem? = when (val song = track) {
    is LibraryTrack.Local -> graph.markUriOf(song.song.toLocalMedia())?.let(::MarkedItem)
    else -> rated?.let { MarkedItem(it, liked, stars) }
}
