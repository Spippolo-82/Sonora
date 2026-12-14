package io.ymusic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeature
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.LibraryFilter
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.SongSort
import io.sonora.ui.library.LibraryChip
import io.sonora.ui.library.PlaylistNameDialog
import io.sonora.ui.search.playServerSongs
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.MixedSongPlaylists
import io.ymusic.ui.playhistory.ScreenCache
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_all_sources
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_filters_clear
import io.ymusic.ui.resources.library_items
import io.ymusic.ui.resources.library_sort
import io.ymusic.ui.resources.library_sort_artist
import io.ymusic.ui.resources.library_sort_name
import io.ymusic.ui.resources.library_sort_name_desc
import io.ymusic.ui.resources.library_sort_source
import io.ymusic.ui.resources.library_source_failed
import io.ymusic.ui.resources.library_view
import io.ymusic.ui.resources.library_view_grid
import io.ymusic.ui.resources.library_view_list
import io.ymusic.ui.resources.mixed_new
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.playlist_create_confirm
import io.ymusic.ui.resources.playlist_create_title
import io.ymusic.ui.resources.playlist_new
import io.ymusic.ui.resources.smart_new
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

/**
 * One source's share of the Library: for each of its [kinds], [load] tells what it listed last and lists it again.
 */
internal class LibrarySource(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val kinds: Set<SearchKind>,
    /** Extra buttons beside Sort while [SearchKind] is shown, such as adding a podcast. */
    val actions: (@Composable (SearchKind) -> Unit)? = null,
    val load: (SearchKind) -> LibraryLoad,
)

/**
 * One kind of a source: [saved] what it listed last, null when nothing is saved; [fresh] emits what it holds so far,
 * growing as pages arrive, and completes once it has everything.
 */
internal class LibraryLoad(val saved: suspend () -> List<SearchHit>?, val fresh: Flow<List<SearchHit>>)

/** A kind read from this device, quick enough to need nothing saved. */
private fun liveLibrary(fresh: Flow<List<SearchHit>>) = LibraryLoad({ null }, fresh)

/** A kind listed over the network: [models] saved under [key] once complete, shown as [hits] at once next time. */
private fun <M> savedLibrary(
    cache: ScreenCache?,
    key: String,
    codec: ShelfCodec<List<M>>,
    log: Logger?,
    models: Flow<List<M>>,
    hits: suspend (List<M>) -> List<SearchHit>,
) = LibraryLoad(
    saved = {
        try {
            cache?.read(key)?.let { codec.decode(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "saved library $key could not be read", e)
            null
        }?.let { hits(it) }
    },
    fresh = flow {
        var last = emptyList<M>()
        models.collect {
            last = it
            emit(hits(it))
        }
        try {
            val text = codec.encode(last)
            // Android cannot read back a row bigger than its 2 MB cursor window.
            if (text.length <= MAX_SAVED_LIBRARY_CHARS) cache?.write(key, text) else cache?.remove(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "library $key could not be saved", e)
        }
    },
)

/** [saved]: the hits shown come from what was saved last, until the source lists them again. */
private class LibraryAnswer(val hits: List<SearchHit>, val done: Boolean, val failed: Boolean, val saved: Boolean = false)

internal val MergedLibraryKinds = listOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs, SearchKind.Podcasts)

/**
 * The Library of every active source at once: one kind at a time, every source's items in one list by name, with
 * the same chips as Search to keep one kind or one source. A kind loads when it is first shown.
 */
