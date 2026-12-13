package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.search
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.podcast.Podcast
import io.ymusic.ui.podcast.PodcastDirectory
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_tab_albums
import io.ymusic.ui.resources.library_tab_artists
import io.ymusic.ui.resources.library_tab_songs
import io.ymusic.ui.resources.nd_tab_playlists
import io.ymusic.ui.resources.search_all
import io.ymusic.ui.resources.search_empty_hint
import io.ymusic.ui.resources.search_everywhere_hint
import io.ymusic.ui.resources.search_kind_podcasts
import io.ymusic.ui.resources.search_kind_videos
import io.ymusic.ui.resources.search_no_results
import io.ymusic.ui.resources.search_recent
import io.ymusic.ui.resources.search_youtube_more
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerOffline
import io.ymusic.ui.server.ServerSong
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The kinds Search groups its results by, in the order it shows them. */
internal enum class SearchKind(val label: StringResource, val icon: ImageVector) {
    Songs(Res.string.library_tab_songs, Symbols.Outlined.MusicNote),
    Albums(Res.string.library_tab_albums, Symbols.Outlined.Album),
    Artists(Res.string.library_tab_artists, Symbols.Outlined.Person),
    Playlists(Res.string.nd_tab_playlists, Symbols.AutoMirrored.Outlined.QueueMusic),
    Podcasts(Res.string.search_kind_podcasts, Symbols.Outlined.Podcasts),
    Videos(Res.string.search_kind_videos, Symbols.Outlined.OndemandVideo),
}

/** One result: what it is, which source has it, and what a tap does. */
internal class SearchHit(
    val key: String,
    val kind: SearchKind,
    val source: String,
    val title: String,
    val subtitle: String?,
    val art: String?,
    val round: Boolean = false,
    val open: () -> Unit,
)

/** A source Search asks, keyed like [AppSettings.activeSources]. */
internal class SearchSource(val key: String, val icon: ImageVector, val label: String, val find: suspend (String) -> List<SearchHit>)

/** What a source's search answered: null while it runs. */
internal class SourceAnswer(val hits: List<SearchHit>?, val failed: Boolean)

/**
 * Android Auto's search on every screen: one field asks every active source at once; the results come grouped by
 * kind, four of each, with chips to keep one kind or one source; an empty field shows the recent searches.
 */
