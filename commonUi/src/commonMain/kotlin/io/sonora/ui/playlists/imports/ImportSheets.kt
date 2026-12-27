package io.sonora.ui.playlists.imports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.ListTileIcon
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ChecklistStyle
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.DialogSecondaryButton
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.ReorderableChecklist
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.import_apple_hint
import io.ymusic.ui.resources.import_apple_step1
import io.ymusic.ui.resources.import_apple_step2
import io.ymusic.ui.resources.import_apple_step3
import io.ymusic.ui.resources.import_choose_file
import io.ymusic.ui.resources.import_device
import io.ymusic.ui.resources.import_device_hint
import io.ymusic.ui.resources.import_file_hint
import io.ymusic.ui.resources.import_from
import io.ymusic.ui.resources.import_open_spotify
import io.ymusic.ui.resources.import_order
import io.ymusic.ui.resources.import_privacy
import io.ymusic.ui.resources.import_search_songs
import io.ymusic.ui.resources.import_spotify_hint
import io.ymusic.ui.resources.import_spotify_step1
import io.ymusic.ui.resources.import_spotify_step2
import io.ymusic.ui.resources.import_spotify_step3
import io.ymusic.ui.resources.import_subtitle
import io.ymusic.ui.resources.import_title
import io.ymusic.ui.resources.import_what
import io.ymusic.ui.resources.n_songs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val SPOTIFY_PRIVACY_PAGE = "https://www.spotify.com/account/privacy/"

/** From where to import to what to look for: the sheets, one after the other, until [onStarted] or [onDismiss]. */
@Composable
internal fun PlaylistImportSheets(graph: AppGraph, onDeviceApps: (() -> Unit)?, onStarted: () -> Unit, onDismiss: () -> Unit) {
    val import = graph.playlistImport
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var guide by remember { mutableStateOf<ImportOrigin?>(null) }
    fun choose(origin: ImportOrigin) {
        scope.launch { import.readFile(origin)?.let { snackbar(it.load()) } }
    }
    val offered = import.offered
    val from = guide
    val close = {
        import.dismissOffered()
        onDismiss()
    }
    when {
        offered != null -> WhatToImportSheet(graph, offered, close) { picked ->
            import.start(picked)
            onStarted()
        }
        from != null -> GuideSheet(from, reading = import.reading, onChoose = { choose(from) }, onDismiss = close)
        else -> ImportSourceSheet(
            onPick = { origin -> if (origin == ImportOrigin.File) choose(origin) else guide = origin },
            onDeviceApps = onDeviceApps,
            onDismiss = close,
        )
    }
}

@Composable
private fun ImportSourceSheet(onPick: (ImportOrigin) -> Unit, onDeviceApps: (() -> Unit)?, onDismiss: () -> Unit) {
    SonoraSheet(onDismiss, title = stringResource(Res.string.import_title), subtitle = stringResource(Res.string.import_subtitle)) {
        SegmentedList(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
            ImportOrigin.entries.forEach { origin ->
                val hint = when (origin) {
                    ImportOrigin.Spotify -> Res.string.import_spotify_hint
                    ImportOrigin.AppleMusic -> Res.string.import_apple_hint
                    ImportOrigin.File -> Res.string.import_file_hint
                }
                ListTile(stringResource(origin.label), supporting = stringResource(hint), icon = origin.icon, trailing = { ListTileChevron() }) { onPick(origin) }
            }
            if (onDeviceApps != null) {
                ListTile(
                    stringResource(Res.string.import_device),
                    supporting = stringResource(Res.string.import_device_hint),
                    icon = Symbols.Outlined.PhoneAndroid,
                    trailing = { ListTileChevron() },
                    onClick = onDeviceApps,
                )
            }
        }
    }
}

/** How to get the file out of [origin], then the picker. */
@Composable
private fun GuideSheet(origin: ImportOrigin, reading: Boolean, onChoose: () -> Unit, onDismiss: () -> Unit) {
    val links = LocalUriHandler.current
    val service = stringResource(origin.label)
    val steps = if (origin == ImportOrigin.Spotify) {
        listOf(Res.string.import_spotify_step1, Res.string.import_spotify_step2, Res.string.import_spotify_step3)
    } else {
        listOf(Res.string.import_apple_step1, Res.string.import_apple_step2, Res.string.import_apple_step3)
    }
    SonoraSheet(
        onDismiss,
        title = stringResource(Res.string.import_from, service),
        actions = {
            if (origin == ImportOrigin.Spotify) {
                DialogSecondaryButton(stringResource(Res.string.import_open_spotify)) { links.openUri(SPOTIFY_PRIVACY_PAGE) }
            }
            DialogPrimaryButton(stringResource(Res.string.import_choose_file), enabled = !reading, onClick = onChoose)
        },
    ) {
        Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            steps.forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(Modifier.size(32.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Text(stringResource(step), Modifier.weight(1f).padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        SegmentedList(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Symbols.Outlined.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(Res.string.import_privacy, service), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Which of the file's playlists to import, and where to look for their songs. */
@Composable
internal fun WhatToImportSheet(graph: AppGraph, offered: List<ImportList>, onDismiss: () -> Unit, onSearch: (List<ImportList>) -> Unit) {
    val scope = rememberCoroutineScope()
    var picked by remember(offered) { mutableStateOf(offered.indices.toSet()) }
    var places by remember { mutableStateOf(searchPlaces(graph)) }
    val lists = offered.filterIndexed { index, _ -> index in picked }
    val songs = remember(lists) { lists.flatMap { it.songs }.toSet().size }
    SonoraSheet(
        onDismiss,
        title = stringResource(Res.string.import_what),
        actions = {
            DialogPrimaryButton(
                pluralStringResource(Res.plurals.import_search_songs, songs, songs),
                enabled = lists.isNotEmpty() && places.any { it.on },
                onClick = {
                    // The search reads the places back from the settings.
                    scope.launch {
                        saveSearchPlaces(graph, places)
                        onSearch(lists)
                    }
                },
            )
        },
    ) {
        ReorderableChecklist(
            entries = places,
            key = { it.key },
            shown = { it.on },
            withShown = { place, on -> place.copy(on = on) },
            onChange = { places = it },
            modifier = Modifier.weight(1f, fill = false).padding(horizontal = 16.dp),
            style = ChecklistStyle.Switch,
            header = {
                Column {
                    offered.forEachIndexed { index, list ->
                        PickRow(list, checked = index in picked) { on -> picked = if (on) picked + index else picked - index }
                    }
                    SheetSectionLabel(stringResource(Res.string.import_order))
                }
            },
        ) { place -> PlaceLabel(graph, place) }
    }
}

@Composable
private fun RowScope.PlaceLabel(graph: AppGraph, place: SearchPlace) {
    Row(Modifier.weight(1f).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        ListTileIcon(placeIcon(graph, place.key))
        Text(placeLabel(graph, place.key), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PickRow(list: ImportList, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListTile(
        list.name,
        modifier = Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
        supporting = pluralStringResource(Res.plurals.n_songs, list.songs.size, list.songs.size),
        icon = Symbols.AutoMirrored.Outlined.QueueMusic,
        trailing = { Checkbox(checked = checked, onCheckedChange = null) },
    )
}
