package io.ymusic.ui.podcast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.player.PlayableItem
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DesignColors
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PodcastTab
import io.ymusic.ui.errorText
import io.ymusic.ui.formatShortDate
import io.ymusic.ui.load
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.podcast_add_feed
import io.ymusic.ui.resources.podcast_empty
import io.ymusic.ui.resources.podcast_episodes
import io.ymusic.ui.resources.podcast_latest
import io.ymusic.ui.resources.podcast_left
import io.ymusic.ui.resources.podcast_mark_played
import io.ymusic.ui.resources.podcast_mark_unplayed
import io.ymusic.ui.resources.podcast_network
import io.ymusic.ui.resources.podcast_no_results
import io.ymusic.ui.resources.podcast_not_a_feed
import io.ymusic.ui.resources.podcast_opml
import io.ymusic.ui.resources.podcast_opml_export
import io.ymusic.ui.resources.podcast_opml_exported
import io.ymusic.ui.resources.podcast_opml_import
import io.ymusic.ui.resources.podcast_opml_imported
import io.ymusic.ui.resources.podcast_opml_invalid
import io.ymusic.ui.resources.podcast_search
import io.ymusic.ui.resources.podcast_search_hint
import io.ymusic.ui.resources.podcast_subscribe
import io.ymusic.ui.resources.podcast_subscribed
import io.ymusic.ui.resources.podcast_unsubscribe
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okio.IOException
import okio.buffer
import okio.use
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Podcasts as a source picks [page]; null (the wide layout) shows search and subscriptions together. */
@Composable
fun PodcastScreen(graph: AppGraph, coordinator: PlaybackCoordinator, page: PodcastTab? = null) {
    val store = coordinator.podcasts
    val subscriptions by store.subscriptions.collectAsState(store.subscriptionsNow())
    var open by remember(page) { mutableStateOf<Podcast?>(null) }
    val shown = open
    when {
        shown != null -> PodcastPage(graph, coordinator, shown, subscribed = subscriptions.any { it.feedUrl == shown.feedUrl }, onBack = { open = null })
        page == PodcastTab.Home -> LatestEpisodes(graph, coordinator, subscriptions, onOpen = { open = it })
        else -> PodcastHome(
            graph,
            coordinator,
            subscriptions,
            searching = page != PodcastTab.Library,
            listing = page != PodcastTab.Search,
            onOpen = { open = it },
        )
    }
}

/** The newest episodes of every subscription, newest first. */
@Composable
private fun LatestEpisodes(graph: AppGraph, coordinator: PlaybackCoordinator, subscriptions: List<Podcast>, onOpen: (Podcast) -> Unit) {
    val scope = rememberCoroutineScope()
    val progress by coordinator.podcasts.progress.collectAsState(emptyMap())
    var latest by remember(subscriptions) { mutableStateOf<List<Pair<Podcast, Episode>>?>(null) }
    var failed by remember(subscriptions) { mutableStateOf<String?>(null) }
    LaunchedEffect(subscriptions) {
        if (subscriptions.isEmpty()) {
            latest = emptyList()
            return@LaunchedEffect
        }
        val gate = Semaphore(4)
        val feeds = coroutineScope {
            subscriptions.map { podcast ->
                async {
                    gate.withPermit {
                        try {
                            PodcastDirectory.fetch(podcast.feedUrl)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            failed = loadError(graph, e, "E95002", "loading a podcast feed for the latest episodes failed")
                            null
                        }
                    }
                }
            }.awaitAll()
        }
        latest = feeds.filterNotNull().flatMap { feed -> feed.episodes.take(PER_PODCAST).map { feed.podcast to it } }
            .sortedByDescending { it.second.publishedMs ?: 0L }
            .take(MAX_QUEUE)
    }
    val episodes = latest
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current),
    ) {
        item {
            Text(
                stringResource(Res.string.podcast_latest),
                style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = DesignColors.Ink),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            when {
                subscriptions.isEmpty() -> Hint(stringResource(Res.string.podcast_empty))
                episodes == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                episodes.isEmpty() -> Hint(failed ?: stringResource(Res.string.podcast_no_results))
            }
        }
        val list = episodes.orEmpty()
        items(list.size, key = { list[it].second.audioUrl }) { index ->
            val (podcast, episode) = list[index]
            EpisodeRow(
                episode = episode,
                state = progress[episode.audioUrl],
                podcastTitle = podcast.title,
                onOpenPodcast = { onOpen(podcast) },
                onPlay = {
                    val queue = list.drop(index).map { (p, e) -> e.toPlayable(p) }
                    coordinator.podcastProgress.track(queue.map { it.uri })
                    coordinator.playServer(queue, 0)
                },
                onTogglePlayed = { played ->
                    scope.launch { coordinator.podcasts.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                },
            )
        }
    }
}