@Composable
internal fun UnifiedSearchScreen(
    graph: AppGraph,
    sources: List<SearchSource>,
    onSearchYouTube: ((String) -> Unit)?,
    onClose: () -> Unit,
    autoFocus: Boolean = false,
) {
    val settings = graph.settings
    val scope = rememberCoroutineScope()
    var field by remember { mutableStateOf(TextFieldValue("")) }
    val query = field.text.trim()
    var kind by remember { mutableStateOf<SearchKind?>(null) }
    var only by remember { mutableStateOf<String?>(null) }
    val answers = remember { mutableStateMapOf<String, SourceAnswer>() }
    val recentStored by remember(settings) { settings.flow(AppSettings.recentSearches) }.collectAsStateWithLifecycle()
    val recent = recentStored.lines().filter { it.isNotBlank() }
    fun keep(term: String) {
        val next = (listOf(term) + recent.filter { !it.equals(term, ignoreCase = true) }).take(RECENT_MAX)
        scope.launch { settings.put(AppSettings.recentSearches, next.joinToString("\n")) }
    }
    var voiceStatus by remember { mutableStateOf(VoiceStatus.Idle) }
    val voiceLevel = remember { mutableFloatStateOf(0f) }
    var voiceJob by remember { mutableStateOf<Job?>(null) }
    fun setField(text: String) {
        field = TextFieldValue(text, TextRange(text.length))
    }
    fun toggleVoice(listen: () -> Flow<SpeechEvent>) {
        val wasListening = voiceStatus == VoiceStatus.Listening
        voiceJob?.cancel()
        voiceJob = null
        voiceStatus = VoiceStatus.Idle
        if (wasListening) return
        voiceStatus = VoiceStatus.Listening
        voiceLevel.floatValue = 0f
        voiceJob = scope.launch {
            graph.player.setVoiceDucked(true)
            try {
                listen().collect { event ->
                    when (event) {
                        is SpeechEvent.Level -> voiceLevel.floatValue = event.value
                        is SpeechEvent.Partial -> setField(event.text)
                        is SpeechEvent.Final -> {
                            val term = event.text.trim()
                            setField(term)
                            if (term.isNotEmpty()) keep(term)
                            voiceStatus = VoiceStatus.Idle
                        }
                        SpeechEvent.NoMatch -> voiceStatus = VoiceStatus.Missed
                    }
                }
                if (voiceStatus == VoiceStatus.Listening) voiceStatus = VoiceStatus.Idle
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("unified-search")?.log(Logger.Level.WARN, "speech to text failed", e)
                voiceStatus = VoiceStatus.Missed
            } finally {
                graph.player.setVoiceDucked(false)
            }
        }
    }
    val sourceKeys = sources.map { it.key }
    LaunchedEffect(query, sourceKeys) {
        answers.clear()
        if (query.isEmpty()) return@LaunchedEffect
        delay(DEBOUNCE_MS)
        coroutineScope {
            sources.forEach { source ->
                answers[source.key] = SourceAnswer(null, false)
                launch {
                    answers[source.key] = try {
                        SourceAnswer(source.find(query), false)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("unified-search", mapOf("source" to source.key))?.log(Logger.Level.WARN, "a source's search failed", e)
                        SourceAnswer(emptyList(), true)
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        SearchInputBar(
            value = field,
            onValue = { field = it },
            onSubmit = { if (it.isNotBlank()) keep(it.trim()) },
            onBack = { if (field.text.isEmpty()) onClose() else field = TextFieldValue("") },
            autoFocus = autoFocus,
            placeholder = stringResource(Res.string.search_everywhere_hint),
            onVoice = graph.speechToText?.let { listen -> { toggleVoice(listen) } },
            voiceListening = voiceStatus == VoiceStatus.Listening,
            voiceLevel = { voiceLevel.floatValue },
        )
        if (query.isEmpty()) {
            RecentSearches(recent) { term ->
                field = TextFieldValue(term, androidx.compose.ui.text.TextRange(term.length))
            }
            return@Column
        }
        val hits = sources.filter { only == null || it.key == only }.flatMap { answers[it.key]?.hits.orEmpty() }.distinctBy { it.key }
        val loading = answers.values.any { it.hits == null }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { AppChip(stringResource(Res.string.search_all), selected = kind == null) { kind = null } }
            items(SearchKind.entries.filter { k -> hits.any { it.kind == k } || kind == k }) { entry ->
                AppChip(stringResource(entry.label), selected = kind == entry) { kind = if (kind == entry) null else entry }
            }
            if (sources.size > 1) {
                items(sources, key = { "src:" + it.key }) { source ->
                    AppChip(source.label, selected = only == source.key, icon = source.icon) { only = if (only == source.key) null else source.key }
                }
            }
        }
        val icons = sources.associate { it.key to it.icon }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
            if (onSearchYouTube != null && (only == null || only == AppSource.YouTube.key)) {
                item(key = "yt-more") {
                    Text(
                        stringResource(Res.string.search_youtube_more, query),
                        style = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
                        modifier = Modifier.fillMaxWidth().clickable {
                            keep(query)
                            onSearchYouTube(query)
                        }.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
            val kinds = if (kind == null) SearchKind.entries else listOf(kind!!)
            kinds.forEach { entry ->
                val ofKind = hits.filter { it.kind == entry }
                if (ofKind.isEmpty()) return@forEach
                item(key = "h:" + entry.name) {
                    KindHeader(stringResource(entry.label), ofKind.size, expandable = kind == null && ofKind.size > PREVIEW) { kind = entry }
                }
                val shown = if (kind == null) ofKind.take(PREVIEW) else ofKind
                items(shown, key = { it.key }) { hit ->
                    HitRow(hit, icons[hit.source]) {
                        keep(query)
                        hit.open()
                    }
                }
            }
            if (loading) {
                item(key = "loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
            } else if (hits.isEmpty()) {
                item(key = "none") {
                    Text(stringResource(Res.string.search_no_results), color = DesignColors.InkSecondary, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

@Composable
private fun RecentSearches(recent: List<String>, onPick: (String) -> Unit) {
    if (recent.isEmpty()) {
        EmptyState(stringResource(Res.string.search_empty_hint), icon = Symbols.Outlined.Search, onReload = null)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = LocalMiniPlayerInset.current)) {
        item {
            Text(
                stringResource(Res.string.search_recent),
                style = ShelfTitleStyle,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            )
        }
        items(recent) { term ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(term) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(Symbols.Outlined.History, null, tint = DesignColors.InkSecondary)
                Text(term, style = TextStyle(fontSize = 15.sp, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun KindHeader(title: String, count: Int, expandable: Boolean, onExpand: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (expandable) Modifier.clickable(onClick = onExpand) else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = ShelfTitleStyle)
        Text(" $count", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkSecondary), modifier = Modifier.weight(1f))
        if (expandable) Icon(Symbols.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DesignColors.InkSecondary)
    }
}

@Composable
internal fun HitRow(hit: SearchHit, sourceIcon: ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val shape = if (hit.round) CircleShape else RoundedCornerShape(10.dp)
        Box(Modifier.size(52.dp).clip(shape), contentAlignment = Alignment.Center) {
            ArtImage(hit.art, shape) { ThumbPlaceholder(hit.kind.icon, 24.dp) }
        }
        Column(Modifier.weight(1f)) {
            Text(hit.title, style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            hit.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        sourceIcon?.let { Icon(it, null, Modifier.size(16.dp), tint = DesignColors.InkFaint) }
    }
}

private const val PREVIEW = 4
private const val RECENT_MAX = 10
private const val DEBOUNCE_MS = 350L

/** The active server's songs, albums and artists; a song plays the found songs from it, the rest open the server's page. */
internal fun serverSearchSource(
    key: String,
    label: String,
    server: MusicServer,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    scope: kotlinx.coroutines.CoroutineScope,
    onReveal: (ServerReveal) -> Unit,
): SearchSource = SearchSource(key, server.account.kind.icon, label) { query ->
    val found = server.search(query)
    suspend fun cover(id: String?) = id?.let { runCatching { server.coverUrl(it, 200) }.getOrNull() }
    buildList {
        found.songs.forEachIndexed { index, song ->
            add(
                SearchHit("$key:s:${song.id}", SearchKind.Songs, key, song.title, listOfNotNull(song.artist, song.album).joinToString(" · "), cover(song.coverId)) {
                    scope.launch { playServerSongs(server, found.songs, index, graph, coordinator) }
                },
            )
        }
        found.albums.forEach { album ->
            add(
                SearchHit("$key:a:${album.id}", SearchKind.Albums, key, album.name, listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "), cover(album.coverId)) {
                    onReveal(ServerReveal.Album(album))
                },
            )
        }
        found.artists.forEach { artist ->
            add(SearchHit("$key:r:${artist.id}", SearchKind.Artists, key, artist.name, null, cover(artist.coverId), round = true) { onReveal(ServerReveal.Artist(artist)) })
        }
    }
}

internal suspend fun playServerSongs(server: MusicServer, songs: List<ServerSong>, index: Int, graph: AppGraph, coordinator: PlaybackCoordinator) {
    try {
        val (items, start) = ServerOffline.queue(server, songs, index, graph.downloads)
        coordinator.playServer(items, start)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        graph.logger?.fork("unified-search")?.log(Logger.Level.WARN, "a found server song failed to play", e)
    }
}

/** This device's songs, artists and albums, matched as the Library's own search matches them. */
internal fun localSearchSource(
    label: String,
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    onGroup: (LibraryGroupKind, MediaStoreItem) -> Unit,
): SearchSource? {
    val store = graph.mediaStore ?: return null
    return SearchSource(AppSource.Local.key, AppSource.Local.icon, label) { query ->
        val all = store.allItems()
        val songs = all.filter { it.title.contains(query, ignoreCase = true) || it.artist.orEmpty().contains(query, ignoreCase = true) }
        buildList {
            songs.forEachIndexed { index, song ->
                add(SearchHit("l:s:${song.id}", SearchKind.Songs, AppSource.Local.key, song.title, listOfNotNull(song.artist, song.album).joinToString(" · "), localArtUrl(song)) {
                    coordinator.playLocal(songs, index)
                })
            }
            all.filter { it.album.orEmpty().contains(query, ignoreCase = true) }.distinctBy { it.album!!.lowercase() }.forEach { song ->
                add(SearchHit("l:a:${song.album}", SearchKind.Albums, AppSource.Local.key, song.album!!, song.artist, localArtUrl(song)) { onGroup(LibraryGroupKind.Album, song) })
            }
            all.filter { it.artist.orEmpty().contains(query, ignoreCase = true) }.distinctBy { it.artist!!.lowercase() }.forEach { song ->
                add(SearchHit("l:r:${song.artist}", SearchKind.Artists, AppSource.Local.key, song.artist!!, null, localArtUrl(song), round = true) { onGroup(LibraryGroupKind.Artist, song) })
            }
        }
    }
}

/** The subscriptions that match first, then Apple's directory. */
internal fun podcastSearchSource(label: String, coordinator: PlaybackCoordinator, onOpen: (Podcast) -> Unit): SearchSource =
    SearchSource(AppSource.Podcasts.key, AppSource.Podcasts.icon, label) { query ->
        val subscribed = coordinator.podcasts.subscriptionsNow()
            .filter { it.title.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true) }
        val found = PodcastDirectory.search(query).filter { hit -> subscribed.none { it.feedUrl == hit.feedUrl } }
        (subscribed + found).map { podcast ->
            SearchHit("p:${podcast.feedUrl}", SearchKind.Podcasts, AppSource.Podcasts.key, podcast.title, podcast.author, podcast.imageUrl) { onOpen(podcast) }
        }
    }

/** YouTube's first page of results: videos play, playlists and channels open their pages. */
internal fun youtubeSearchSource(label: String, graph: AppGraph, coordinator: PlaybackCoordinator, onOpen: (YtFeedItem) -> Unit): SearchSource =
    SearchSource(AppSource.YouTube.key, AppSource.YouTube.icon, label) { query ->
        graph.engines.search(query = query, logger = graph.logger?.fork("unified-search"))
            .sections.flatMap { it.items }
            .mapNotNull { item ->
                val kind = when (item.kind) {
                    YtFeedItem.KIND_VIDEO -> SearchKind.Videos
                    YtFeedItem.KIND_PLAYLIST -> if (item.album) SearchKind.Albums else SearchKind.Playlists
                    YtFeedItem.KIND_CHANNEL -> SearchKind.Artists
                    else -> return@mapNotNull null
                }
                SearchHit(
                    "y:${item.kind}:${item.id}",
                    kind,
                    AppSource.YouTube.key,
                    item.title,
                    listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · "),
                    item.thumbs.largestThumbUrl(),
                    round = kind == SearchKind.Artists,
                ) {
                    if (kind == SearchKind.Videos) coordinator.playNow(item) else onOpen(item)
                }
            }
            .distinctBy { it.key }
    }
