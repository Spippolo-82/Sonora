package io.ymusic.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.library.EmptyLibrary
import io.sonora.ui.library.LibraryPane
import io.sonora.ui.library.LibraryStateHolder
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_unavailable
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** A song's "Show in folder" action, provided by [LibraryScreen] over its tabs — jumps to the
 *  Folders tab and opens the song's bucket. Null outside the Library tabs (e.g. the search screen),
 *  which hides the menu item. */
internal val LocalLibraryReveal = compositionLocalOf<((MediaStoreItem) -> Unit)?> { null }

/** "Reveal in Finder" / "… in File Explorer" for a local file or folder uri, with its label; null
 *  where the platform has no file manager to reveal in (mobile), which hides the menu item. */
internal val LocalRevealInFileManager = compositionLocalOf<RevealInFileManager?> { null }

internal class RevealInFileManager(val label: StringResource, val reveal: (uri: String) -> Unit)

/** A song's "Remove from disk" REQUEST — opens [LibraryScreen]'s confirm dialog; nothing is
 *  deleted until the user confirms there. Null (no shell delete hook) hides the menu item. */
internal val LocalLibraryDelete = compositionLocalOf<((MediaStoreItem) -> Unit)?> { null }

/** A song's "Add to playlist" REQUEST — opens [LibraryScreen]'s playlist picker for this song.
 *  Provided over the Library tabs; null elsewhere hides the menu item. */
internal val LocalAddToPlaylist = compositionLocalOf<((MediaStoreItem) -> Unit)?> { null }

/** A song's "Remove from playlist" action — provided only inside an opened user playlist, so the menu
 *  item shows there and nowhere else. */
internal val LocalPlaylistRemove = compositionLocalOf<((MediaStoreItem) -> Unit)?> { null }

/** A song's "Remove" action on Library Top tracks — drops the local watch-time row. Null elsewhere. */
internal val LocalRemoveFromPlayHistory = compositionLocalOf<((MediaStoreItem) -> Unit)?> { null }

/** The local library over [AppGraph.mediaStore]: an empty state with the scan action until the first
 *  scan lands, then the Folders/Playlists/Songs/Artists/Albums/Genres tabs. Styled with
 *  design/final/library.html's chips + section-header + list-row language (the account half of that
 *  mockup lands with sign-in). The state lives in [LibraryStateHolder], the tabs in `io.sonora.ui.library`. */
@Composable
fun LibraryScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val store = graph.mediaStore
    if (store == null) {
        CenteredBox {
            Text(stringResource(Res.string.library_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val scope = rememberCoroutineScope()
    val holder = remember(store, graph) { LibraryStateHolder(store, graph.settings, canDownload = graph.downloads != null, scope) }
    val content by holder.content.collectAsStateWithLifecycle()

    // App-level so a scan survives leaving the Library screen and still notifies on completion.
    val scanController = LocalScanController.current

    val loaded = content
    when {
        loaded == null -> CenteredBox { PageLoadingIndicator() }
        loaded.isEmpty -> EmptyLibrary(graph.scanLibraryFolder, scanController)
        else -> LibraryPane(graph, store, loaded, coordinator, holder, scanController)
    }
}
