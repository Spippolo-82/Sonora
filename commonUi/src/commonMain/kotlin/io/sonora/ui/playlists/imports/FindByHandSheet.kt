package io.sonora.ui.playlists.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.spi.playlists.WantedSong
import io.sonora.ui.library.formatDuration
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.ArtImage
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_find
import io.ymusic.ui.resources.missing_by_hand
import io.ymusic.ui.resources.missing_by_hand_hint
import io.ymusic.ui.resources.missing_no_hits
import io.ymusic.ui.serverIconOf
import io.ymusic.ui.sourceIcon
import org.jetbrains.compose.resources.stringResource

/** The user looks for [song] in every place and picks the right one. */
@Composable
internal fun FindByHandSheet(graph: AppGraph, song: WantedSong, onDismiss: () -> Unit, onPick: (FoundSong) -> Unit) {
    var text by remember { mutableStateOf(listOf(mainArtist(song.artist), song.title).joinToString(" ").trim()) }
    var query by remember { mutableStateOf(text) }
    var hits by remember { mutableStateOf<List<FoundSong>?>(null) }
    var failures by remember { mutableStateOf<Map<String, Throwable>>(emptyMap()) }
    LaunchedEffect(query) {
        hits = null
        val finder = SongFinder(graph, searchPlaces(graph).filter { it.on }.map { it.key }, graph.logger?.fork("find-by-hand"))
        hits = finder.search(query)
        failures = finder.failures
    }
    val search = { if (text.isNotBlank()) query = text.trim() }
    SonoraSheet(onDismiss, title = stringResource(Res.string.missing_by_hand), subtitle = listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" · ")) {
        AppTextField(
            text,
            onValueChange = { text = it },
            label = stringResource(Res.string.missing_by_hand_hint),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            trailingIcon = { IconButton(onClick = search) { Icon(Symbols.Default.Search, stringResource(Res.string.import_find)) } },
        )
        val found = hits
        LazyColumn(Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 480.dp)) {
            if (found == null) {
                item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                return@LazyColumn
            }
            items(failures.entries.toList()) { (place, error) ->
                Text(
                    failureLine(graph, place, error),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (found.isEmpty()) {
                item { Text(stringResource(Res.string.missing_no_hits), Modifier.padding(24.dp), style = MaterialTheme.typography.bodyMedium) }
            }
            items(found) { hit ->
                MediaRow(
                    title = hit.item.displayTitle,
                    modifier = Modifier.clickable(role = Role.Button) { onPick(hit) },
                    subtitle = hit.item.displaySubtitle,
                    lead = MediaRowLead.Art { shape -> ArtImage(hit.item.displayThumbnailUrl, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) } },
                    sourceIcon = sourceIcon(hit.item, serverIconOf(graph, hit.serverRef)),
                    duration = formatDuration(hit.item.durationMs),
                )
            }
        }
    }
}
