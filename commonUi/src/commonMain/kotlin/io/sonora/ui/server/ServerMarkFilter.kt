package io.sonora.ui.server

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.marks.CoverMark
import io.sonora.core.marks.ListedMarks
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.library.MarkFilter
import io.ymusic.ui.LocalPlayback
import io.ymusic.ui.server.BrowseKind
import kotlinx.coroutines.CancellationException

/** The marks the rows show, kept up to date; null until they are read. */
@Composable
internal fun rememberListedMarks(): ListedMarks? {
    val marks = LocalPlayback.current?.graph?.marks
    return produceState<ListedMarks?>(null, marks) { marks?.listed()?.collect { value = it } }.value
}

/** What the filter leaves of [items], each with the mark [of] reads; nothing until the [marks] are known. */
internal fun <T> MarkFilter.kept(items: List<T>, marks: ListedMarks?, of: T.(ListedMarks) -> CoverMark): List<T> = when {
    !on -> items
    marks == null -> emptyList()
    else -> items.filter { keeps(it.of(marks)) }
}

/** [kept], and [byStars] the highest first, in the list's own order between equals. */
internal fun <T> MarkFilter.arranged(items: List<T>, marks: ListedMarks?, byStars: Boolean, of: T.(ListedMarks) -> CoverMark): List<T> {
    val kept = kept(items, marks, of)
    if (!byStars || marks == null) return kept
    return kept.map { it to it.of(marks).stars }.sortedByDescending { it.second }.map { it.first }
}

/** The part of the user's filter this server's [kind] list cannot answer itself: the stars always, the hearts where it keeps none. */
internal fun MusicServer.narrowedHere(kind: BrowseKind, starred: Boolean, minStars: Int, sort: AlbumSort): MarkFilter = MarkFilter(
    hearts = starred && when (kind) {
        BrowseKind.Albums -> !filtersAlbums && sort != AlbumSort.Starred
        BrowseKind.Songs -> !listsFavoriteSongs
        BrowseKind.Artists -> !starsArtists
    },
    minStars = minStars,
)

/** [LibraryFilter] as far as this server's albums take one. */
internal fun MusicServer.albumFilter(filter: LibraryFilter): LibraryFilter = if (filtersAlbums) filter else LibraryFilter()

/** A list loaded a page at a time, restarted whenever its key changes. */
internal class Paged<T>(val items: MutableList<T>) {
    var end by mutableStateOf(false)
    var loading by mutableStateOf(true)
    var error by mutableStateOf<Throwable?>(null)
    var page by mutableStateOf(0)
    internal var loaded = -1
}

/** [whole] asks for every page at once, as a list narrowed here needs. */
@Composable
internal fun <T> rememberPaged(key: Any, id: (T) -> String, whole: Boolean, load: suspend (start: Int, count: Int) -> List<T>): Paged<T> {
    val paged = remember(key) { Paged(mutableStateListOf<T>()) }
    LaunchedEffect(paged, paged.page, whole) {
        if (paged.end || !whole && paged.loaded == paged.page) return@LaunchedEffect
        paged.loading = true
        paged.error = null
        val count = if (whole) WHOLE_PAGE else MusicServer.PAGE
        val known = paged.items.mapTo(HashSet(), id)
        try {
            do {
                val next = load(paged.items.size, count)
                val fresh = next.filter { known.add(id(it)) }
                paged.items.addAll(fresh)
                paged.end = next.size < count || fresh.isEmpty()
            } while (whole && !paged.end)
            paged.loaded = paged.page
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            paged.error = e
        } finally {
            paged.loading = false
        }
    }
    return paged
}

private const val WHOLE_PAGE = 500