@Composable
private fun PodcastHome(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    subscriptions: List<Podcast>,
    searching: Boolean,
    listing: Boolean,
    onOpen: (Podcast) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Podcast>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val isUrl = query.trim().startsWith("http://") || query.trim().startsWith("https://")

    fun submit() {
        val term = query.trim()
        if (term.isEmpty() || busy) return
        busy = true
        error = null
        scope.launch {
            try {
                if (isUrl) {
                    val feed = PodcastDirectory.fetch(term)
                    coordinator.podcasts.subscribe(feed.podcast)
                    query = ""
                    results = null
                    onOpen(feed.podcast)
                } else {
                    results = PodcastDirectory.search(term)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = loadError(graph, e, "E95001", "podcast search or feed failed")
            } finally {
                busy = false
            }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (searching) {
                    AppTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = stringResource(Res.string.podcast_search_hint),
                        modifier = Modifier.fillMaxWidth(),
                        autoFocus = results == null && query.isEmpty(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { submit() }, onDone = { submit() }),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (searching) {
                        TextButton(enabled = query.isNotBlank() && !busy, onClick = ::submit) {
                            Text(stringResource(if (isUrl) Res.string.podcast_add_feed else Res.string.podcast_search), color = DesignColors.Accent)
                        }
                    }
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.weight(1f))
                    if (listing) OpmlButtons(graph, coordinator, subscriptions)
                }
                error?.let { Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary)) }
            }
        }
        val found = results
        if (found != null) {
            if (found.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Hint(stringResource(Res.string.podcast_no_results), inset = false) }
            }
            items(found, key = { "r" + it.feedUrl }) { podcast -> PodcastTile(podcast) { onOpen(podcast) } }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
        }
        if (listing && subscriptions.isEmpty() && found == null) {
            item(span = { GridItemSpan(maxLineSpan) }) { Hint(stringResource(Res.string.podcast_empty), inset = false) }
        }
        if (listing && found == null) items(subscriptions, key = { it.feedUrl }) { podcast -> PodcastTile(podcast) { onOpen(podcast) } }
    }
}

@Composable
private fun PodcastTile(podcast: Podcast, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ArtImage(podcast.imageUrl, RoundedCornerShape(12.dp)) { Icon(Icons.Outlined.Podcasts, null, tint = DesignColors.InkSecondary, modifier = Modifier.size(48.dp)) }
        }
        Text(podcast.title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        if (podcast.author.isNotEmpty()) {
            Text(podcast.author, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun PodcastPage(graph: AppGraph, coordinator: PlaybackCoordinator, podcast: Podcast, subscribed: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var feed by remember(podcast.feedUrl) { mutableStateOf<PodcastFeed?>(null) }
    var error by remember(podcast.feedUrl) { mutableStateOf<String?>(null) }
    val progress by coordinator.podcasts.progress.collectAsState(emptyMap())
    LaunchedEffect(podcast.feedUrl) {
        try {
            val loaded = PodcastDirectory.fetch(podcast.feedUrl)
            feed = loaded
            if (subscribed && loaded.podcast != podcast) coordinator.podcasts.subscribe(loaded.podcast)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = loadError(graph, e, "E95002", "loading a podcast feed failed")
        }
    }
    val episodes = feed?.episodes.orEmpty()
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp + LocalMiniPlayerInset.current),
    ) {
        item {
            IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back))
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(120.dp)) {
                    ArtImage(podcast.imageUrl, RoundedCornerShape(12.dp)) { Icon(Icons.Outlined.Podcasts, null, tint = DesignColors.InkSecondary) }
                }
                Column(Modifier.weight(1f)) {
                    Text(podcast.title, style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DesignColors.Ink), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (podcast.author.isNotEmpty()) Text(podcast.author, style = TextStyle(fontSize = 14.sp, color = DesignColors.InkSecondary))
                    TextButton(onClick = {
                        scope.launch { if (subscribed) coordinator.podcasts.unsubscribe(podcast.feedUrl) else coordinator.podcasts.subscribe(feed?.podcast ?: podcast) }
                    }) {
                        Text(stringResource(if (subscribed) Res.string.podcast_unsubscribe else Res.string.podcast_subscribe), color = DesignColors.Accent)
                    }
                    if (subscribed) Text(stringResource(Res.string.podcast_subscribed), style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary))
                }
            }
            feed?.description?.takeIf { it.isNotEmpty() }?.let {
                Text(it, style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(16.dp))
            }
            when {
                error != null -> Hint(error!!)
                feed == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                else -> Text(
                    stringResource(Res.string.podcast_episodes, episodes.size),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
        items(episodes.size, key = { episodes[it].audioUrl }) { index ->
            val episode = episodes[index]
            EpisodeRow(
                episode = episode,
                state = progress[episode.audioUrl],
                onPlay = {
                    val queue = episodes.drop(index).take(MAX_QUEUE).map { it.toPlayable(podcast) }
                    coordinator.podcastProgress.track(queue.map { it.uri })
                    coordinator.playServer(queue, 0)
                },
                onTogglePlayed = { played ->
                    scope.launch { coordinator.podcasts.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                },
            )
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    state: EpisodeState?,
    onPlay: () -> Unit,
    onTogglePlayed: (Boolean) -> Unit,
    podcastTitle: String? = null,
    onOpenPodcast: (() -> Unit)? = null,
) {
    val played = state?.played == true
    Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                episode.title,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (played) DesignColors.InkFaint else DesignColors.Ink),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (podcastTitle != null) {
                Text(
                    podcastTitle,
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onOpenPodcast != null) Modifier.clickable(onClick = onOpenPodcast) else Modifier,
                )
            }
            val duration = episode.durationMs
            val position = state?.positionMs?.takeIf { !played && it > 0 }
            val meta = listOfNotNull(
                episode.publishedMs?.let { formatShortDate(it) },
                when {
                    position != null && duration != null -> stringResource(Res.string.podcast_left, minutes(duration - position))
                    duration != null -> minutes(duration)
                    else -> null
                },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary))
            if (position != null && duration != null && duration > 0) {
                LinearProgressIndicator(
                    progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = DesignColors.Accent,
                    trackColor = DesignColors.Divider,
                )
            }
        }
        IconButton(onClick = { onTogglePlayed(!played) }) {
            Icon(
                if (played) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                stringResource(if (played) Res.string.podcast_mark_unplayed else Res.string.podcast_mark_played),
                tint = if (played) DesignColors.Accent else DesignColors.InkSecondary,
            )
        }
    }
}

