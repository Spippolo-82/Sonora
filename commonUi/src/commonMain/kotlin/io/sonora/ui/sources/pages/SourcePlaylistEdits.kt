package io.sonora.ui.sources.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.CanonicalPlaylist
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.PlaylistRulesCapability
import io.sonora.core.spi.PlaylistTrackRemovalCapability
import io.sonora.ui.library.LibraryPlaylistEditDialogs
import io.sonora.ui.library.LibraryPlaylistEdits
import io.sonora.ui.library.PlaylistEdit
import io.sonora.ui.server.with
import io.sonora.ui.sources.menuKeyOf
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.LocalUndoSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.playlistsChanged
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_remove_from_playlist
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.playlist_song_removed
import io.ymusic.ui.resources.smart_edit
import io.ymusic.ui.resources.smart_server_foreign
import io.ymusic.ui.server.ServerSmartPlaylistEditor
import io.ymusic.ui.server.SmartRules
import io.ymusic.ui.server.suggestions
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The edits [playlist]'s source allows on its page; [version] moves on once its songs changed. */
@Stable
internal class SourcePlaylistEdits(
    private val page: SourcePage,
    private val playlist: CanonicalPlaylist,
    val actions: SourceActions,
    private val state: PlaylistEditState,
    private val showUndo: (String, () -> Unit) -> Unit,
    private val snackbar: (String) -> Unit,
    private val removeLabel: String,
) {
    private val graph = page.graph
    private val removal = page.offered<PlaylistTrackRemovalCapability>()?.takeIf { playlist.capabilities.canAddTracks }
    private val rules = page.offered<PlaylistRulesCapability>()?.takeIf { playlist.capabilities.isSmart && it.editsRules }

    val version: Int get() = state.version

    @Composable
    fun entries(): List<MenuEntry> {
        val edit = edit()
        return listOfNotNull(
            rules?.let { MenuEntry(stringResource(Res.string.smart_edit), MenuIcons.Edit) { openRules(it) } },
            edit?.rename?.let { MenuEntry(stringResource(Res.string.menu_rename), MenuIcons.Rename) { state.dialogs.renaming = edit } },
            edit?.delete?.let { MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { state.dialogs.deleting = edit } },
        )
    }

    /** [menu] of the song at [index], with its removal where the source takes single songs out. */
    fun songMenu(menu: ItemActions, index: Int, track: CanonicalTrack): ItemActions {
        val from = removal ?: return menu
        return menu.with(listOf(MenuEntry(removeLabel, MenuIcons.RemoveFromPlaylist) { remove(from, index, track) }))
    }

    @Composable
    fun Dialogs() {
        LibraryPlaylistEditDialogs(graph, state.dialogs, onChanged = {})
        val source = rules ?: return
        val editing = state.rules ?: return
        ServerSmartPlaylistEditor(
            initialName = playlist.name,
            initial = editing,
            values = { key -> suggestions(key, graph.logger, source::ruleValues) },
            onDismiss = { state.rules = null },
        ) { name, edited ->
            state.rules = null
            actions.run("save a playlist's rules") {
                val saved = source.savePlaylistRules(playlist.uri, name, edited.toJson())
                songsChanged()
                page.onEdited(saved)
            }
        }
    }

    private fun edit(): PlaylistEdit? {
        val allowed = playlistEdit(graph.core.sources, playlist) ?: return null
        return PlaylistEdit(
            allowed.name,
            allowed.rename?.let { rename ->
                { name ->
                    rename(name)
                    listChanged()
                    page.onEdited(playlist.copy(name = name))
                }
            },
            allowed.delete?.let { delete ->
                {
                    delete()
                    listChanged()
                    page.onBack()
                }
            },
        )
    }

    private fun openRules(source: PlaylistRulesCapability) = actions.run("read a playlist's rules") {
        val read = source.playlistRules(playlist.uri)?.let(SmartRules::parse)
        if (read == null) snackbar(getString(Res.string.smart_server_foreign)) else state.rules = read
    }

    private fun remove(source: PlaylistTrackRemovalCapability, index: Int, track: CanonicalTrack) = actions.run("remove a song from a playlist") {
        source.removeTrack(playlist.uri, index)
        songsChanged()
        showUndo(getString(Res.string.playlist_song_removed)) {
            actions.run("put a song back in a playlist", within = graph.processScope) {
                source.insertTrack(playlist.uri, index, track.uri)
                songsChanged()
            }
        }
    }

    private fun songsChanged() {
        state.version++
        listChanged()
    }

    private fun listChanged() {
        menuKeyOf(playlist.uri, graph.servers.accounts())?.let(graph::playlistsChanged)
        page.playlists.changed()
    }
}

@Stable
internal class PlaylistEditState {
    val dialogs = LibraryPlaylistEdits()
    var rules by mutableStateOf<SmartRules?>(null)
    var version by mutableIntStateOf(0)
}

/** The edits of [playlist]'s page, with the dialog of the one under way. */
@Composable
internal fun rememberSourcePlaylistEdits(page: SourcePage, playlist: CanonicalPlaylist): SourcePlaylistEdits {
    val state = remember(playlist.uri) { PlaylistEditState() }
    val actions = rememberSourceActions(page.graph, page.coordinator)
    val removeLabel = stringResource(Res.string.menu_remove_from_playlist)
    return SourcePlaylistEdits(page, playlist, actions, state, LocalUndoSnackbar.current, LocalSnackbar.current, removeLabel).also { it.Dialogs() }
}
