package io.sonora.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.playlists.SmartPlaylist
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.Playlist
import io.ymusic.ui.AppGraph
import io.ymusic.ui.EmptyState
import io.ymusic.ui.ItemActions
import io.ymusic.ui.ListSubStyle
import io.ymusic.ui.ListTitleStyle
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.SortControl
import io.ymusic.ui.SortState
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.playlist_new
import io.ymusic.ui.resources.playlist_no_songs
import io.ymusic.ui.resources.playlist_random_mix
import io.ymusic.ui.resources.playlist_random_mix_desc
import io.ymusic.ui.resources.playlist_recent_play
import io.ymusic.ui.resources.playlist_recent_play_desc
import io.ymusic.ui.resources.playlist_rediscover
import io.ymusic.ui.resources.playlist_rediscover_desc
import io.ymusic.ui.resources.playlist_top_tracks
import io.ymusic.ui.resources.playlist_top_tracks_desc
import io.ymusic.ui.resources.smart_desc
import io.ymusic.ui.resources.smart_edit
import io.ymusic.ui.resources.smart_new
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.error.errorCode

// Sentinel ids for the computed "system" playlists — they aren't rows in the store (see
// PlayHistoryStore), so they use negative ids that AUTOINCREMENT user playlists (always positive)
// never collide with.
internal const val SMART_RECENT_PLAY = -1L
internal const val SMART_TOP_TRACKS = -3L
internal const val SMART_REDISCOVER = -4L
internal const val SMART_RANDOM_MIX = -5L
internal const val RANDOM_MIX_SIZE = 100

/** One row in the Playlists list: either a computed system playlist or a user-created one. */
internal sealed interface PlaylistEntry {
    val id: Long
}

internal data class SmartEntry(
    override val id: Long,
    val labelRes: StringResource,
    val descRes: StringResource,
    val icon: ImageVector,
) : PlaylistEntry

internal data class UserEntry(val playlist: Playlist, val count: Int, val artUrl: String?) : PlaylistEntry {
    override val id get() = playlist.id
}

internal data class RuleEntry(val smart: SmartPlaylist) : PlaylistEntry {
    override val id get() = smart.id
}

/** The system playlists, pinned above the user playlists in this fixed order. (No "Last added" —
 *  the Songs tab's "Date added" sort already covers it.) */
internal val smartPlaylists = listOf(
    SmartEntry(SMART_RECENT_PLAY, Res.string.playlist_recent_play, Res.string.playlist_recent_play_desc, Symbols.Default.History),
    SmartEntry(SMART_TOP_TRACKS, Res.string.playlist_top_tracks, Res.string.playlist_top_tracks_desc, Symbols.Default.Whatshot),
    SmartEntry(SMART_REDISCOVER, Res.string.playlist_rediscover, Res.string.playlist_rediscover_desc, Symbols.Default.Restore),
    SmartEntry(SMART_RANDOM_MIX, Res.string.playlist_random_mix, Res.string.playlist_random_mix_desc, Symbols.Default.Shuffle),
)

@Composable
internal fun EmptyPlaylist() {
    EmptyState(stringResource(Res.string.playlist_no_songs), Modifier.fillMaxWidth().height(320.dp), icon = Symbols.AutoMirrored.Outlined.QueueMusic, onReload = null)
}

/** On the process scope: leaving the Library must not drop a confirmed removal. */
internal fun removeFromLocalPlaylist(
    graph: AppGraph,
    store: BetterMediaStore,
    playlistId: Long,
    codes: List<String>,
    snackbar: (String) -> Unit,
) {
    graph.processScope.launch {
        try {
            store.removeCodesFromPlaylist(playlistId, codes)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            val wrapped = TechnicalException("E50014", "removing songs from a playlist failed", cause = failure)
            graph.logger?.fork("library", mapOf("playlist" to playlistId.toString()))?.captureError(wrapped)
            snackbar(errorText(wrapped.errorCode() ?: "E50014").load())
        }
    }
}

