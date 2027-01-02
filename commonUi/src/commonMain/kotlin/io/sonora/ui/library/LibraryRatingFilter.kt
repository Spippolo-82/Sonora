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
import io.sonora.core.marks.CoverMark
import io.sonora.core.marks.ListedMarks
import io.sonora.ui.widgets.ListTile
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.AppChip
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
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The marks as the rows show them: a device song's also by the song it is a copy of. */
internal class LibraryMarks(val listed: ListedMarks, private val device: SmartStats) {
    fun of(song: MediaStoreItem): CoverMark = device.markOf(AppSmartSong.Device(song)).let { CoverMark(it.liked, it.rating) }

    fun of(hit: SearchHit): CoverMark = when (val track = hit.track) {
        is LibraryTrack.Local -> of(track.song)
        else -> hit.rated?.let { listed.of(it, hit.liked, hit.stars) } ?: CoverMark()
    }
}

/** The heart and stars of what the Library lists, kept up to date; null until they are read. */
@Composable
internal fun rememberLibraryMarks(graph: AppGraph): State<LibraryMarks?> = produceState(null, graph) {
    graph.marks.listed().map { marks ->
        LibraryMarks(marks, SmartStats(emptyMap(), emptyMap(), marks = graph.songMarks(marks.kept), copies = graph.tracks.copies().entries.associate { (track, file) -> file to track }))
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
        RatingMenu(open, { open = false }, minStars, onMinStars)
    }
}

/** The same filter as a chip, for a row of chips. */
@Composable
internal fun RatingChip(minStars: Int, onMinStars: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AppChip(
            if (minStars > 0) ratingLabel(minStars) else stringResource(Res.string.library_rating),
            selected = minStars > 0,
            icon = if (minStars > 0) Symbols.Filled.Star else Symbols.Outlined.StarBorder,
            trailingIcon = Symbols.Default.KeyboardArrowDown,
        ) { open = true }
        RatingMenu(open, { open = false }, minStars, onMinStars)
    }
}

@Composable
private fun RatingMenu(open: Boolean, onDismiss: () -> Unit, minStars: Int, onMinStars: (Int) -> Unit) {
    AppDropdownMenu(expanded = open, onDismissRequest = onDismiss) {
        (listOf(0) + (5 downTo 1)).forEach { stars ->
            DropdownMenuItem(
                text = { Text(ratingLabel(stars)) },
                leadingIcon = { if (stars == minStars) Icon(Symbols.Default.Check, null, Modifier.size(18.dp)) },
                onClick = {
                    onDismiss()
                    onMinStars(stars)
                },
            )
        }
    }
}

@Composable
internal fun ratingLabel(minStars: Int): String = when (minStars) {
    0 -> stringResource(Res.string.library_rating_any)
    5 -> stringResource(Res.string.library_rating_five)
    else -> pluralStringResource(Res.plurals.library_rating_least, minStars, minStars)
}
