package io.sonora.ui.playlists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MenuEntry
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.playlist_quick_add
import org.jetbrains.compose.resources.stringResource

/** The name of the playlist songs were last added to, kept up to date; null when there is none. */
@Composable
internal fun lastPlaylistName(adder: PlaylistAdder?): String? {
    adder ?: return null
    val recent by remember(adder) { adder.graph.settings.flow(AppSettings.recentPlaylists) }.collectAsStateWithLifecycle()
    return remember(recent) { recent.lineSequence().firstOrNull()?.substringAfter('\t', "")?.takeIf { it.isNotEmpty() } }
}

/** A song menu's "Add to playlist" and, once a playlist was used, the one-tap add to it. */
@Composable
internal fun playlistMenuEntries(load: suspend () -> List<PlayableItem>): List<MenuEntry> {
    val adder = LocalPlaylistAdder.current ?: return emptyList()
    val label = stringResource(Res.string.menu_add_to_playlist)
    val last = lastPlaylistName(adder)
    val quickLabel = last?.let { stringResource(Res.string.playlist_quick_add, it) }
    return listOfNotNull(
        MenuEntry(label, MenuIcons.AddToPlaylist) { adder.open(load) },
        quickLabel?.let { MenuEntry(it, MenuIcons.QuickAddToPlaylist) { adder.quickAdd(load) } },
    )
}