/** A playlist entry as a list row (phone widths). */
@Composable
internal fun PlaylistRow(
    entry: PlaylistEntry,
    onOpen: (Pair<Long, String>) -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onEditRule: (SmartPlaylist) -> Unit,
    onDeleteRule: (SmartPlaylist) -> Unit,
) {
    val (title, sub, icon) = playlistDisplay(entry)
    val actions = entryActions(entry, onRename, onDelete, onEditRule, onDeleteRule)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen(entry.id to title) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LibraryThumb(
            icon,
            badge = (entry as? UserEntry)?.count?.toString(),
            artUrl = (entry as? UserEntry)?.artUrl,
            modifier = Modifier.a11ySilent(),
        )
        Column(Modifier.weight(1f)) {
            Text(title, style = ListTitleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, style = ListSubStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
        if (actions != null && actions.entries.isNotEmpty()) MoreMenu(actions, Modifier.padding(top = 2.dp))
    }
}

/** A playlist entry as a grid card (wide widths). */
@Composable
internal fun PlaylistCard(
    entry: PlaylistEntry,
    onOpen: (Pair<Long, String>) -> Unit,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onEditRule: (SmartPlaylist) -> Unit,
    onDeleteRule: (SmartPlaylist) -> Unit,
) {
    val (title, sub, icon) = playlistDisplay(entry)
    val actions = entryActions(entry, onRename, onDelete, onEditRule, onDeleteRule)?.takeIf { it.entries.isNotEmpty() }
    LibraryGridCard(icon = icon, artUrl = (entry as? UserEntry)?.artUrl, title = title, subtitle = sub, menu = actions) { onOpen(entry.id to title) }
}

/** A playlist row's (title, subtitle, icon): a system playlist shows its description, a user playlist
 *  its song count. */
@Composable
private fun playlistDisplay(entry: PlaylistEntry): Triple<String, String, ImageVector> = when (entry) {
    is SmartEntry -> Triple(stringResource(entry.labelRes), stringResource(entry.descRes), entry.icon)
    is RuleEntry -> Triple(entry.smart.name, stringResource(Res.string.smart_desc), Symbols.Default.AutoAwesome)
    is UserEntry -> Triple(
        entry.playlist.name,
        pluralStringResource(Res.plurals.n_songs, entry.count, entry.count),
        Symbols.AutoMirrored.Filled.PlaylistPlay,
    )
}

@Composable
private fun entryActions(
    entry: PlaylistEntry,
    onRename: (Playlist) -> Unit,
    onDelete: (Playlist) -> Unit,
    onEditRule: (SmartPlaylist) -> Unit,
    onDeleteRule: (SmartPlaylist) -> Unit,
): ItemActions? = when (entry) {
    is UserEntry -> playlistActions(entry.playlist, onRename = { onRename(entry.playlist) }, onDelete = { onDelete(entry.playlist) })
    is RuleEntry -> ItemActions(
        listOf(
            MenuEntry(stringResource(Res.string.smart_edit), MenuIcons.Edit) { onEditRule(entry.smart) },
            MenuEntry(stringResource(Res.string.menu_delete_playlist), MenuIcons.Delete) { onDeleteRule(entry.smart) },
        ),
    )
    is SmartEntry -> null
}

/** The user-playlist overflow menu — rename / delete. Empty for a system playlist (no menu shown). */
@Composable
private fun playlistActions(playlist: Playlist, onRename: () -> Unit, onDelete: () -> Unit): ItemActions {
    val rename = stringResource(Res.string.menu_rename)
    val delete = stringResource(Res.string.menu_delete_playlist)
    return ItemActions(listOf(MenuEntry(rename, MenuIcons.Rename, onRename), MenuEntry(delete, MenuIcons.Delete, onDelete)))
}

/** The Playlists toolbar: the "+ New playlist" pill on the left, the sort control and [menu] on the right. */
@Composable
internal fun PlaylistsToolbar(sort: SortState, menu: ItemActions?, onCreateSmart: () -> Unit, onCreate: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(LibrarySubToolbarHeight).padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryChip(stringResource(Res.string.playlist_new), selected = false, onClick = onCreate)
        LibraryChip(stringResource(Res.string.smart_new), selected = false, onClick = onCreateSmart)
        Spacer(Modifier.weight(1f))
        SortControl(playlistSortOptions.map { it.label }, sort)
        if (menu != null) MoreMenu(menu, inFocusableItem = false)
    }
}
