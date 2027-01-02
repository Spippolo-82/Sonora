package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.library.EmptyLibrary
import io.sonora.ui.library.LibraryCompactToolbar
import io.sonora.ui.library.LibraryFilterField
import io.sonora.ui.library.LibraryKindPills
import io.sonora.ui.library.LibraryPlaylistAdd
import io.sonora.ui.library.LibraryPlaylistEditDialogs
import io.sonora.ui.library.LibrarySelectionBar
import io.sonora.ui.library.LibrarySourceChips
import io.sonora.ui.library.LibrarySourceTile
import io.sonora.ui.library.LibraryToolbar
import io.sonora.ui.library.MarkFilter
import io.sonora.ui.library.MergedLibraryResults
import io.sonora.ui.library.MergedSort
import io.sonora.ui.library.MergedSortDescendingFirst
import io.sonora.ui.library.PlayShuffleButtons
import io.sonora.ui.library.YOUTUBE_RATED
import io.sonora.ui.library.libraryDownloadAll
import io.sonora.ui.library.mergedIndex
import io.sonora.ui.library.ratedVideos
import io.sonora.ui.library.rememberLibraryMarks
import io.sonora.ui.library.rememberLibraryPlayer
import io.sonora.ui.library.sortHits
import io.sonora.ui.shortcuts.AppShortcut
import io.sonora.ui.shortcuts.AppShortcuts
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_filter_among
import io.ymusic.ui.resources.library_items
import io.ymusic.ui.resources.n_albums
import io.ymusic.ui.resources.n_artists
import io.ymusic.ui.resources.n_playlists
import io.ymusic.ui.resources.n_podcasts
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.n_videos
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.TimeSource

/** [saved]: the hits shown come from what was saved last, until the source lists them again. */
private class LibraryAnswer(val hits: List<SearchHit>, val done: Boolean, val failed: Boolean, val saved: Boolean = false)

/**
 * What the merged Library loaded, kept while the user is on other screens: coming back shows it as it was, at the
 * same scroll position, and refetches a network source's list only once it is [ON_OPEN_FRESH_MS] old. The device's
 * and the podcasts' lists are read again every time: they are cheap, and can change while the Library is away (a
 * playlist deleted from its page, a scan).
 */
private class LibraryMemory {
    val answers = mutableStateMapOf<String, LibraryAnswer>()
    val doneAt = HashMap<String, Long>()
    val refresh = ShelfRefresh()

    /** Moves on when a playlist changed elsewhere, so a list on screen reads again. */
    var playlistChanges by mutableStateOf(0)

    fun upToDate(source: LibrarySource, slot: String, nowMs: Long): Boolean {
        if (source.key == AppSource.Local.key || source.key == AppSource.Podcasts.key || slot.endsWith(FAVORITES_SLOT) || slot.endsWith(YOUTUBE_RATED)) return false
        val answer = answers[slot] ?: return false
        val at = doneAt[slot] ?: return false
        return answer.done && !answer.failed && !answer.saved && nowMs - at < ON_OPEN_FRESH_MS
    }
}

private val libraryMemories = HashMap<AppGraph, LibraryMemory>()

/** Takes the item [key] off every list the merged Library holds, after its source removed it. */
internal fun AppGraph.dropFromLibrary(key: String) {
    val answers = libraryMemories[this]?.answers ?: return
    answers.toMap().forEach { (slot, answer) ->
        val kept = answer.hits.filterNot { it.key == key }
        if (kept.size != answer.hits.size) answers[slot] = LibraryAnswer(kept, answer.done, answer.failed, answer.saved)
    }
}

/** Makes the Library ask source [key] for its playlists again, one having changed outside it. */
internal fun AppGraph.playlistsChanged(key: String) {
    val memory = libraryMemories[this] ?: return
    memory.answers.remove(key + "|" + SearchKind.Playlists.name)
    memory.playlistChanges++
}

internal val MergedLibraryKinds = listOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs, SearchKind.Podcasts)

/**
 * The Library of every active source at once: one kind at a time, every source's items in one list by name, with
 * the same chips as Search to keep one kind or one source. A kind loads when it is first shown.
 */