@Composable
internal fun MergedLibraryScreen(graph: AppGraph, sources: List<LibrarySource>, onMixedPlaylist: (Long) -> Unit = {}) {
    val kinds = MergedLibraryKinds.filter { k -> sources.any { k in it.kinds } }
    var picked by rememberSaveable { mutableStateOf(MergedLibraryKinds.first()) }
    val kind = picked.takeIf { it in kinds } ?: kinds.firstOrNull() ?: return
    var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var sortKey by rememberSaveable { mutableStateOf(LibrarySort.Name.name) }
    val sort = LibrarySort.entries.firstOrNull { it.name == sortKey } ?: LibrarySort.Name
    var grid by rememberSaveable { mutableStateOf(false) }
    var reloads by remember { mutableStateOf(0) }
    val refresh = remember { ShelfRefresh() }
    val answers = remember { mutableStateMapOf<String, LibraryAnswer>() }
    fun slot(source: LibrarySource) = source.key + "|" + kind.name
    val holders = sources.filter { kind in it.kinds }
    LaunchedEffect(graph) {
        val mixedChanges = graph.mixedPlaylists?.changes ?: emptyFlow()
        merge(mixedChanges.map { }, graph.smartPlaylists.playlists.drop(1).map { }).collect {
            answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
            reloads++
        }
    }
    LaunchedEffect(kind, holders.map { it.key }, reloads, refresh.attempt) {
        coroutineScope {
            holders.forEach { source ->
                val slot = slot(source)
                if (answers[slot]?.let { it.done && !it.failed && !it.saved } == true) return@forEach
                val load = source.load(kind)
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
                        refresh.stale.remove(slot)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("merged-library", mapOf("source" to source.key, "kind" to kind.name))
                            ?.log(Logger.Level.WARN, "a source's library failed to load", e)
                        if (saved != null) {
                            answers[slot] = LibraryAnswer(saved, done = true, failed = false, saved = true)
                            refresh.stale[slot] = Unit
                        } else {
                            answers[slot] = LibraryAnswer(answers[slot]?.hits.orEmpty(), done = true, failed = true)
                        }
                    }
                }
            }
        }
    }
    val picks = chosen.filter { key -> sources.any { it.key == key } }
    val shownSources = if (picks.isEmpty()) holders else holders.filter { it.key in picks }
    val shownAnswers = shownSources.map { answers[slot(it)] }
    val order = holders.map { it.key }
    val hits = remember(shownAnswers, sort) {
        val byTitle = compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.title }
        val comparator = when (sort) {
            LibrarySort.Name -> byTitle
            LibrarySort.NameDesc -> byTitle.reversed()
            LibrarySort.Artist -> compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.subtitle.orEmpty() }.then(byTitle)
            LibrarySort.Source -> compareBy { hit: SearchHit -> order.indexOf(hit.source) }.then(byTitle)
        }
        shownAnswers.flatMap { it?.hits.orEmpty() }.distinctBy { it.key }.sortedWith(comparator)
    }
    val loading = shownAnswers.any { it == null || (!it.done && !it.saved) }
    val failed = shownSources.filter { answers[slot(it)]?.failed == true }
    val icons = sources.associate { it.key to it.icon }
    var creatingPlain by remember { mutableStateOf(false) }
    var creatingSmart by remember { mutableStateOf(false) }
    var creatingMixed by remember { mutableStateOf(false) }
    if (creatingMixed) NewMixedPlaylistDialog(graph, onDismiss = { creatingMixed = false }, onCreated = onMixedPlaylist)
    val store = graph.mediaStore
    if (creatingPlain && store != null) {
        PlaylistNameDialog(
            title = stringResource(Res.string.playlist_create_title),
            confirmLabel = stringResource(Res.string.playlist_create_confirm),
            initial = "",
            existingNames = emptyList(),
            onDismiss = { creatingPlain = false },
            onConfirm = { name ->
                store.createPlaylist(name)
                answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
                reloads++
            },
        )
    }
    if (creatingSmart) SmartPlaylistSheet(graph, initial = null, onDismiss = { creatingSmart = false })

    Column(Modifier.fillMaxSize()) {
        LibraryKindGroup(kinds, kind) { picked = it }
        FlowRow(
            Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(picks.isNotEmpty(), enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                FilledTonalIconButton(onClick = { chosen = emptyList() }, Modifier.size(36.dp)) {
                    Icon(Symbols.Default.Close, stringResource(Res.string.library_filters_clear), Modifier.size(18.dp))
                }
            }
            if (sources.size > 1) {
                sources.forEach { source ->
                    val on = source.key in picks
                    AppChip(source.label, selected = on, icon = source.icon.takeUnless { on }) {
                        chosen = if (on) picks - source.key else picks + source.key
                    }
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                holders.forEach { source -> source.actions?.invoke(kind) }
                LibrarySortButton(sort, grid, onSort = { sortKey = it.name }, onGrid = { grid = it })
            }
        }
        if (kind == SearchKind.Playlists) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (store != null) LibraryChip(stringResource(Res.string.playlist_new), selected = false) { creatingPlain = true }
                if (graph.mixedPlaylists != null) LibraryChip(stringResource(Res.string.mixed_new), selected = false) { creatingMixed = true }
                LibraryChip(stringResource(Res.string.smart_new), selected = false) { creatingSmart = true }
            }
        }
        val count = pluralStringResource(Res.plurals.library_items, hits.size, hits.size)
        val from = if (picks.isEmpty()) stringResource(Res.string.library_all_sources) else sources.filter { it.key in picks }.joinToString { it.label }
        AnimatedContent("$count · $from · ${stringResource(sort.label)}", transitionSpec = { fadeIn() togetherWith fadeOut() }) { line ->
            Text(
                line,
                style = TextStyle(fontSize = 12.5.sp, color = DesignColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        when {
            hits.isEmpty() && loading -> CenteredBox { PageLoadingIndicator() }
            hits.isEmpty() && failed.isEmpty() -> EmptyState(stringResource(Res.string.library_empty_kind), icon = kind.icon, onReload = null)
            else -> LazyVerticalGrid(
                columns = if (grid) GridCells.Adaptive(112.dp) else GridCells.Fixed(1),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = if (grid) 12.dp else 0.dp, end = if (grid) 12.dp else 0.dp, bottom = LocalMiniPlayerInset.current),
                horizontalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 0.dp),
                verticalArrangement = Arrangement.spacedBy(if (grid) 12.dp else 0.dp),
            ) {
                val full: (androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
                if (shownSources.any { refresh.stale.containsKey(slot(it)) }) item(key = "stale", span = full) { StaleShelvesNotice(refresh) }
                items(failed, key = { "failed:" + it.key }, span = { GridItemSpan(maxLineSpan) }) { source ->
                    Text(
                        stringResource(Res.string.library_source_failed, source.label),
                        style = TextStyle(fontSize = 13.5.sp, color = DesignColors.InkSecondary),
                        modifier = Modifier.fillMaxWidth().clickable { reloads++ }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                items(hits, key = { it.key }) { hit ->
                    Box(refreshMotion()) { if (grid) HitTile(hit, icons[hit.source], hit.open) else HitRow(hit, icons[hit.source], hit.open) }
                }
                if (loading) {
                    item(key = "loading", span = full) { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                }
            }
        }
    }
}

private enum class LibrarySort(val label: StringResource) {
    Name(Res.string.library_sort_name),
    NameDesc(Res.string.library_sort_name_desc),
    Artist(Res.string.library_sort_artist),
    Source(Res.string.library_sort_source),
}

/** The kinds as one connected button group, the picked one morphing into the pill. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibraryKindGroup(kinds: List<SearchKind>, kind: SearchKind, onPick: (SearchKind) -> Unit) {
    if (kinds.size < 2) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        kinds.forEachIndexed { index, entry ->
            ToggleButton(
                checked = kind == entry,
                onCheckedChange = { onPick(entry) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Text(stringResource(entry.label), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LibrarySortButton(sort: LibrarySort, grid: Boolean, onSort: (LibrarySort) -> Unit, onGrid: (Boolean) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(onClick = { open = true }, Modifier.size(width = 44.dp, height = 36.dp), shape = RoundedCornerShape(12.dp)) {
            Icon(Symbols.AutoMirrored.Filled.Sort, stringResource(Res.string.library_sort), Modifier.size(20.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(18.dp)) {
            MenuHeader(stringResource(Res.string.library_sort))
            LibrarySort.entries.forEach { entry ->
                DropdownMenuItem(
                    text = { Text(stringResource(entry.label)) },
                    trailingIcon = if (entry == sort) ({ Icon(Symbols.Default.Check, null) }) else null,
                    onClick = {
                        open = false
                        onSort(entry)
                    },
                )
            }
            MenuHeader(stringResource(Res.string.library_view))
            Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf(false to Res.string.library_view_list, true to Res.string.library_view_grid).forEachIndexed { index, (value, label) ->
                    ToggleButton(
                        checked = grid == value,
                        onCheckedChange = {
                            open = false
                            onGrid(value)
                        },
                        shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                    ) {
                        Icon(if (value) Symbols.Outlined.GridView else Symbols.AutoMirrored.Outlined.List, null, Modifier.size(18.dp))
                        Text(stringResource(label), Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuHeader(text: String) {
    Text(
        text.uppercase(),
        style = TextStyle(fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Medium, color = DesignColors.InkSecondary),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 4.dp),
    )
}

/** A library item as a grid tile: its art square (round for an artist), its name and subtitle under it. */
@Composable
private fun HitTile(hit: SearchHit, sourceIcon: ImageVector?, onClick: () -> Unit) {
    val shape = if (hit.round) CircleShape else RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(bottom = CardTextBottom)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape), contentAlignment = Alignment.Center) {
            ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 40.dp) }
        }
        Text(
            hit.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = CardTextInset, end = CardTextInset),
        )
        Row(Modifier.padding(horizontal = CardTextInset), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            sourceIcon?.let { Icon(it, null, Modifier.size(12.dp), tint = DesignColors.InkFaint) }
            Text(
                hit.subtitle.orEmpty(),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** The active server's playlists, albums, artists and songs; albums and songs arrive a page at a time. */
internal fun serverLibrarySource(
    key: String,
    label: String,
    server: MusicServer,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    scope: CoroutineScope,
    onReveal: (ServerReveal) -> Unit,
): LibrarySource = LibrarySource(key, server.account.kind.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    suspend fun cover(id: String?) = id?.let { runCatching { server.coverUrl(it, 200) }.getOrNull() }
    val cache = graph.playHistory?.screenCache
    val log = graph.logger?.fork("merged-library", mapOf("source" to key))
    val saveKey = librarySaveKey(server.account.id, kind)
    fun <M> paged(page: suspend (start: Int) -> List<M>): Flow<List<M>> = flow {
        val all = mutableListOf<M>()
        while (true) {
            val next = page(all.size)
            all += next
            emit(all.toList())
            if (next.size < SERVER_PAGE) break
        }
    }
    when (kind) {
        SearchKind.Playlists -> savedLibrary(cache, saveKey, ServerPlaylistsCodec, log, flow { emit(server.playlists()) }) { playlists ->
            playlists.map { playlist ->
                SearchHit(
                    "$key:p:${playlist.id}",
                    SearchKind.Playlists,
                    key,
                    playlist.name,
                    getPluralString(Res.plurals.n_songs, playlist.songCount, playlist.songCount),
                    null,
                ) { onReveal(ServerReveal.Playlist(playlist)) }
            }
        }
        SearchKind.Albums -> savedLibrary(cache, saveKey, ServerAlbumsCodec, log, paged { server.albums(AlbumSort.Name, start = it, count = SERVER_PAGE) }) { albums ->
            albums.map { album ->
                SearchHit("$key:a:${album.id}", SearchKind.Albums, key, album.name, album.artist, cover(album.coverId)) {
                    onReveal(ServerReveal.Album(album))
                }
            }
        }
        SearchKind.Artists -> savedLibrary(cache, saveKey, ServerArtistsCodec, log, flow { emit(server.albumArtists()) }) { artists ->
            artists.map { artist ->
                SearchHit("$key:r:${artist.id}", SearchKind.Artists, key, artist.name, null, cover(artist.coverId), round = true) {
                    onReveal(ServerReveal.Artist(artist))
                }
            }
        }
        SearchKind.Songs -> savedLibrary(
            cache,
            saveKey,
            ServerSongsCodec,
            log,
            paged { server.songs(SongSort.Title, LibraryFilter(), start = it, count = SERVER_PAGE) },
        ) { songs ->
            songs.mapIndexed { index, song ->
                SearchHit("$key:s:${song.id}", SearchKind.Songs, key, song.title, listOfNotNull(song.artist, song.album).joinToString(" · "), cover(song.coverId)) {
                    scope.launch { playServerSongs(server, songs, index, graph, coordinator) }
                }
            }
        }
        else -> liveLibrary(flow { emit(emptyList()) })
    }
}

/** This device's playlists, albums, artists and songs; albums and artists open in the device's Library. */
internal fun localLibrarySource(
    label: String,
    store: BetterMediaStore,
    coordinator: PlaybackCoordinator,
    mixed: MixedSongPlaylists?,
    mixedLabel: String,
    onMixed: (Long) -> Unit,
    smart: SmartPlaylists,
    smartLabel: String,
    onSmart: (Long) -> Unit,
    onPlaylist: (Long, String) -> Unit,
    onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
): LibrarySource = LibrarySource(AppSource.Local.key, AppSource.Local.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    liveLibrary(flow {
        if (kind == SearchKind.Playlists) {
            val device = withContext(Dispatchers.IO) { store.playlists() }.map { playlist ->
                SearchHit("l:p:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, null, null) { onPlaylist(playlist.id, playlist.name) }
            }
            val mixedHits = mixed?.playlists().orEmpty().map { playlist ->
                SearchHit("l:x:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, mixedLabel, playlist.thumbnailUrl) { onMixed(playlist.id) }
            }
            val smartHits = smart.all().map { playlist ->
                SearchHit("l:sm:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, smartLabel, null) { onSmart(playlist.id) }
            }
            emit(smartHits + mixedHits + device)
            return@flow
        }
        val all = withContext(Dispatchers.IO) { store.allItems() }
        emit(
            when (kind) {
                SearchKind.Albums -> all.filter { !it.album.isNullOrBlank() }.distinctBy { it.album!!.lowercase() }.map { song ->
                    SearchHit("l:a:${song.album}", SearchKind.Albums, AppSource.Local.key, song.album!!, song.artist, localArtUrl(song)) { onGroup(LibraryGroupKind.Album, song) }
                }
                SearchKind.Artists -> all.filter { !it.artist.isNullOrBlank() }.distinctBy { it.artist!!.lowercase() }.map { song ->
                    SearchHit("l:r:${song.artist}", SearchKind.Artists, AppSource.Local.key, song.artist!!, null, localArtUrl(song), round = true) {
                        onGroup(LibraryGroupKind.Artist, song)
                    }
                }
                SearchKind.Songs -> {
                    val songs = all.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                    songs.mapIndexed { index, song ->
                        SearchHit("l:s:${song.id}", SearchKind.Songs, AppSource.Local.key, song.title, listOfNotNull(song.artist, song.album).joinToString(" · "), localArtUrl(song)) {
                            coordinator.playLocal(songs, index)
                        }
                    }
                }
                else -> emptyList()
            },
        )
    })
}

/** The signed-in YouTube Music library's playlists, albums and artists; a tap opens the item's page. */
internal fun youtubeLibrarySource(label: String, graph: AppGraph, onOpen: (YtFeedItem) -> Unit): LibrarySource =
    LibrarySource(AppSource.YouTube.key, AppSource.YouTube.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists)) { kind ->
        val log = graph.logger?.fork("merged-library", mapOf("source" to AppSource.YouTube.key))
        val items = flow {
            emit(graph.engines.extractMusicLibrary(logger = log).sections.flatMap { it.items }.distinctBy { it.kind + it.id })
        }
        savedLibrary(graph.playHistory?.screenCache, "library:youtube", YtFeedItemsCodec, log, items) { all ->
            all.filter { item ->
                when (kind) {
                    SearchKind.Playlists -> item.kind == YtFeedItem.KIND_PLAYLIST && !item.album
                    SearchKind.Albums -> item.kind == YtFeedItem.KIND_PLAYLIST && item.album
                    SearchKind.Artists -> item.kind == YtFeedItem.KIND_CHANNEL
                    else -> false
                }
            }.map { item ->
                SearchHit(
                    "y:${item.kind}:${item.id}",
                    kind,
                    AppSource.YouTube.key,
                    item.title,
                    listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                    item.thumbs.largestThumbUrl(),
                    round = kind == SearchKind.Artists,
                ) { onOpen(item) }
            }
        }
    }

/** The podcasts followed; a tap opens the podcast's episodes. */
internal fun podcastLibrarySource(
    label: String,
    podcasts: PodcastFeature,
    tab: LibraryTabSlot?,
    onPage: (LibraryPage) -> Unit,
    onOpen: (Podcast) -> Unit,
): LibrarySource =
    LibrarySource(
        AppSource.Podcasts.key,
        AppSource.Podcasts.icon,
        label,
        setOf(SearchKind.Podcasts),
        actions = { kind -> if (kind == SearchKind.Podcasts) tab?.Actions(onPage) },
    ) {
        liveLibrary(flow {
            emit(
                podcasts.subscriptionsNow().map { podcast ->
                    SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
                },
            )
        })
    }

internal const val SERVER_PAGE = 500
private const val MAX_SAVED_LIBRARY_CHARS = 600_000

/** Where a server's [kind] list is saved in the screen cache. */
internal fun librarySaveKey(accountId: String, kind: SearchKind) = "library:$accountId:${kind.name}"
