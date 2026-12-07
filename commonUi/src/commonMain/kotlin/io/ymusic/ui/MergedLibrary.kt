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
import io.ymusic.ui.podcast.Podcast
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_empty_kind
import io.ymusic.ui.resources.library_source_failed
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.server.MusicServer
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.stringResource

/** One source's share of the Library: [load] lists what it holds, as [SearchHit]s of the [MergedLibraryKinds]. */
internal class LibrarySource(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val kinds: Set<SearchKind>,
    val load: suspend () -> List<SearchHit>,
)

internal val MergedLibraryKinds = listOf(SearchKind.Playlists, SearchKind.Podcasts)

/**
 * The Library of every active source at once: one kind at a time, every source's items in one list by name, with
 * the same chips as Search to keep one kind or one source.
 */
@Composable
internal fun MergedLibraryScreen(graph: AppGraph, sources: List<LibrarySource>) {
    var kind by rememberSaveable { mutableStateOf(MergedLibraryKinds.first()) }
    var only by rememberSaveable { mutableStateOf<String?>(null) }
    var reloads by remember { mutableStateOf(0) }
    val answers = remember { mutableStateMapOf<String, SourceAnswer>() }
    LaunchedEffect(sources.map { it.key }, reloads) {
        answers.keys.retainAll(sources.map { it.key }.toSet())
        coroutineScope {
            sources.forEach { source ->
                if (answers[source.key]?.failed == false) return@forEach
                answers[source.key] = SourceAnswer(null, false)
                launch {
                    answers[source.key] = try {
                        SourceAnswer(source.load(), false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("merged-library", mapOf("source" to source.key))?.log(Logger.Level.WARN, "a source's library failed to load", e)
                        SourceAnswer(emptyList(), true)
                    }
                }
            }
        }
    }
    val holders = sources.filter { kind in it.kinds }
    val shownSources = holders.filter { only == null || it.key == only }
    val hits = shownSources.flatMap { answers[it.key]?.hits.orEmpty() }.filter { it.kind == kind }.sortedBy { it.title.lowercase() }
    val loading = shownSources.any { answers[it.key]?.hits == null }
    val failed = shownSources.filter { answers[it.key]?.failed == true }
    val icons = sources.associate { it.key to it.icon }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(MergedLibraryKinds) { entry ->
                AppChip(stringResource(entry.label), selected = kind == entry, icon = entry.icon) { kind = entry }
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

/** The active server's playlists; a tap opens the playlist on the server's pages. */
internal fun serverLibrarySource(key: String, label: String, server: MusicServer, onReveal: (ServerReveal) -> Unit): LibrarySource =
    LibrarySource(key, AppSource.Server.icon, label, setOf(SearchKind.Playlists)) {
        server.playlists().map { playlist ->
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

/** This device's playlists; a tap opens the playlist in the device's Library. */
internal fun localLibrarySource(label: String, store: BetterMediaStore, onOpen: (Long, String) -> Unit): LibrarySource =
    LibrarySource(AppSource.Local.key, AppSource.Local.icon, label, setOf(SearchKind.Playlists)) {
        withContext(Dispatchers.IO) { store.playlists() }.map { playlist ->
            SearchHit("l:p:${playlist.id}", SearchKind.Playlists, AppSource.Local.key, playlist.name, null, null) { onOpen(playlist.id, playlist.name) }
        }
    }

/** The signed-in YouTube Music library's playlists; a tap opens the playlist's page. */
internal fun youtubeLibrarySource(label: String, graph: AppGraph, onOpen: (YtFeedItem) -> Unit): LibrarySource =
    LibrarySource(AppSource.YouTube.key, AppSource.YouTube.icon, label, setOf(SearchKind.Playlists)) {
        graph.engines.extractMusicLibrary(logger = graph.logger?.fork("merged-library"))
            .sections.flatMap { it.items }
            .filter { it.kind == YtFeedItem.KIND_PLAYLIST && !it.album }
            .distinctBy { it.id }
            .map { item ->
                SearchHit(
                    "y:p:${item.id}",
                    SearchKind.Playlists,
                    AppSource.YouTube.key,
                    item.title,
                    listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                    item.thumbs.largestThumbUrl(),
                ) { onOpen(item) }
            }
    }

/** The podcasts followed; a tap opens the podcast's episodes. */
internal fun podcastLibrarySource(label: String, coordinator: PlaybackCoordinator, onOpen: (Podcast) -> Unit): LibrarySource =
    LibrarySource(AppSource.Podcasts.key, AppSource.Podcasts.icon, label, setOf(SearchKind.Podcasts)) {
        coordinator.podcasts.subscriptionsNow().map { podcast ->
            SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
        }
    }
