package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import io.sonora.core.design.MenuEntry
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.server.MusicServer
import io.sonora.ui.playlists.LocalPlaylistAdder
import io.sonora.ui.server.ServerSharer
import io.sonora.ui.server.ensureDownloadLocation
import io.sonora.ui.server.rememberServerSharer
import io.ymusic.download.DownloadService
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalScanController
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MenuIcons
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemActions
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.cd_shuffle
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_delete_playlist
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.nd_download_none
import io.ymusic.ui.resources.nd_download_queued
import io.ymusic.ui.resources.playlist_rename_confirm
import io.ymusic.ui.resources.playlist_rename_title
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException

/**
 * What the menu of an album, an artist or a playlist in the Library acts on. [items] are its songs, loaded when an
 * entry needs them; [download] queues them and answers how many went; [share] needs [server]; [youtube] brings the
 * item's own YouTube entries.
 */
internal class HitMenu(
    val items: (suspend () -> List<PlayableItem>)? = null,
    val download: (suspend (DownloadService) -> Int)? = null,
    val entries: List<HitMenuEntry> = emptyList(),
    val server: MusicServer? = null,
    val share: ((ServerSharer) -> Unit)? = null,
    val youtube: YtFeedItem? = null,
)

/** One more entry of a [HitMenu]; [run] answers what to tell the user once done, if anything. */
internal class HitMenuEntry(val label: StringResource, val icon: ImageVector, val run: suspend () -> StringResource?)

/** A playlist that can be renamed and deleted, each where it is not null. */
internal class PlaylistEdit(val name: String, val rename: (suspend (String) -> Unit)?, val delete: (suspend () -> Unit)?)

/** The rename or delete dialog open over the Library, if any. */
@Stable
internal class LibraryPlaylistEdits {
    var renaming by mutableStateOf<PlaylistEdit?>(null)
    var deleting by mutableStateOf<PlaylistEdit?>(null)

    fun entries(edit: PlaylistEdit) = listOfNotNull(
        HitMenuEntry(Res.string.menu_rename, MenuIcons.Rename) {
            renaming = edit
            null
        }.takeIf { edit.rename != null },
        HitMenuEntry(Res.string.menu_delete_playlist, MenuIcons.Delete) {
            deleting = edit
            null
        }.takeIf { edit.delete != null },
    )
}

/** Shows [edits]' open dialog; [onChanged] runs once a playlist was renamed or deleted. */
@Composable
internal fun LibraryPlaylistEditDialogs(graph: AppGraph, edits: LibraryPlaylistEdits, onChanged: () -> Unit) {
    val snackbar = LocalSnackbar.current
    suspend fun attempt(what: String, block: suspend () -> Unit) {
        try {
            block()
            onChanged()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val failure = TechnicalException("E60094", "a playlist failed to $what from the Library", cause = e)
            graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, failure.message.orEmpty(), failure)
            snackbar(errorText(failure.code).load())
        }
    }
    edits.renaming?.let { edit ->
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_rename_title),
            confirmLabel = stringResource(Res.string.playlist_rename_confirm),
            initial = edit.name,
            existingNames = emptyList(),
            onDismiss = { edits.renaming = null },
            onConfirm = { name -> attempt("rename") { edit.rename?.invoke(name) } },
        )
    }
    edits.deleting?.let { edit ->
        DeletePlaylistDialog(
            edit.name,
            onDismiss = { edits.deleting = null },
            delete = { attempt("delete") { edit.delete?.invoke() } },
        )
    }
}

/** The menu of [hit] from its [HitMenu]: play, shuffle, queue, add to a playlist, download, its own entries, share. */
@Composable
internal fun collectionActions(graph: AppGraph, coordinator: PlaybackCoordinator, hit: SearchHit, menu: HitMenu): ItemActions? =
    collectionActions(graph, coordinator, MenuSubject(hit.title, hit.subtitle, hit.rated, hit.art), menu)

/** What heads a menu: the item's name and line, its cover, and what its heart and stars are kept under. */
internal class MenuSubject(val title: String, val subtitle: String? = null, val mark: MediaUri? = null, val art: String? = null)

@Composable
internal fun collectionActions(graph: AppGraph, coordinator: PlaybackCoordinator, subject: MenuSubject, menu: HitMenu, onPage: Boolean = false): ItemActions? {
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    val adder = LocalPlaylistAdder.current
    val sharer = menu.server?.takeIf { menu.share != null }?.let { rememberServerSharer(graph, it) }
    val own = menu.youtube?.let { itemActions(it, coordinator) }
    fun run(what: String, block: suspend () -> Unit): () -> Unit = {
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = TechnicalException("E60093", "a Library menu action failed: $what", cause = e)
                graph.logger?.fork("merged-library")?.log(Logger.Level.WARN, failure.message.orEmpty(), failure)
                snackbar(errorText(failure.code).load())
            }
        }
    }
    val entries = buildList {
        menu.items?.let { load ->
            if (!onPage) {
                add(MenuEntry(stringResource(Res.string.menu_play), MenuIcons.Play, run("play") { coordinator.playItems(load(), from = subject.title) }))
                add(MenuEntry(stringResource(Res.string.cd_shuffle), Symbols.Default.Shuffle, run("shuffle") { coordinator.playItems(load(), from = subject.title, shuffle = true) }))
            }
            add(MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext, run("queue next") { graph.player.addToPlayNext(load()) }))
            add(MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue, run("queue last") { graph.player.add(load()) }))
            adder?.let { add(MenuEntry(stringResource(Res.string.menu_add_to_playlist), MenuIcons.AddToPlaylist) { it.open(load) }) }
        }
        val downloads = graph.downloads
        val download = menu.download
        if (download != null && downloads != null) {
            add(
                MenuEntry(
                    stringResource(Res.string.cd_download),
                    MenuIcons.Download,
                    run("download") {
                        if (ensureDownloadLocation(graph, snackbar, scans)) {
                            val queued = download(downloads)
                            snackbar(if (queued > 0) getPluralString(Res.plurals.nd_download_queued, queued, queued) else getString(Res.string.nd_download_none))
                        }
                    },
                ),
            )
        }
        menu.entries.forEach { entry -> add(MenuEntry(stringResource(entry.label), entry.icon, run("entry") { entry.run()?.let { snackbar(getString(it)) } })) }
        val share = menu.share
        if (sharer != null && share != null) add(MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share) { share(sharer) })
        own?.entries?.let(::addAll)
    }
    return ItemActions(entries, title = subject.title, subtitle = subject.subtitle, swipe = own?.swipe.orEmpty(), mark = subject.mark, art = { subject.art }).takeIf { !it.isEmpty }
}
