package io.sonora.ui.playlists.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.playlists.WantedSong
import io.sonora.ui.library.formatDuration
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.playhistory.MixedPlaylistSongs
import io.ymusic.ui.playhistory.MixedRow
import io.ymusic.ui.playhistory.MixedSongPlaylists
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.missing_by_hand
import io.ymusic.ui.resources.missing_by_hand_hint
import io.ymusic.ui.resources.missing_explain
import io.ymusic.ui.resources.missing_found
import io.ymusic.ui.resources.missing_hint
import io.ymusic.ui.resources.missing_hint_off
import io.ymusic.ui.resources.missing_look
import io.ymusic.ui.resources.missing_remove
import io.ymusic.ui.resources.missing_remove_hint
import io.ymusic.ui.resources.missing_retry
import io.ymusic.ui.resources.missing_row
import io.ymusic.ui.resources.missing_row_plain
import io.ymusic.ui.resources.missing_songs
import io.ymusic.ui.resources.missing_still
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Runs an action on a playlist: the code its failure shows, what it was, the action. */
internal typealias PlaylistRun = (code: String, what: String, action: suspend () -> Unit) -> Unit

/** Looks for a playlist's missing songs as it opens, once its songs are read. */
@Composable
internal fun LookForMissingOnOpen(graph: AppGraph, id: Long, songs: MixedPlaylistSongs?) {
    val ready = songs != null
    LaunchedEffect(id, ready) { songs?.let { graph.missingSongs.lookOnOpen(id, it.missing) } }
}

/** How many of the playlist's songs are missing, with the way to look for them now. */
@Composable
internal fun MissingSongsBanner(graph: AppGraph, id: Long, missing: List<WantedSong>, run: PlaylistRun) {
    val retry by remember(graph) { graph.settings.flow(AppSettings.retryMissingSongs) }.collectAsStateWithLifecycle()
    SegmentedList(Modifier.fillMaxWidth().padding(16.dp)) {
        ListTile(
            pluralStringResource(Res.plurals.missing_songs, missing.size, missing.size),
            supporting = stringResource(if (retry) Res.string.missing_hint else Res.string.missing_hint_off),
            icon = Symbols.Outlined.ErrorOutline,
            trailing = {
                if (graph.missingSongs.looking == id) {
                    PageLoadingIndicator()
                } else {
                    LookNowButton(graph, id, missing, run)
                }
            },
        )
    }
}

@Composable
private fun LookNowButton(graph: AppGraph, id: Long, missing: List<WantedSong>, run: PlaylistRun) {
    val snackbar = LocalSnackbar.current
    FilledTonalButton(enabled = graph.missingSongs.looking == null, onClick = { run("E60100", "missing songs could not be looked for") { snackbar(lookAgain(graph, id, missing)) } }) {
        Text(stringResource(Res.string.missing_look))
    }
}

/** Looks for [songs] and says how it went. */
private suspend fun lookAgain(graph: AppGraph, id: Long, songs: List<WantedSong>): String {
    val outcome = graph.missingSongs.lookNow(id, songs)
    val failure = outcome.failures.values.firstOrNull()
    return when {
        outcome.filled > 0 -> getPluralString(Res.plurals.missing_found, outcome.filled, outcome.filled)
        failure != null -> errorText(failure.errorCode() ?: "E60084").load()
        else -> getString(Res.string.missing_still)
    }
}

/** A song no source has, grayed in its place; a tap or its menu opens what can be done about it. */
@Composable
internal fun MissingSongRow(song: WantedSong, onClick: () -> Unit, onRemove: () -> Unit) {
    MediaRow(
        title = song.title,
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        subtitle = if (song.artist.isBlank()) stringResource(Res.string.missing_row_plain) else stringResource(Res.string.missing_row, song.artist),
        lead = MediaRowLead.Art { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 22.dp) },
        dimmed = true,
    ) {
        MoreMenu(
            ItemActions(
                listOf(
                    MenuEntry(stringResource(Res.string.missing_by_hand), Symbols.Outlined.Search, onClick),
                    MenuEntry(stringResource(Res.string.menu_remove_from_playlist), MenuIcons.RemoveFromPlaylist, onRemove),
                ),
            ),
        )
    }
}

/** What can be done about the missing song of [row]: find it by hand, look again, take it out. */
@Composable
internal fun MissingSongSheet(graph: AppGraph, store: MixedSongPlaylists, id: Long, position: Int, row: MixedRow.Missing, run: PlaylistRun, onDismiss: () -> Unit) {
    val song = row.song
    val snackbar = LocalSnackbar.current
    var byHand by remember { mutableStateOf(false) }
    if (byHand) {
        FindByHandSheet(graph, song, onDismiss) { found ->
            onDismiss()
            run("E60100", "a missing song could not be replaced") { store.fill(id, mapOf(song to found.entry())) }
        }
        return
    }
    SonoraSheet(onDismiss, title = song.title, subtitle = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, formatDuration(song.durationMs)).joinToString(" · ").ifEmpty { null }) {
        Text(
            stringResource(Res.string.missing_explain),
            Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            ListTile(stringResource(Res.string.missing_by_hand), supporting = stringResource(Res.string.missing_by_hand_hint), icon = Symbols.Outlined.Search) { byHand = true }
            val places = searchPlaces(graph).filter { it.on }.map { placeLabel(graph, it.key) }.joinToString()
            ListTile(stringResource(Res.string.missing_retry), supporting = places, icon = Symbols.Outlined.Refresh) {
                onDismiss()
                run("E60100", "a missing song could not be looked for") { snackbar(lookAgain(graph, id, listOf(song))) }
            }
            ListTile(stringResource(Res.string.missing_remove), supporting = stringResource(Res.string.missing_remove_hint), icon = Symbols.Outlined.Delete) {
                onDismiss()
                run("E60078", "mixed playlist failed to drop a song") { store.remove(id, position, row) }
            }
        }
    }
}
