package io.sonora.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.CoverMark
import io.sonora.core.model.MediaUri
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.SortOption
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_favorites_only
import io.ymusic.ui.resources.library_rating
import io.ymusic.ui.resources.n_songs
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A list narrowed to what has a heart, at least [minStars] stars, or both. */
@Immutable
internal data class MarkFilter(val hearts: Boolean = false, val minStars: Int = 0) {
    val on: Boolean get() = hearts || minStars > 0

    fun keeps(mark: CoverMark): Boolean = (!hearts || mark.liked) && mark.stars >= minStars
}

/** The device Library's [MarkFilter] and the marks it reads, null until they are known. */
@Immutable
internal class DeviceMarkFilter(val filter: MarkFilter, val onFilter: (MarkFilter) -> Unit, private val marks: LibraryMarks?) {
    val on: Boolean get() = filter.on

    fun keeps(song: MediaStoreItem): Boolean = !on || marks?.let { filter.keeps(it.of(song)) } == true

    fun starsOf(song: MediaStoreItem): Int = marks?.of(song)?.stars ?: 0

    fun starsOf(uri: MediaUri?): Int = uri?.let { marks?.listed?.of(it, null, null) }?.stars ?: 0

    /** For an album or artist, kept under [uri]; null for one without a name. */
    fun keeps(uri: MediaUri?): Boolean = !on || uri != null && marks?.let { filter.keeps(it.listed.of(uri, null, null)) } == true
}

/** [page] starts one of its own, with no filter on. */
@Composable
internal fun rememberDeviceMarkFilter(graph: AppGraph, page: Any? = null): DeviceMarkFilter {
    var hearts by rememberSaveable(page) { mutableStateOf(false) }
    var minStars by rememberSaveable(page) { mutableStateOf(0) }
    val marks by rememberLibraryMarks(graph)
    return remember(page, hearts, minStars, marks) {
        DeviceMarkFilter(
            MarkFilter(hearts, minStars),
            {
                hearts = it.hearts
                minStars = it.minStars
            },
            marks,
        )
    }
}

/** The order by stars, the highest first when descending; what has none comes last either way. */
internal fun <T> ratingOrder(name: (T) -> String, stars: (T) -> Int): SortOption<T> = SortOption(Res.string.library_rating, { _, _ -> 0 }) { items, descending ->
    items.map { it to stars(it) }
        .sortedWith(compareBy<Pair<T, Int>>({ it.second == 0 }, { if (descending) -it.second else it.second }).thenBy { name(it.first).lowercase() })
        .map { it.first }
}

@Composable
internal fun rememberSongSorts(marked: DeviceMarkFilter): List<SortOption<MediaStoreItem>> =
    remember(marked) { songSortOptions + ratingOrder({ it.title }, marked::starsOf) }

/** Over a list of songs: how many it shows, the heart and star that narrow it, then its [order]. */
@Composable
internal fun SongFilterRow(count: Int, filter: MarkFilter, onFilter: (MarkFilter) -> Unit, hearts: Boolean = true, order: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().height(LibrarySubToolbarHeight).padding(start = 16.dp, end = if (order == null) 16.dp else 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            pluralStringResource(Res.plurals.n_songs, count, count),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        MarkFilterButtons(filter, onFilter, hearts)
        order?.invoke()
    }
}

/** The heart and the star of a [MarkFilter], for a row beside the order; no heart where the source keeps none. */
@Composable
internal fun MarkFilterButtons(filter: MarkFilter, onFilter: (MarkFilter) -> Unit, hearts: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hearts) FavoritesOnlyButton(filter.hearts) { onFilter(filter.copy(hearts = it)) }
        LibraryRatingButton(filter.minStars) { onFilter(filter.copy(minStars = it)) }
    }
}

@Composable
internal fun FavoritesOnlyButton(on: Boolean, onChange: (Boolean) -> Unit) {
    FilledTonalIconToggleButton(on, onChange, Modifier.size(36.dp)) {
        Icon(
            if (on) Symbols.Filled.Favorite else Symbols.Outlined.FavoriteBorder,
            stringResource(Res.string.library_favorites_only),
            Modifier.size(20.dp),
        )
    }
}