@Composable
internal fun MergedLibraryScreen(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    sources: List<LibrarySource>,
    only: String?,
    onOnly: (String?) -> Unit,
    onSourcePage: (String) -> Unit,
    onMixedPlaylist: (Long) -> Unit = {},
    onPlaylistImport: () -> Unit = {},
    ask: LibraryAsk? = null,
    onAsked: () -> Unit = {},
) {
    // Sources that hold only lists of their own have nothing to merge: the first stands picked.
    val one = sources.firstOrNull { it.key == only } ?: sources.singleOrNull() ?: sources.firstOrNull().takeIf { sources.none { it.kinds.isNotEmpty() } }
    val scoped = one?.let(::listOf) ?: sources
    val kinds = MergedLibraryKinds.filter { k -> scoped.any { k in it.kinds } }
    var picked by rememberSaveable {
        val left = graph.settings.flow(AppSettings.libraryMergedKind).value
        mutableStateOf(MergedLibraryKinds.firstOrNull { it.name == left } ?: MergedLibraryKinds.first())
    }
    val scope = rememberCoroutineScope()
    fun pick(kind: SearchKind) {
        picked = kind
        scope.launch { graph.settings.put(AppSettings.libraryMergedKind, kind.name) }
    }
    var pickedExtra by rememberSaveable { mutableStateOf<String?>(null) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var minStars by rememberSaveable { mutableStateOf(0) }
    val shortcut by AppShortcuts.pending.collectAsStateWithLifecycle()
    LaunchedEffect(shortcut) {
        if (shortcut != AppShortcut.ShuffleLibrary && shortcut != AppShortcut.Favorites) return@LaunchedEffect
        picked = SearchKind.Songs
        pickedExtra = null
        favoritesOnly = shortcut == AppShortcut.Favorites
        minStars = 0
        if (shortcut == AppShortcut.Favorites) AppShortcuts.done(AppShortcut.Favorites)
    }
    val sort = rememberSortState("merged-library", graph.settings)
    LaunchedEffect(ask) {
        if (ask == null) return@LaunchedEffect
        pick(ask.kind)
        pickedExtra = null
        favoritesOnly = ask.favorites
        minStars = 0
        ask.sort?.let {
            sort.index = it
            sort.descending = it in MergedSortDescendingFirst
        }
        onAsked()
    }
    val extras = one?.extras ?: listOfNotNull(scoped.firstNotNullOfOrNull { it.genres() }?.let { LibraryExtra(SHARED_GENRES, it.label, it.shape, load = it.load) })
    val extra = extras.firstOrNull { it.id == pickedExtra } ?: extras.firstOrNull().takeIf { kinds.isEmpty() }
    val kind = extra?.shape ?: picked.takeIf { it in kinds } ?: kinds.firstOrNull() ?: one?.extras?.firstOrNull()?.shape ?: return
    val marked = extra?.marked ?: (kind in MarkedKinds)
    val narrowed = marked && favoritesOnly
    val starred = marked && minStars > 0

    /** What the source lists itself for the filters on; null where its plain list is narrowed here. */
    fun picks(source: LibrarySource): LibraryLoad? = when {
        extra != null || !(narrowed || starred) -> null
        else -> source.favorites(kind)?.takeIf { narrowed } ?: source.withMarked(kind)
    }
    val grid by remember(graph) { graph.settings.flow(AppSettings.libraryMergedGrid) }.collectAsStateWithLifecycle()
    var reloads by remember { mutableStateOf(0) }
    val memory = remember(graph) { libraryMemories.getOrPut(graph) { LibraryMemory() } }
    val refresh = memory.refresh
    val answers = memory.answers
    fun slot(source: LibrarySource) = source.key + "|" + (extra?.let { "extra:" + it.id } ?: kind.name) + if (picks(source) != null) FAVORITES_SLOT else ""
    val holders = when {
        extra != null -> one?.let(::listOf) ?: scoped.filter { it.genres() != null }
        else -> scoped.filter { kind in it.kinds || (narrowed || starred) && kind in it.markedKinds }
    }
    LaunchedEffect(graph) {
        val mixedChanges = graph.mixedPlaylists?.changes ?: emptyFlow()
        merge(mixedChanges.map { }, graph.smartPlaylists.playlists.drop(1).map { }).collect {
            answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
            reloads++
        }
    }
    LaunchedEffect(graph, extra?.id) {
        if (extra?.id != YOUTUBE_RATED) return@LaunchedEffect
        graph.marks.changes().map(::ratedVideos).distinctUntilChanged().drop(1).collect { reloads++ }
    }
    val scans = LocalScanController.current
    LaunchedEffect(scans) {
        snapshotFlow { scans?.running == true }.drop(1).collect { running -> if (!running) reloads++ }
    }
    sources.forEach { source ->
        source.edits?.let { edits ->
            LibraryPlaylistEditDialogs(graph, edits) {
                answers.remove(source.key + "|" + SearchKind.Playlists.name)
                reloads++
            }
        }
    }
    val askedAtOpen = remember { refresh.asked }
    LaunchedEffect(kind, extra?.id, narrowed, starred, holders.map { it.key }, reloads, memory.playlistChanges, refresh.attempt) {
        coroutineScope {
            holders.forEach { source ->
                val slot = slot(source)
                if (memory.upToDate(source, slot, Clock.System.now().toEpochMilliseconds())) {
                    refresh.refreshed(slot)
                    return@forEach
                }
                val load = extra?.let { if (one != null) it.load() else source.genres()?.load?.invoke() }
                    ?: picks(source) ?: source.load(kind)
                refresh.loading(slot)
                launch {
                    val opened = TimeSource.Monotonic.markNow()
                    val shown = answers[slot]?.hits?.takeIf { it.isNotEmpty() }
                    val saved = shown ?: load.saved()
                    answers[slot] = LibraryAnswer(saved.orEmpty(), done = false, failed = false, saved = saved != null)
                    try {
                        var fresh = emptyList<SearchHit>()
                        load.fresh.collect {
                            fresh = it
                            if (saved == null) answers[slot] = LibraryAnswer(it, done = false, failed = false)
                        }
                        if (saved != null) delay(CALM_REFRESH - opened.elapsedNow())
                        answers[slot] = LibraryAnswer(fresh, done = true, failed = false)
                        memory.doneAt[slot] = Clock.System.now().toEpochMilliseconds()
                        refresh.refreshed(slot)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("merged-library", mapOf("source" to source.key, "kind" to kind.name))
                            ?.log(Logger.Level.WARN, "a source's library failed to load", e)
                        if (saved != null) {
                            answers[slot] = LibraryAnswer(saved, done = true, failed = false, saved = true)
                            refresh.failed(slot, asked = refresh.asked != askedAtOpen)
                        } else {
                            answers[slot] = LibraryAnswer(answers[slot]?.hits.orEmpty(), done = true, failed = true)
                        }
                    } finally {
                        refresh.settled(slot)
                    }
                }
            }
        }
    }
    val shownSources = holders
    val shownAnswers = shownSources.map { answers[slot(it)] }
    val order = holders.map { it.key }
    val sortIndex = sort.mergedIndex(kind)
    val marks by rememberLibraryMarks(graph)
    val ranking = marks.takeIf { sortIndex == MergedSort.RATING }
    val sorted = remember(shownAnswers, sortIndex, sort.descending, extra?.ordered, ranking) {
        val all = shownAnswers.flatMap { it?.hits.orEmpty() }.distinctBy { it.key }
        if (extra?.ordered == true) all else sortHits(all, sortIndex, sort.descending, order) { ranking?.of(it)?.stars ?: 0 }
    }
    val loading = shownAnswers.any { it == null || (!it.done && !it.saved) }
    val failed = shownSources.filter { answers[slot(it)]?.failed == true }
    val icons = sources.associate { it.key to it.icon }
    val labels = remember(sources) { sources.associate { it.key to it.label } }

    var filter by rememberSaveable(kind, extra?.id, one?.key) { mutableStateOf("") }
    var filtering by rememberSaveable { mutableStateOf(false) }
    val picking = marks.takeIf { narrowed || starred }
    val rated = remember(sorted, narrowed, starred, picking, minStars) {
        if (!narrowed && !starred) return@remember sorted
        picking?.let { marks -> sorted.filter { MarkFilter(narrowed, minStars).keeps(marks.of(it)) } }.orEmpty()
    }
    val hits = remember(rated, filter) {
        val text = filter.trim()
        if (text.isEmpty()) rated else rated.filter { it.title.contains(text, ignoreCase = true) || it.subtitle?.contains(text, ignoreCase = true) == true }
    }
    val selection = rememberMultiSelection<String>()
    val selectable = kind == SearchKind.Songs
    LaunchedEffect(kind, extra?.id, one?.key, selectable) { selection.abandon() }
    MultiSelectionEffects(selection, remember(hits) { hits.map { it.key } }) {}
    val play = rememberLibraryPlayer(graph, coordinator, hits)
    val playable = kind == SearchKind.Songs && hits.any { it.track != null }
    val everySong = kind == SearchKind.Songs && extra == null && (one == null || sources.size == 1) && !narrowed && !starred && filter.isEmpty()
    LaunchedEffect(shortcut, everySong, holders.map { it.key }, shownAnswers.all { it?.done == true }) {
        if (shortcut != AppShortcut.ShuffleLibrary || !everySong || shownAnswers.any { it?.done != true }) return@LaunchedEffect
        // At a cold start a server joins the sources a moment after the device.
        delay(SHORTCUT_SETTLE_MS)
        AppShortcuts.done(AppShortcut.ShuffleLibrary)
        if (playable) play(hits.indices.random(), true)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= LibraryWideWidth
        Column(Modifier.fillMaxSize()) {
            if (selection.active) {
                LibrarySelectionBar(graph, coordinator, selection, hits)
            } else Column(Modifier.padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (wide) LibrarySourceChips(sources, one?.key, onOnly)
                LibraryKindPills(kinds, extras, kind.takeIf { extra == null }, extra?.id, onExtra = { pickedExtra = it }) {
                    pick(it)
                    pickedExtra = null
                }
                val count = pluralStringResource(if (extra != null) Res.plurals.library_items else kind.counted, hits.size, hits.size)
                val ordered = sort.takeUnless { extra?.ordered == true }
                val onGrid = { it: Boolean -> scope.launch { graph.settings.put(AppSettings.libraryMergedGrid, it) }.let { } }
                val actions = @Composable {
                    if (extra == null) holders.forEach { source -> source.actions?.invoke(kind) }
                }
                val adding = @Composable {
                    if (extra == null && kind == SearchKind.Playlists) {
                        LibraryPlaylistAdd(graph, onMixedPlaylist, onPlaylistImport) {
                            answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
                            reloads++
                        }
                    }
                }
                if (wide) {
                    LibraryToolbar(count, kind, ordered, grid, filter, { filter = it }, favoritesOnly.takeIf { marked }, { favoritesOnly = it }, minStars.takeIf { marked }, { minStars = it }, onGrid) {
                        actions()
                        adding()
                    }
                } else {
                    LibraryCompactToolbar(
                        sources,
                        one?.key,
                        onOnly,
                        kind,
                        ordered,
                        grid,
                        onGrid,
                        favorites = favoritesOnly.takeIf { marked },
                        onFavorites = { favoritesOnly = it },
                        minStars = minStars.takeIf { marked },
                        onMinStars = { minStars = it },
                        filtering = filtering,
                        onFiltering = {
                            filtering = it
                            if (!it) filter = ""
                        },
                        actions = actions,
                        adding = adding,
                    )
                    if (filtering) LibraryFilterField(filter, { filter = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), focus = true, hint = stringResource(Res.string.library_filter_among, count))
                }
            }
            MergedLibraryResults(
                graph,
                coordinator,
                hits,
                kind,
                loading || (narrowed || starred) && marks == null,
                failed,
                grid,
                wide,
                stale = refresh.showsNotice,
                refresh = refresh,
                icons = icons,
                labels = labels,
                sortIndex = sortIndex.takeUnless { extra?.ordered == true },
                selection = selection.takeIf { selectable },
                empty = graph.scanLibraryFolder?.takeIf { holders.singleOrNull()?.key == AppSource.Local.key && extra == null && !starred && !narrowed && filter.isEmpty() }
                    ?.let { scan -> { EmptyLibrary(scan, scans) } },
                marks = marks,
                onReload = { reloads++ },
                onOpen = { index, hit -> if (hit.track != null) play(index, null) else hit.open() },
            ) {
                Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    one?.takeIf { extra == null || kinds.isEmpty() }?.let { source -> LibrarySourceTile(graph, source, wide) { onSourcePage(source.key) } }
                    if (playable) PlayShuffleButtons({ play(0, null) }, { play(hits.indices.random(), true) }, libraryDownloadAll(graph, coordinator, hits))
                }
            }
        }
    }
}

private val SearchKind.counted: PluralStringResource
    get() = when (this) {
        SearchKind.Songs -> Res.plurals.n_songs
        SearchKind.Albums -> Res.plurals.n_albums
        SearchKind.Artists -> Res.plurals.n_artists
        SearchKind.Playlists -> Res.plurals.n_playlists
        SearchKind.Podcasts -> Res.plurals.n_podcasts
        SearchKind.Videos -> Res.plurals.n_videos
    }

/** From this width the Library is laid out for a window: a wider grid and the filter field. */
private val LibraryWideWidth = 720.dp

private const val SHORTCUT_SETTLE_MS = 1_500L

internal const val SERVER_PAGE = 500

/** What the user can give a heart and stars. */
private val MarkedKinds = setOf(SearchKind.Songs, SearchKind.Albums, SearchKind.Artists)

private const val FAVORITES_SLOT = "|favorites"

/** Where a server's [kind] list is saved in the screen cache. */
internal fun librarySaveKey(accountId: String, kind: SearchKind) = "library:$accountId:${kind.name}"
