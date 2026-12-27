package io.sonora.feature.tags

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.TrackTags
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.tag_album
import io.sonora.feature.tags.resources.tag_album_artist
import io.sonora.feature.tags.resources.tag_artist
import io.sonora.feature.tags.resources.tag_back
import io.sonora.feature.tags.resources.tag_details_field
import io.sonora.feature.tags.resources.tag_details_found
import io.sonora.feature.tags.resources.tag_details_hint
import io.sonora.feature.tags.resources.tag_details_now
import io.sonora.feature.tags.resources.tag_details_pick
import io.sonora.feature.tags.resources.tag_details_same
import io.sonora.feature.tags.resources.tag_details_title
import io.sonora.feature.tags.resources.tag_details_use
import io.sonora.feature.tags.resources.tag_empty_only
import io.sonora.feature.tags.resources.tag_empty_only_hint
import io.sonora.feature.tags.resources.tag_genre
import io.sonora.feature.tags.resources.tag_lookup_none
import io.sonora.feature.tags.resources.tag_title
import io.sonora.feature.tags.resources.tag_track
import io.sonora.feature.tags.resources.tag_year
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The songs MusicBrainz found; the one tapped goes on to [CompareDetailsDialog]. */
@Composable
internal fun DetailsSearchDialog(search: OnlineSearch<List<LookupMatch>>, onPick: (LookupMatch) -> Unit, onBack: () -> Unit) {
    val widgets = SonoraTheme.widgets
    OnlineSearchDialog(
        search,
        title = stringResource(Res.string.tag_details_title),
        hint = stringResource(Res.string.tag_details_hint),
        fieldLabel = stringResource(Res.string.tag_details_field),
        busy = false,
        onBack = onBack,
    ) { matches ->
        if (matches.isEmpty()) {
            SonoraTheme.pages.PageNotice(SearchIcon, stringResource(Res.string.tag_lookup_none), null, null, Modifier.fillMaxWidth())
        } else {
            widgets.SegmentedList(Modifier.padding(horizontal = 16.dp)) {
                matches.forEach { match ->
                    val tags = match.tags
                    val detail = listOf(tags.artist, tags.album, tags.year).filter { it.isNotBlank() }.joinToString(" · ")
                    widgets.ListTile(tags.title, detail, null, { widgets.ListTileChevron() }) { onPick(match) }
                }
            }
        }
    }
}

private enum class DetailField(val label: StringResource, val of: (TrackTags) -> String, val put: TrackTags.(String) -> TrackTags) {
    Title(Res.string.tag_title, TrackTags::title, { copy(title = it) }),
    Artist(Res.string.tag_artist, TrackTags::artist, { copy(artist = it) }),
    Album(Res.string.tag_album, TrackTags::album, { copy(album = it) }),
    AlbumArtist(Res.string.tag_album_artist, TrackTags::albumArtist, { copy(albumArtist = it) }),
    Year(Res.string.tag_year, TrackTags::year, { copy(year = it) }),

    // A record's side ("A3") is no track number.
    Track(Res.string.tag_track, { tags -> tags.track.takeIf { n -> n.all { it in '0'..'9' } }.orEmpty() }, { copy(track = it) }),
    Genre(Res.string.tag_genre, TrackTags::genre, { copy(genre = it) }),
}

/** [found]'s details beside [current]'s, to tick the ones to take; [guessed] is a title no one wrote, such as a file name. */
@Composable
internal fun CompareDetailsDialog(current: TrackTags, guessed: String?, found: TrackTags, onUse: (TrackTags) -> Unit, onBack: () -> Unit) {
    val widgets = SonoraTheme.widgets
    val offered = remember(found) { DetailField.entries.filter { it.of(found).isNotBlank() } }
    val different = remember(found, current) { offered.filter { it.of(found) != it.of(current) }.toSet() }
    val empty = remember(found, current) {
        different.filter { it.of(current).isBlank() || (it == DetailField.Title && current.title == guessed) }.toSet()
    }
    var emptyOnly by remember(found) { mutableStateOf(true) }
    var picked by remember(found) { mutableStateOf(empty) }
    val scroll = rememberScrollState()
    widgets.BarDialog(
        title = stringResource(Res.string.tag_details_found),
        onDismiss = onBack,
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            widgets.SecondaryButton(stringResource(Res.string.tag_back), enabled = true, onClick = onBack)
            widgets.PrimaryButton(pluralStringResource(Res.plurals.tag_details_use, picked.size, picked.size), enabled = picked.isNotEmpty()) {
                onUse(picked.fold(current) { tags, field -> field.put(tags, field.of(found)) })
            }
        },
    ) {
        Column(Modifier.verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 8.dp)) {
            widgets.SegmentedList(Modifier) {
                widgets.ToggleTile(
                    stringResource(Res.string.tag_empty_only),
                    stringResource(Res.string.tag_empty_only_hint),
                    null,
                    checked = emptyOnly,
                    enabled = true,
                ) { on ->
                    emptyOnly = on
                    picked = if (on) empty else different
                }
            }
            widgets.SectionLabel(stringResource(Res.string.tag_details_pick))
            widgets.SegmentedList(Modifier) {
                offered.forEach { field ->
                    val mine = field.of(current)
                    widgets.CheckTile(
                        title = field.of(found),
                        overline = stringResource(field.label),
                        supporting = when {
                            field !in different -> stringResource(Res.string.tag_details_same)
                            mine.isNotBlank() -> stringResource(Res.string.tag_details_now, mine)
                            else -> null
                        },
                        checked = field in picked,
                        enabled = field in different,
                    ) { on ->
                        picked = if (on) picked + field else picked - field
                        if (on && field !in empty) emptyOnly = false
                    }
                }
            }
        }
    }
}
