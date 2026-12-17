package io.sonora.ui.library

import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreBucket
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.LibraryGroupKind
import io.ymusic.ui.LibraryGroupReveal
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_tab_albums
import io.ymusic.ui.resources.library_tab_artists
import io.ymusic.ui.resources.library_tab_folders
import io.ymusic.ui.resources.library_tab_genres
import io.ymusic.ui.resources.library_tab_playlists
import io.ymusic.ui.resources.library_tab_songs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

/** [key] is what a restart resumes by: fixed, shared with the Rust app, never renamed. */
internal enum class LibraryTab(val key: String, val label: StringResource) {
    Albums("albums", Res.string.library_tab_albums),
    Artists("artists", Res.string.library_tab_artists),
    Songs("songs", Res.string.library_tab_songs),
    Playlists("playlists", Res.string.library_tab_playlists),
    Genres("genres", Res.string.library_tab_genres),
    Folders("folders", Res.string.library_tab_folders),
}

/** Everything the tabs render from, reloaded on any items/buckets change. Identity doubles as the
 *  change tick the per-tab loaders key their LaunchedEffects on. */
internal class LibraryContent(
    val songs: List<MediaStoreItem>,
    val hasBuckets: Boolean,
    val hasPlaylists: Boolean,
) {
    val isEmpty get() = songs.isEmpty() && !hasBuckets && !hasPlaylists
}

/** This list, with [previous]'s instance when equal, else [previous]'s equal elements in place of fresh copies:
 *  rows skip by identity, so a reload that changed a few rows recomposes only those. */
internal fun <T> List<T>.reusing(previous: List<T>?, id: (T) -> Any): List<T> {
    if (previous == null) return this
    if (this == previous) return previous
    val byId = previous.associateBy(id)
    return map { fresh -> byId[id(fresh)]?.takeIf { it == fresh } ?: fresh }
}

/**
 * The local Library's state with no Compose in it: what the tabs render from, the open tab (resumed from
 * [settings]), the pending "reveal" jumps into a tab, and the download location the Folders tab marks. [scope] lives
 * as long as the screen. Selections and sort controls stay in the composition, which owns their focus.
 */
internal class LibraryStateHolder(
    store: BetterMediaStore,
    private val settings: SettingsStore,
    val canDownload: Boolean,
    private val scope: CoroutineScope,
) {
    val content: StateFlow<LibraryContent?> =
        libraryContent(store).stateIn(scope, SharingStarted.WhileSubscribed(), null)

    private val currentTab = MutableStateFlow(
        settings.flow(AppSettings.lastLibraryTab).value.let { saved ->
            LibraryTab.entries.firstOrNull { it.key == saved } ?: LibraryTab.Albums
        },
    )
    val tab: StateFlow<LibraryTab> = currentTab.asStateFlow()

    private val pendingBucket = MutableStateFlow<Long?>(null)

    /** A folder to open once the Folders tab composes. */
    val revealBucket: StateFlow<Long?> = pendingBucket.asStateFlow()

    private val pendingGroup = MutableStateFlow<LibraryGroupReveal?>(null)

    /** An artist or album to drill into once its tab composes. */
    val revealGroup: StateFlow<LibraryGroupReveal?> = pendingGroup.asStateFlow()

    private val pendingPlaylist = MutableStateFlow<Pair<Long, String>?>(null)

    /** A playlist (id, name) to open once the Playlists tab composes. */
    val revealPlaylist: StateFlow<Pair<Long, String>?> = pendingPlaylist.asStateFlow()

    val downloadLocation: StateFlow<String> = settings.flow(AppSettings.downloadLocation)

    fun showTab(tab: LibraryTab) {
        if (currentTab.value == tab) return
        currentTab.value = tab
        scope.launch { settings.put(AppSettings.lastLibraryTab, tab.key) }
    }

    fun revealFolder(bucketId: Long?) {
        bucketId?.let { pendingBucket.value = it }
        showTab(LibraryTab.Folders)
    }

    fun revealGroup(request: LibraryGroupReveal) {
        pendingGroup.value = request
        showTab(
            when (request.kind) {
                LibraryGroupKind.Artist -> LibraryTab.Artists
                LibraryGroupKind.Album -> LibraryTab.Albums
                LibraryGroupKind.Genre -> LibraryTab.Genres
            },
        )
    }

    fun revealPlaylist(request: Pair<Long, String>) {
        pendingPlaylist.value = request
        showTab(LibraryTab.Playlists)
    }

    fun folderRevealHandled() {
        pendingBucket.value = null
    }

    fun groupRevealHandled() {
        pendingGroup.value = null
    }

    fun playlistRevealHandled() {
        pendingPlaylist.value = null
    }

    /** Un-marks [bucket] when it is the download location, else hands it to [assign] to become it. */
    fun toggleDownloadLocation(bucket: MediaStoreBucket, assign: suspend (uri: String) -> Unit) {
        val target = bucket.uri.toString()
        scope.launch {
            if (downloadLocation.value == target) settings.put(AppSettings.downloadLocation, "") else assign(target)
        }
    }

    private fun libraryContent(store: BetterMediaStore): Flow<LibraryContent> {
        var previousSongs: List<MediaStoreItem>? = null
        return merge(store.itemsChanges(), store.bucketsChanges())
            .onStart { emit(Unit) }
            .conflate()
            // A running scan fires change events per file/folder; the pause coalesces the storm to
            // a few reloads per second (conflate holds the latest while we wait + load).
            .map {
                delay(200)
                // childBuckets(null) (roots only, indexed) — NOT allBuckets(), which loads every
                // bucket row (145k on a Downloads scan) just to test non-empty and stalls the UI.
                val songs = store.allItems().reusing(previousSongs) { it.id }
                previousSongs = songs
                LibraryContent(songs, store.childBuckets(null).isNotEmpty(), store.playlists().isNotEmpty())
            }
            .flowOn(Dispatchers.Default)
    }
}
