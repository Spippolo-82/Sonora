package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SortState
import io.ymusic.ui.formatShortDate
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_order_az
import io.ymusic.ui.resources.library_order_best
import io.ymusic.ui.resources.library_order_least
import io.ymusic.ui.resources.library_order_most
import io.ymusic.ui.resources.library_order_newest
import io.ymusic.ui.resources.library_order_oldest
import io.ymusic.ui.resources.library_order_sources
import io.ymusic.ui.resources.library_order_sources_reversed
import io.ymusic.ui.resources.library_order_worst
import io.ymusic.ui.resources.library_order_za
import io.ymusic.ui.resources.library_rating
import io.ymusic.ui.resources.library_sort_artist
import io.ymusic.ui.resources.library_sort_name
import io.ymusic.ui.resources.library_sort_recent_short
import io.ymusic.ui.resources.library_sort_source
import io.ymusic.ui.resources.nd_sort_most_played
import io.ymusic.ui.resources.nd_sort_recent
import io.ymusic.ui.resources.nd_sort_year
import io.ymusic.ui.resources.sort_name
import org.jetbrains.compose.resources.StringResource

/** The merged library's sort keys; their numbers are what [SortState.index] stores. */
internal object MergedSort {
    const val NAME = 0
    const val ARTIST = 1
    const val SOURCE = 2
    const val ADDED = 3
    const val YEAR = 4
    const val PLAYS = 5
    const val RATING = 6
}

internal val MergedSortLabels = listOf(
    Res.string.library_sort_name,
    Res.string.library_sort_artist,
    Res.string.library_sort_source,
    Res.string.nd_sort_recent,
    Res.string.nd_sort_year,
    Res.string.nd_sort_most_played,
    Res.string.library_rating,
)

internal val MergedSortChipLabels = mapOf(MergedSort.ADDED to Res.string.library_sort_recent_short)

/** The sheet's names, whose picked entry says its direction under it. */
internal val MergedSortSheetLabels = mapOf(MergedSort.NAME to Res.string.sort_name)

internal fun mergedSortIcon(index: Int): ImageVector = when (index) {
    MergedSort.ARTIST -> Symbols.Outlined.Person
    MergedSort.SOURCE -> Symbols.Outlined.LibraryMusic
    MergedSort.ADDED -> Symbols.Outlined.NewReleases
    MergedSort.YEAR -> Symbols.Outlined.Album
    MergedSort.PLAYS -> Symbols.Outlined.TrendingUp
    MergedSort.RATING -> Symbols.Outlined.StarBorder
    else -> Symbols.AutoMirrored.Filled.Sort
}

/** Which end of the list comes first, in words. */
internal fun mergedSortDirection(index: Int, descending: Boolean): StringResource = when (index) {
    MergedSort.ADDED, MergedSort.YEAR -> if (descending) Res.string.library_order_newest else Res.string.library_order_oldest
    MergedSort.PLAYS -> if (descending) Res.string.library_order_most else Res.string.library_order_least
    MergedSort.RATING -> if (descending) Res.string.library_order_best else Res.string.library_order_worst
    MergedSort.SOURCE -> if (descending) Res.string.library_order_sources_reversed else Res.string.library_order_sources
    else -> if (descending) Res.string.library_order_za else Res.string.library_order_az
}

internal val MergedSortDescendingFirst = setOf(MergedSort.ADDED, MergedSort.YEAR, MergedSort.PLAYS, MergedSort.RATING)

/** The sorts a kind's list can keep, in the menu's order. */
internal fun mergedSortsFor(kind: SearchKind): List<Int> = when (kind) {
    SearchKind.Albums, SearchKind.Songs -> listOf(MergedSort.NAME, MergedSort.ARTIST, MergedSort.ADDED, MergedSort.YEAR, MergedSort.PLAYS, MergedSort.RATING, MergedSort.SOURCE)
    SearchKind.Artists -> listOf(MergedSort.NAME, MergedSort.ARTIST, MergedSort.RATING, MergedSort.SOURCE)
    else -> listOf(MergedSort.NAME, MergedSort.ARTIST, MergedSort.SOURCE)
}

internal fun SortState.mergedIndex(kind: SearchKind): Int = index.takeIf { it in mergedSortsFor(kind) } ?: MergedSort.NAME

/** [hits] in the order [index] names; an item its source gives no date, year or plays for, or without [stars], comes last either way. */
internal fun sortHits(hits: List<SearchHit>, index: Int, descending: Boolean, sourceOrder: List<String>, stars: (SearchHit) -> Int): List<SearchHit> {
    val byTitle = compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.title }
    fun <T : Comparable<T>> ranked(value: (SearchHit) -> T?): Comparator<SearchHit> {
        val known = compareBy<SearchHit> { value(it) }
        return compareBy<SearchHit> { value(it) == null }.then(if (descending) known.reversed() else known).then(byTitle)
    }
    fun named(comparator: Comparator<SearchHit>) = if (descending) comparator.reversed() else comparator
    return hits.sortedWith(
        when (index) {
            MergedSort.ARTIST -> named(compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.subtitle.orEmpty() }.then(byTitle))
            MergedSort.SOURCE -> named(compareBy { hit: SearchHit -> sourceOrder.indexOf(hit.source) }.then(byTitle))
            MergedSort.ADDED -> ranked { it.addedAt }
            MergedSort.YEAR -> ranked { it.year }
            MergedSort.PLAYS -> ranked { hit -> hit.plays?.takeIf { it > 0 } }
            MergedSort.RATING -> ranked { hit -> stars(hit).takeIf { it > 0 } }
            else -> named(byTitle)
        },
    )
}

/** What a row shows at its end for the sort in use: when it was added, its year. */
@Composable
internal fun sortNote(hit: SearchHit, index: Int): String? = when (index) {
    MergedSort.ADDED -> hit.addedAt?.let { formatShortDate(it) }
    MergedSort.YEAR -> hit.year?.toString()
    else -> null
}
