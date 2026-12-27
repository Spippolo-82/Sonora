package io.sonora.ui.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.marks.SourceMarks
import io.sonora.ui.widgets.ListTile
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSmartSong
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SmartStats
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_rating
import io.ymusic.ui.resources.library_rating_any
import io.ymusic.ui.resources.library_rating_five
import io.ymusic.ui.resources.library_rating_least
import io.ymusic.ui.server.RatingStars
import io.ymusic.ui.starsOr
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How many stars a listed item has, as its menu shows them, kept up to date while [on]; null until they are read. */
@Composable
internal fun rememberLibraryStars(graph: AppGraph, on: Boolean): State<((SearchHit) -> Int)?> = produceState(null, graph, on) {
    if (!on) {
        value = null
        return@produceState
    }
    graph.marks.changes().map { marks ->
        val stats = SmartStats(emptyMap(), emptyMap(), marks = marks, copies = graph.tracks.copies().entries.associate { (track, file) -> file to track })
        val stars: (SearchHit) -> Int = { hit ->
            when (val track = hit.track) {
                is LibraryTrack.Local -> stats.markOf(AppSmartSong.Device(track.song)).rating
                else -> hit.rated?.let { marks[SourceMarks.keyOf(it)].starsOr(hit.stars) } ?: 0
            }
        }
        stars
    }.collect { value = it }
}

/** The fewest stars listed, for a sheet: five stars to tap, the one already picked taking the filter off. */
@Composable
internal fun LibraryRatingTile(minStars: Int, onMinStars: (Int) -> Unit) {
    Column {
        ListTile(stringResource(Res.string.library_rating), supporting = ratingLabel(minStars), icon = Symbols.Outlined.StarBorder)
        RatingStars(minStars, onMinStars, Modifier.padding(start = 64.dp, bottom = 12.dp))
    }
}

/** The same filter as a button of a wide window's toolbar, with its menu. */
@Composable
internal fun LibraryRatingButton(minStars: Int, onMinStars: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconToggleButton(minStars > 0, { open = true }, Modifier.size(36.dp)) {
            Icon(if (minStars > 0) Symbols.Filled.Star else Symbols.Outlined.StarBorder, stringResource(Res.string.library_rating) + ": " + ratingLabel(minStars), Modifier.size(20.dp))
        }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            (listOf(0) + (5 downTo 1)).forEach { stars ->
                DropdownMenuItem(
                    text = { Text(ratingLabel(stars)) },
                    leadingIcon = { if (stars == minStars) Icon(Symbols.Default.Check, null, Modifier.size(18.dp)) },
                    onClick = {
                        open = false
                        onMinStars(stars)
                    },
                )
            }
        }
    }
}

@Composable
internal fun ratingLabel(minStars: Int): String = when (minStars) {
    0 -> stringResource(Res.string.library_rating_any)
    5 -> stringResource(Res.string.library_rating_five)
    else -> pluralStringResource(Res.plurals.library_rating_least, minStars, minStars)
}