@Composable
private fun Hint(text: String, inset: Boolean = true) {
    Text(
        text,
        style = TextStyle(fontSize = 14.sp, color = DesignColors.InkSecondary),
        modifier = Modifier.padding(horizontal = if (inset) 16.dp else 0.dp, vertical = 16.dp),
    )
}

private fun minutes(ms: Long): String {
    val total = (ms / 60_000).coerceAtLeast(1)
    return if (total >= 60) "${total / 60} h ${total % 60} min" else "$total min"
}

private fun Episode.toPlayable(podcast: Podcast) = PlayableItem.LocalMedia(
    uri = audioUrl,
    title = title,
    artist = podcast.title,
    album = podcast.author.ifEmpty { null },
    thumbnailUrl = imageUrl ?: podcast.imageUrl,
    durationMs = durationMs,
)

private suspend fun loadError(graph: AppGraph, e: Exception, fallbackCode: String, what: String): String {
    graph.logger?.fork("podcasts")?.log(Logger.Level.WARN, what, e)
    if (e is NotAFeedException) return getString(Res.string.podcast_not_a_feed)
    if (e is IOException) return getString(Res.string.podcast_network)
    return errorText(e.errorCode() ?: fallbackCode).load()
}

private const val MAX_QUEUE = 50
private const val PER_PODCAST = 10

/** Import and export of subscriptions as OPML, where the platform can open and create files. */
@Composable
private fun OpmlButtons(graph: AppGraph, coordinator: PlaybackCoordinator, subscriptions: List<Podcast>) {
    val showSnackbar = LocalSnackbar.current
    val store = coordinator.podcasts
    val log = graph.logger?.fork("podcast-opml")
    var menu by remember { mutableStateOf(false) }
    val open = graph.openDocument
    val create = graph.createDocument
    if (open == null && create == null) return
    fun job(code: String, what: String, block: suspend () -> String?) {
        graph.processScope.launch {
            val message = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidOpmlException) {
                log?.log(Logger.Level.INFO, what, e)
                getString(Res.string.podcast_opml_invalid)
            } catch (e: Exception) {
                loadError(graph, e, code, what)
            }
            message?.let(showSnackbar)
        }
    }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, stringResource(Res.string.podcast_opml)) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (open != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.podcast_opml_import)) },
                    onClick = {
                        menu = false
                        job("E95003", "importing podcasts from OPML failed") {
                            val source = open(listOf("text/x-opml", "text/xml", "application/xml", "application/octet-stream", "text/plain"))
                                ?: return@job null
                            val text = withContext(Dispatchers.IO) { source.buffer().use { it.readUtf8() } }
                            val podcasts = readOpml(text)
                            val added = store.subscribeAll(podcasts)
                            graph.processScope.launch { completeDetails(store, podcasts.filter { it.imageUrl == null }, log) }
                            getString(Res.string.podcast_opml_imported, added)
                        }
                    },
                )
            }
            if (create != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.podcast_opml_export)) },
                    enabled = subscriptions.isNotEmpty(),
                    onClick = {
                        menu = false
                        job("E95004", "exporting podcasts to OPML failed") {
                            val sink = create("sonora-podcasts.opml", "text/x-opml") ?: return@job null
                            val list = store.subscriptionsNow()
                            withContext(Dispatchers.IO) { sink.buffer().use { it.writeUtf8(writeOpml(list)) } }
                            getString(Res.string.podcast_opml_exported, list.size)
                        }
                    },
                )
            }
        }
    }
}

/** Fills in artwork and authors that an OPML file does not carry, a few feeds at a time. */
private suspend fun completeDetails(store: PodcastStore, podcasts: List<Podcast>, log: Logger?) {
    val gate = Semaphore(4)
    coroutineScope {
        podcasts.forEach { podcast ->
            launch {
                gate.withPermit {
                    try {
                        store.refresh(PodcastDirectory.fetch(podcast.feedUrl).podcast)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.log(Logger.Level.INFO, "an imported feed could not be read for its details", e)
                    }
                }
            }
        }
    }
}
