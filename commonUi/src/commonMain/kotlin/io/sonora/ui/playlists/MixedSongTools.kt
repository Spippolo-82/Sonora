package io.sonora.ui.playlists

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.sonora.core.playback.canonicalTrack
import io.sonora.ui.library.DrillDownHeader
import io.sonora.ui.library.MarkFilter
import io.sonora.ui.library.RowPick
import io.sonora.ui.library.SongFilterRow
import io.sonora.ui.library.SongPickBar
import io.sonora.ui.library.SongPicks
import io.sonora.ui.library.rememberSongSelection
import io.sonora.ui.library.songsTogether
import io.sonora.ui.server.rememberListedMarks
import io.sonora.ui.sources.pages.SourceActions
import io.sonora.ui.sources.pages.rememberSourceActions
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.MultiSelection
import io.ymusic.ui.MultiSelectionEffects
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.playhistory.MixedPlaylistSongs

/** What the page of a mixed or smart playlist does with its songs: the heart and star that narrow them, and picking several together. */
internal class MixedSongTools(
    private val coordinator: PlaybackCoordinator,
    private val actions: SourceActions,
    private val songs: MixedPlaylistSongs,
    /** What the heart and stars of each song are kept under, by place. */
    val marks: List<MediaUri?>,
    val filter: MarkFilter,
    private val onFilter: (MarkFilter) -> Unit,
    /** The places, among the playable songs, of the ones listed now. */
    val shown: List<Int>,
    val selection: MultiSelection<String>,
) {
    /** The songs listed now, which is what the page plays. */
    val listed: MixedPlaylistSongs = if (filter.on) songs.at(shown) else songs

    val keys: List<String> get() = shown.map(songs::keyAt)

    fun pick(place: Int) = RowPick(selection, songs.keyAt(place))

    @Composable
    fun Header(onBack: () -> Unit, own: List<MenuEntry>) {
        if (!selection.active) {
            val together = if (songs.items.isEmpty()) emptyList() else songsTogether(actions, download(songs.items.indices.toList())) { load(songs) }
            DrillDownHeader("", onBack = onBack, trailing = { MoreMenu(ItemActions(together + own)) })
            return
        }
        val picked = shown.filter { songs.keyAt(it) in selection.selected }
        SongPickBar(coordinator, selection, keys, SongPicks(picked.mapNotNull { marks.getOrNull(it)?.let(::MarkedItem) }, download(picked)) { load(songs.at(picked)) })
    }

    @Composable
    fun FilterRow() = SongFilterRow(if (filter.on) shown.size else songs.rows.size.takeIf { it > 0 } ?: songs.items.size, filter, onFilter)

    private suspend fun load(from: MixedPlaylistSongs) = coordinator.graph.serverRefs.refreshed(from.items, from.serverRefs)

    private fun download(places: List<Int>) = actions.download(places.mapNotNull { place -> marks.getOrNull(place)?.let { songs.items[place].canonicalTrack(it, episode = false) } })
}

private fun MixedPlaylistSongs.keyAt(place: Int) = "$place:${serverRefs.getOrNull(place) ?: items[place].displayTitle}"

private fun MixedPlaylistSongs.at(places: List<Int>) = MixedPlaylistSongs(name, places.map(items::get), places.map(serverRefs::getOrNull))

/** The [MixedSongTools] of the [page] listing [songs]; the songs start [above] the list's first rows. */
@Composable
internal fun rememberMixedSongTools(graph: AppGraph, coordinator: PlaybackCoordinator, page: Any, songs: MixedPlaylistSongs, listState: LazyListState, above: Int): MixedSongTools {
    val episodes by graph.episodeFiles.collectAsState()
    val marks by produceState(emptyList<MediaUri?>(), graph, songs, episodes) {
        value = songs.items.mapIndexed { place, item ->
            (songs.serverRefs.getOrNull(place)?.let(SourceTracks::uriOfRef) ?: graph.markUriOf(item))?.let { graph.tracks.originOf(it) }
        }
    }
    val kept = rememberListedMarks()
    var filter by remember(page) { mutableStateOf(MarkFilter()) }
    val shown = remember(songs, marks, kept, filter) {
        songs.items.indices.filter { place -> !filter.on || marks.getOrNull(place)?.let { uri -> kept?.let { filter.keeps(it.of(uri, null, null)) } } == true }
    }
    val keys = remember(songs, shown) { shown.map(songs::keyAt) }
    val selection = rememberSongSelection(page, keys)
    MultiSelectionEffects(selection, keys) { index ->
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == above + index }) listState.scrollToItem(above + index)
    }
    return MixedSongTools(coordinator, rememberSourceActions(graph, coordinator), songs, marks, filter, { filter = it }, shown, selection)
}
