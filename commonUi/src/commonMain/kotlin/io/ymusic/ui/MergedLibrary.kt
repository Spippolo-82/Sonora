package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.extractMusicLibrary
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.podcast.Podcast
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_source_failed
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.server.AlbumSort
import io.ymusic.ui.server.LibraryFilter
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerSong
import io.ymusic.ui.server.SongSort
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.stringResource

/**
 * One source's share of the Library: for each of its [kinds], [load] emits what it holds so far, growing as pages
 * arrive, and completes once it has everything.
 */
internal class LibrarySource(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val kinds: Set<SearchKind>,
    val load: (SearchKind) -> Flow<List<SearchHit>>,
)

private class LibraryAnswer(val hits: List<SearchHit>, val done: Boolean, val failed: Boolean)

internal val MergedLibraryKinds = listOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs, SearchKind.Podcasts)

/**
 * The Library of every active source at once: one kind at a time, every source's items in one list by name, with
 * the same chips as Search to keep one kind or one source. A kind loads when it is first shown.
 */
@Composable
internal fun MergedLibraryScreen(graph: AppGraph, sources: List<LibrarySource>) {
    val kinds = MergedLibraryKinds.filter { k -> sources.any { k in it.kinds } }
    var picked by rememberSaveable { mutableStateOf(MergedLibraryKinds.first()) }
    val kind = picked.takeIf { it in kinds } ?: kinds.firstOrNull() ?: return
    var only by rememberSaveable { mutableStateOf<String?>(null) }
    var reloads by remember { mutableStateOf(0) }
    val answers = remember { mutableStateMapOf<String, LibraryAnswer>() }
    fun slot(source: LibrarySource) = source.key + "|" + kind.name
    val holders = sources.filter { kind in it.kinds }
    LaunchedEffect(kind, holders.map { it.key }, reloads) {
        coroutineScope {
            holders.forEach { source ->
                val slot = slot(source)
                if (answers[slot]?.let { it.done && !it.failed } == true) return@forEach
                answers[slot] = LibraryAnswer(emptyList(), done = false, failed = false)
                launch {
                    try {
                        source.load(kind).collect { answers[slot] = LibraryAnswer(it, done = false, failed = false) }
                        answers[slot] = LibraryAnswer(answers[slot]?.hits.orEmpty(), done = true, failed = false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("merged-library", mapOf("source" to source.key, "kind" to kind.name))
                            ?.log(Logger.Level.WARN, "a source's library failed to load", e)
                        answers[slot] = LibraryAnswer(answers[slot]?.hits.orEmpty(), done = true, failed = true)
                    }
                }
            }
        }
    }
    val shownSources = holders.filter { only == null || it.key == only }
    val shownAnswers = shownSources.map { answers[slot(it)] }
    val hits = remember(shownAnswers) {
        shownAnswers.flatMap { it?.hits.orEmpty() }.distinctBy { it.key }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    }
    val loading = shownAnswers.any { it == null || !it.done }
    val failed = shownSources.filter { answers[slot(it)]?.failed == true }
    val icons = sources.associate { it.key to it.icon }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(kinds) { entry ->
                AppChip(stringResource(entry.label), selected = kind == entry, icon = entry.icon) { picked = entry }
            }
            if (holders.size > 1) {
                items(holders, key = { "src:" + it.key }) { source ->
                    AppChip(source.label, selected = only == source.key, icon = source.icon) { only = if (only == source.key) null else source.key }
                }
            }
        }
        when {
            hits.isEmpty() && loading -> CenteredBox { PageLoadingIndicator() }
            hits.isEmpty() && failed.isEmpty() -> EmptyState(stringResource(Res.string.library_empty_kind), icon = kind.icon, onReload = null)
            else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
                items(failed, key = { "failed:" + it.key }) { source ->
                    Text(
                        stringResource(Res.string.library_source_failed, source.label),
                        style = TextStyle(fontSize = 13.5.sp, color = DesignColors.InkSecondary),
                        modifier = Modifier.fillMaxWidth().clickable { reloads++ }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
                items(hits, key = { it.key }) { hit -> HitRow(hit, icons[hit.source], hit.open) }
                if (loading) {
                    item(key = "loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
                }
            }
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
): LibrarySource = LibrarySource(key, AppSource.Server.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    suspend fun cover(id: String?) = id?.let { runCatching { server.coverUrl(it, 200) }.getOrNull() }
    flow {
        when (kind) {
            SearchKind.Playlists -> emit(
                server.playlists().map { playlist ->
                    SearchHit(
                        "$key:p:${playlist.id}",
                        SearchKind.Playlists,
                        key,
                        playlist.name,
                        getPluralString(Res.plurals.n_songs, playlist.songCount, playlist.songCount),
                        null,
                    ) { onReveal(ServerReveal.Playlist(playlist)) }
                },
            )
            SearchKind.Albums -> {
                val all = mutableListOf<SearchHit>()
                while (true) {
                    val page = server.albums(AlbumSort.Name, start = all.size, count = SERVER_PAGE)
                    page.forEach { album ->
                        all += SearchHit("$key:a:${album.id}", SearchKind.Albums, key, album.name, album.artist, cover(album.coverId)) {
                            onReveal(ServerReveal.Album(album))
                        }
                    }
                    emit(all.toList())
                    if (page.size < SERVER_PAGE) break
                }
            }
            SearchKind.Artists -> emit(
                server.albumArtists().map { artist ->
                    SearchHit("$key:r:${artist.id}", SearchKind.Artists, key, artist.name, null, cover(artist.coverId), round = true) {
                        onReveal(ServerReveal.Artist(artist))
                    }
                },
            )
            SearchKind.Songs -> {
                val songs = mutableListOf<ServerSong>()
                val all = mutableListOf<SearchHit>()
                while (true) {
                    val page = server.songs(SongSort.Title, LibraryFilter(), start = songs.size, count = SERVER_PAGE)
                    page.forEach { song ->
                        val index = songs.size
                        songs += song
                        all += SearchHit("$key:s:${song.id}", SearchKind.Songs, key, song.title, listOfNotNull(song.artist, song.album).joinToString(" · "), cover(song.coverId)) {
                            scope.launch { playServerSongs(server, songs.toList(), index, graph, coordinator) }
                        }
                    }
                    emit(all.toList())
                    if (page.size < SERVER_PAGE) break
                }
            }
            else -> emit(emptyList())
        }
    }
}

/** This device's playlists, albums, artists and songs; albums and artists open in the device's Library. */
internal fun localLibrarySource(
    label: String,
    store: BetterMediaStore,
    coordinator: PlaybackCoordinator,
    onPlaylist: (Long, String) -> Unit,
    onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
): LibrarySource = LibrarySource(AppSource.Local.key, AppSource.Local.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)) { kind ->
    flow {
        if (kind == SearchKind.Playlists) {
            emit(
                withContext(Dispatchers.IO) { store.playlists() }.map { playlist ->
                    SearchHit("l:p:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, null, null) { onPlaylist(playlist.id, playlist.name) }
                },
            )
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
    }
}

/** The signed-in YouTube Music library's playlists, albums and artists; a tap opens the item's page. */
internal fun youtubeLibrarySource(label: String, graph: AppGraph, onOpen: (YtFeedItem) -> Unit): LibrarySource =
    LibrarySource(AppSource.YouTube.key, AppSource.YouTube.icon, label, setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists)) { kind ->
        flow {
            val items = graph.engines.extractMusicLibrary(logger = graph.logger?.fork("merged-library")).sections.flatMap { it.items }.distinctBy { it.kind + it.id }
            emit(
                items.filter { item ->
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
                },
            )
        }
    }

/** The podcasts followed; a tap opens the podcast's episodes. */
internal fun podcastLibrarySource(label: String, coordinator: PlaybackCoordinator, onOpen: (Podcast) -> Unit): LibrarySource =
    LibrarySource(AppSource.Podcasts.key, AppSource.Podcasts.icon, label, setOf(SearchKind.Podcasts)) {
        flow {
            emit(
                coordinator.podcasts.subscriptionsNow().map { podcast ->
                    SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
                },
            )
        }
    }

private const val SERVER_PAGE = 500
