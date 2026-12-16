package io.sonora.ui.playlists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.spi.playlists.MixedPlaylist
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SheetSectionLabel
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.add_to_playlist_new
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.nd_song_count
import io.ymusic.ui.resources.picker_section_recent
import io.ymusic.ui.resources.picker_section_sonora
import io.ymusic.ui.resources.picker_section_source
import io.ymusic.ui.resources.picker_songs_count
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the picker lists: the Sonora playlists, then each source's that the songs can join, by source name. */
private class PickerLists(val sonora: List<MixedPlaylist>, val sources: List<Pair<String, List<CanonicalPlaylist>>>)

/** Draws [adder]'s picker while it is open, and the new-playlist sheet it leads to. */
@Composable
internal fun PlaylistPickerHost(adder: PlaylistAdder) {
    val undo by rememberUpdatedState(LocalUndoSnackbar.current)
    LaunchedEffect(adder) { adder.undoSnackbar = { message, action -> undo(message, action) } }
    val songs = adder.picking ?: return
    var creating by remember(songs) { mutableStateOf(false) }
    if (creating) {
        NewPlaylistSheet(adder, songs, onDismiss = { adder.dismiss() })
    } else {
        PlaylistPickerSheet(adder, songs, onNew = { creating = true })
    }
}

@Composable
private fun PlaylistPickerSheet(adder: PlaylistAdder, songs: PlaylistSongs, onNew: () -> Unit) {
    val graph = adder.graph
    var lists by remember(songs) { mutableStateOf<PickerLists?>(null) }
    LaunchedEffect(songs) { lists = loadLists(adder, songs) }
    val recents = remember(songs) {
        recentTargets(graph).filter {
            when (it) {
                is PlaylistTarget.Sonora -> graph.mixedPlaylists != null
                is PlaylistTarget.Source -> songs.fits(it.playlist)
            }
        }
    }
    val subtitle = songs.items.singleOrNull()?.displayTitle ?: pluralStringResource(Res.plurals.picker_songs_count, songs.items.size, songs.items.size)
    SonoraSheet(onDismiss = adder::dismiss, title = stringResource(Res.string.menu_add_to_playlist), subtitle = subtitle) {
        val sonoraLabel = stringResource(Res.string.picker_section_sonora)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).navigationBarsPadding().padding(bottom = 16.dp)) {
            item("new") { ListTile(stringResource(Res.string.add_to_playlist_new), icon = Symbols.Default.Add, onClick = onNew) }
            if (recents.isNotEmpty()) {
                item("recent-label") { SheetSectionLabel(stringResource(Res.string.picker_section_recent)) }
                items(recents, key = { "recent:" + it.key }) { target ->
                    ListTile(target.name, icon = Symbols.Outlined.History) { adder.pick(target, songs) }
                }
            }
            val loaded = lists
            if (loaded == null) {
                item("loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                return@LazyColumn
            }
            if (loaded.sonora.isNotEmpty()) {
                item("sonora-label") { SheetSectionLabel(sonoraLabel) }
                items(loaded.sonora, key = { "mixed:" + it.id }) { playlist ->
                    ListTile(playlist.name, icon = Symbols.AutoMirrored.Outlined.QueueMusic) {
                        adder.pick(PlaylistTarget.Sonora(playlist.id, playlist.name), songs)
                    }
                }
            }
            loaded.sources.forEach { (source, playlists) ->
                item("label:$source") { SheetSectionLabel(stringResource(Res.string.picker_section_source, source)) }
                items(playlists, key = { "source:" + it.uri }) { playlist ->
                    ListTile(
                        playlist.name,
                        supporting = playlist.trackCount?.let { stringResource(Res.string.nd_song_count, it) },
                        icon = Symbols.AutoMirrored.Outlined.QueueMusic,
                    ) { adder.pick(PlaylistTarget.Source(playlist), songs) }
                }
            }
        }
    }
}

private suspend fun loadLists(adder: PlaylistAdder, songs: PlaylistSongs): PickerLists {
    val graph = adder.graph
    val log = graph.logger?.fork("playlist-picker")
    val sonora = try {
        graph.mixedPlaylists?.playlists().orEmpty()
    } catch (c: CancellationException) {
        throw c
    } catch (e: Exception) {
        log?.log(Logger.Level.WARN, "Sonora playlists failed to list", e)
        emptyList()
    }
    if (songs.commonSource == null) return PickerLists(sonora, emptyList())
    val listed = graph.playlists.sources.playlists()
    val sources = listed.playlists.filter(songs::fits).groupBy { "${it.uri.sourceType}/${it.uri.instanceId}" }.map { (key, playlists) ->
        val source = graph.core.sources[key.substringBefore('/'), key.substringAfter('/')]
        (source?.displayName ?: key) to playlists
    }
    return PickerLists(sonora, sources)
}
