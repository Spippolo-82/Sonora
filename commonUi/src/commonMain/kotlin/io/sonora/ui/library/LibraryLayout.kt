package io.sonora.ui.library

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.mediastore.model.Playlist
import io.ymusic.mediastore.model.PlaylistItemDetail
import io.ymusic.ui.SortOption
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.sort_date_added
import io.ymusic.ui.resources.sort_date_created
import io.ymusic.ui.resources.sort_last_added
import io.ymusic.ui.resources.sort_manual
import io.ymusic.ui.resources.sort_name
import io.ymusic.ui.resources.sort_track_number
import io.ymusic.ui.resources.sort_type

/** The width at/above which the Library's browse grids appear (below it, a single-column list). The
 *  Library sets its own breakpoint rather than borrowing the Discover video feed's. */
internal val LibraryGridMinWidth = 480.dp

/** A library grid's side padding; with a card's own 6dp it puts card content on the 16dp inset. */
internal val LibraryGridPadding = 10.dp

/** Full width plus [padding] on each side, for a full-span grid row that carries its own 16dp inset. */
internal fun Modifier.bleedGridPadding(padding: Dp = LibraryGridPadding): Modifier = layout { measurable, constraints ->
    val bleed = padding.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = 2 * bleed))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
}

/** The fixed height of a tab's sub-toolbar band — the sort/scan/breadcrumb toolbar and the drill-down
 *  back-row all use it, with their content vertically centered, so any element's center sits at the
 *  same Y whether you're at the list level or the detail level (nothing jumps on drill-in). Fixed
 *  rather than wrap-content because the pill / chip / icon-button children have slightly different
 *  intrinsic heights. */
internal val LibrarySubToolbarHeight = 48.dp

/** Library grids size cards by a MAXIMUM width, not an adaptive minimum: the fewest columns that
 *  keep every card ≤ this width, so cards shrink toward the next column instead of ballooning toward
 *  double the minimum, and the column count climbs one at a time (no 2→4 jump). */
private val LibraryCardMaxWidth = 176.dp

internal fun libraryGridColumns(width: androidx.compose.ui.unit.Dp): Int {
    val avail = (width - 20.dp).coerceAtLeast(0.dp) // the grid's 10dp side padding
    return kotlin.math.ceil(avail / LibraryCardMaxWidth).toInt().coerceAtLeast(2)
}

/** A song row wants a comfortable list width (thumb + title + artist), so — unlike the cards — it's
 *  sized by a MINIMUM width: fit as many songs a row as keep each at least this wide, dropping to a
 *  single full-width song when there's only room for one, rather than cramming two narrow ones. So
 *  at the tightest grid (3 folder columns) a song is full width, then splits as the screen grows. */
internal val LibrarySongMinWidth = 360.dp

internal fun librarySongColumns(width: androidx.compose.ui.unit.Dp): Int {
    val avail = (width - 20.dp).coerceAtLeast(0.dp)
    return (avail / LibrarySongMinWidth).toInt().coerceAtLeast(1)
}

// ---- per-tab sort options (label order is shared where two lists sort together) ----

/** The index of the track number in [songSortOptions]. */
internal const val TRACK_NUMBER_SORT = 3

/** Songs, and the songs shown in the Folders tab: name / date added / audio-before-video / track number. */
internal val songSortOptions = listOf(
    SortOption<MediaStoreItem>(Res.string.sort_name, compareBy { it.title.lowercase() }),
    SortOption(Res.string.sort_date_added, compareBy { it.createdAt }),
    SortOption(Res.string.sort_type, compareBy({ if (it.videoCodec != null) 1 else 0 }, { it.title.lowercase() })),
    SortOption(Res.string.sort_track_number, compareBy({ it.trackNumber == null }, { it.trackNumber }, { it.title.lowercase() })),
)

/** Folders in the Folders tab — Name / date added, sharing the tab's one sort control with the
 *  folder's songs ([songSortOptions]). Its label order is the prefix of [songSortOptions], so the
 *  shared index stays valid for both; folders have no Type distinction, so Type is left off here
 *  (the control never offers an index past date-added). */
internal val folderSortOptions = listOf(
    SortOption<MediaStoreBucket>(Res.string.sort_name, compareBy { it.displayName.lowercase() }),
    SortOption(Res.string.sort_date_added, compareBy { it.createdAt }),
)

/** Playlist browse rows (playlist + its song count). */
internal val playlistSortOptions = listOf(
    SortOption<Pair<Playlist, Int>>(Res.string.sort_name, compareBy { it.first.name.lowercase() }),
    SortOption(Res.string.sort_date_created, compareBy { it.first.createdAt }),
)

/** The songs inside a USER playlist: the playlist's own order (default; [PLAYLIST_MANUAL_SORT], set in
 *  the arrange dialog), by when they were added, or by name. The system playlists (Recent play / Top
 *  tracks) keep their intrinsic order and offer no sort. */
internal val playlistSongSortOptions = listOf(
    SortOption<PlaylistItemDetail>(Res.string.sort_last_added, compareBy { it.addedAt }),
    SortOption(Res.string.sort_name, compareBy { it.mediaItem.title.lowercase() }),
    SortOption(Res.string.sort_manual, { _, _ -> 0 }, directional = false),
)

/** Last, so the indices 4.0.10 persisted under "playlist.songs" keep their meaning. */
internal const val PLAYLIST_MANUAL_SORT = 2

/** Artist / album / genre groups (name + member songs); "date created" = the group's earliest add. */
internal val groupSortOptions = listOf(
    SortOption<Pair<String, List<MediaStoreItem>>>(Res.string.sort_name, compareBy { it.first.lowercase() }),
    SortOption(Res.string.sort_date_created, compareBy { it.second.minOfOrNull { m -> m.createdAt } ?: 0L }),
)
