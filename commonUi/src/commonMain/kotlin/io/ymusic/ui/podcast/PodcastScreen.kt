package io.ymusic.ui.podcast

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.ActionIcon
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.ArtImage
import io.ymusic.ui.DesignColors
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LatestEpisodesCodec
import io.ymusic.ui.LocalMiniPlayerInset
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.LocalShelfRefresh
import io.ymusic.ui.LocalSnackbar
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.NestedBackHandler
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PageSlide
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PodcastFeedCodec
import io.ymusic.ui.PodcastTab
import io.ymusic.ui.ShelfRefresh
import io.ymusic.ui.ShelfTitleStyle
import io.ymusic.ui.Showcase
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseCoverShape
import io.ymusic.ui.ShowcaseSlide
import io.ymusic.ui.StaleShelvesNotice
import io.ymusic.ui.errorText
import io.ymusic.ui.formatShortDate
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.load
import io.ymusic.ui.rememberCachedLoad
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_back
import io.ymusic.ui.resources.podcast_add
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
import io.ymusic.ui.resources.podcast_subscriptions
import io.ymusic.ui.resources.podcast_unsubscribe
import io.ymusic.ui.resources.showcase_episodes
import io.ymusic.ui.resources.showcase_latest_episode
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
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

/**
 * Podcasts as a source picks [page]: Home shows the latest episodes and the subscriptions, Library the
 * subscriptions, Search the directory. A subscription opens on its episodes; + opens the search to add one.
 */
@Composable
fun PodcastScreen(graph: AppGraph, coordinator: PlaybackCoordinator, page: PodcastTab? = null) {
    val store = coordinator.podcasts
    val subscriptions by store.subscriptions.collectAsState(store.subscriptionsNow())
    var open by remember(page) { mutableStateOf<Podcast?>(null) }
    var adding by remember(page) { mutableStateOf(false) }
    NestedBackHandler(enabled = open != null || adding) { if (open != null) open = null else adding = false }
    val reveal by coordinator.podcastReveal.collectAsState()
    LaunchedEffect(reveal) {
        val podcast = reveal ?: return@LaunchedEffect
        coordinator.podcastReveal.value = null
        adding = false
        open = podcast
    }
    val shown = open
    PageSlide(shown ?: adding, (if (adding) 1 else 0) + (if (shown != null) 1 else 0)) {
        when {
            shown != null -> PodcastPage(graph, coordinator, shown, subscribed = subscriptions.any { it.feedUrl == shown.feedUrl }, onBack = { open = null })
            adding || page == PodcastTab.Search -> PodcastHome(
                graph,
                coordinator,
                subscriptions,
                searching = true,
                listing = false,
                onOpen = { open = it },
                onBack = if (adding) ({ adding = false }) else null,
            )
            else -> PodcastOverview(
                graph,
                coordinator,
                subscriptions,
                showLatest = page != PodcastTab.Library,
                onOpen = { open = it },
                onAdd = { adding = true },
            )
        }
    }
}

/** The newest episodes of every subscription, newest first: null while they load, and why the last feed failed. */
@Composable
internal fun rememberLatestEpisodes(
    graph: AppGraph,
    subscriptions: List<Podcast>,
    refresh: ShelfRefresh? = LocalShelfRefresh.current,
): Pair<List<Pair<Podcast, Episode>>?, String?> {
    if (subscriptions.isEmpty()) return emptyList<Pair<Podcast, Episode>>() to null
    var failed by remember { mutableStateOf<String?>(null) }
    val loaded = rememberCachedLoad("podcasts:latest", LatestEpisodesCodec, subscriptions.map { it.feedUrl }.hashCode(), refresh) {
        failed = null
        var firstError: Exception? = null
        val latest = PodcastDirectory.latest(subscriptions, PER_PODCAST, MAX_QUEUE) { e ->
            if (firstError == null) firstError = e
            failed = loadError(graph, e, "E95002", "loading a podcast feed for the latest episodes failed")
        }
        // Every feed failed: keep what was saved rather than an empty row.
        firstError?.takeIf { latest.isEmpty() }?.let { throw it }
        latest
    }
    return (loaded.value ?: emptyList<Pair<Podcast, Episode>>().takeIf { loaded.error != null }) to failed.takeIf { !loaded.stale }
}

/** The latest episodes as a row of cards, then the subscriptions as a grid headed by + to add one. */
@Composable
private fun PodcastOverview(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    subscriptions: List<Podcast>,
    showLatest: Boolean,
    onOpen: (Podcast) -> Unit,
    onAdd: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val progress by coordinator.podcasts.progress.collectAsState(emptyMap())
    val refresh = remember { ShelfRefresh() }
    val (latest, failed) = if (showLatest) rememberLatestEpisodes(graph, subscriptions, refresh) else (emptyList<Pair<Podcast, Episode>>() to null)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + LocalMiniPlayerInset.current),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (refresh.stale.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "stale") { StaleShelvesNotice(refresh) }
        if (showLatest && !latest.isNullOrEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "showcase") {
                PodcastShowcase(coordinator, latest, Modifier.bleed(16.dp).layout { measurable, constraints ->
                    val top = 8.dp.roundToPx()
                    val placeable = measurable.measure(constraints)
                    layout(placeable.width, placeable.height - top) { placeable.place(0, -top) }
                }, onOpen)
            }
        }
        if (showLatest && subscriptions.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle(stringResource(Res.string.podcast_latest))
                    when {
                        latest == null -> Box(Modifier.fillMaxWidth().height(EPISODE_CARD + 72.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                        latest.isEmpty() -> Hint(failed ?: stringResource(Res.string.podcast_no_results), inset = false)
                        else -> LazyRow(
                            modifier = Modifier.bleed(16.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(latest.size, key = { latest[it].second.audioUrl }) { index ->
                                val (podcast, episode) = latest[index]
                                EpisodeCard(
                                    podcast,
                                    episode,
                                    progress[episode.audioUrl],
                                    onPlay = {
                                        val queue = latest.drop(index).map { (p, e) -> e.toPlayable(p) }
                                        coordinator.podcastProgress.track(queue.map { it.uri })
                                        coordinator.playServer(queue, 0)
                                    },
                                    onOpenPodcast = { onOpen(podcast) },
                                    onTogglePlayed = { played ->
                                        scope.launch { coordinator.podcasts.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SectionTitle(stringResource(Res.string.podcast_subscriptions)) }
                OpmlButtons(graph, coordinator, subscriptions)
                ActionIcon(Symbols.Default.Add, stringResource(Res.string.podcast_add), tint = DesignColors.Accent, onClick = onAdd)
            }
        }
        if (subscriptions.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.Start) {
                    Hint(stringResource(Res.string.podcast_empty), inset = false)
                    Button(onClick = onAdd) {
                        Icon(Symbols.Default.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.podcast_add))
                    }
                }
            }
        }
        items(subscriptions, key = { it.feedUrl }) { podcast -> PodcastTile(podcast) { onOpen(podcast) } }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = ShelfTitleStyle,
        modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
    )
}

internal val EPISODE_CARD = 150.dp

/** A latest episode: its picture (else the podcast's), how far it was listened to, its title, podcast and date. */
/** The grid's own padding would clip a full-width child at the screen's edges. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val bleed = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + 2 * bleed, minWidth = constraints.minWidth + 2 * bleed))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
}

/** Home's [Showcase]: a subscription per page with its newest episode, which Play starts. */
@Composable
private fun PodcastShowcase(coordinator: PlaybackCoordinator, latest: List<Pair<Podcast, Episode>>, modifier: Modifier, onOpen: (Podcast) -> Unit) {
    val newest = remember(latest) { latest.distinctBy { it.first.feedUrl }.shuffled().take(10) }
    Box(modifier) {
        Showcase(newest, busy = false, key = { it.second.audioUrl }) { (podcast, episode) ->
            ShowcaseSlide(
                title = podcast.title,
                subtitle = episode.title,
                facts = listOfNotNull(episode.publishedMs?.let { formatShortDate(it) }, episode.durationMs?.let { minutes(it) }, podcast.author.takeIf { it.isNotBlank() }).joinToString(" · "),
                onOpen = { onOpen(podcast) },
                primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.showcase_latest_episode), onClick = {
                    val queue = listOf(episode.toPlayable(podcast))
                    coordinator.podcastProgress.track(queue.map { it.uri })
                    coordinator.playServer(queue, 0)
                }),
                secondary = ShowcaseAction(Symbols.AutoMirrored.Outlined.List, stringResource(Res.string.showcase_episodes), onClick = { onOpen(podcast) }),
            ) {
                ArtImage(podcast.imageUrl ?: episode.imageUrl, ShowcaseCoverShape) {
                    Icon(Symbols.Outlined.Podcasts, null, tint = DesignColors.InkSecondary, modifier = Modifier.size(48.dp))
                }
            }
        }
    }
}

@Composable
internal fun EpisodeCard(
    podcast: Podcast,
    episode: Episode,
    state: EpisodeState?,
    onPlay: () -> Unit,
    onOpenPodcast: () -> Unit,
    onTogglePlayed: (Boolean) -> Unit,
) {
    val played = state?.played == true
    val duration = episode.durationMs
    val position = state?.positionMs?.takeIf { !played && it > 0 }
    val size = EPISODE_CARD * LocalShelfLayout.current.scale
    Column(Modifier.width(size).clip(RoundedCornerShape(20.dp)).clickable(onClick = onPlay)) {
        Box(Modifier.size(size).clip(RoundedCornerShape(20.dp))) {
            ArtImage(episode.imageUrl ?: podcast.imageUrl, RoundedCornerShape(20.dp)) {
                Icon(Symbols.Outlined.Podcasts, null, tint = DesignColors.InkSecondary, modifier = Modifier.size(48.dp))
            }
            if (played) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
            if (position != null && duration != null && duration > 0) {
                LinearProgressIndicator(
                    progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                    color = DesignColors.Accent,
                    trackColor = Color.Black.copy(alpha = 0.35f),
                )
            }
        }
        Text(
            episode.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (played) DesignColors.InkFaint else DesignColors.Ink),
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            podcast.title,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Accent),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clickable(onClick = onOpenPodcast),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val meta = listOfNotNull(
                episode.publishedMs?.let { formatShortDate(it) },
                when {
                    position != null && duration != null -> stringResource(Res.string.podcast_left, minutes(duration - position))
                    duration != null -> minutes(duration)
                    else -> null
                },
            ).joinToString(" · ")
            Text(meta, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            ActionIcon(
                if (played) Symbols.Outlined.CheckCircle else Symbols.Outlined.RadioButtonUnchecked,
                stringResource(if (played) Res.string.podcast_mark_unplayed else Res.string.podcast_mark_played),
                iconSize = 18.dp,
                hitSize = 32.dp,
                tint = if (played) DesignColors.Accent else DesignColors.InkSecondary,
            ) { onTogglePlayed(!played) }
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
    onBack: (() -> Unit)? = null,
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
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                        Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back))
                    }
                }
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
            ArtImage(podcast.imageUrl, RoundedCornerShape(20.dp)) { Icon(Symbols.Outlined.Podcasts, null, tint = DesignColors.InkSecondary, modifier = Modifier.size(48.dp)) }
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
    var error by remember(podcast.feedUrl) { mutableStateOf<String?>(null) }
    val progress by coordinator.podcasts.progress.collectAsState(emptyMap())
    val refresh = remember(podcast.feedUrl) { ShelfRefresh() }
    val loaded = rememberCachedLoad("podcast:${podcast.feedUrl}", PodcastFeedCodec, 0, refresh) {
        val fresh = try {
            PodcastDirectory.fetch(podcast.feedUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = loadError(graph, e, "E95002", "loading a podcast feed failed")
            throw e
        }
        if (subscribed && fresh.podcast != podcast) coordinator.podcasts.subscribe(fresh.podcast)
        fresh
    }
    val feed = loaded.value
    val episodes = feed?.episodes.orEmpty()
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp + LocalMiniPlayerInset.current),
    ) {
        item {
            StaleShelvesNotice(refresh)
            IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
                Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.nd_back))
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(120.dp)) {
                    ArtImage(podcast.imageUrl, RoundedCornerShape(20.dp)) { Icon(Symbols.Outlined.Podcasts, null, tint = DesignColors.InkSecondary) }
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
                feed == null && error != null -> Hint(error!!)
                feed == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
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
                imageUrl = episode.imageUrl ?: podcast.imageUrl,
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
    imageUrl: String? = null,
) {
    val played = state?.played == true
    Row(Modifier.fillMaxWidth().clickable(onClick = onPlay).padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (imageUrl != null) {
            Box(Modifier.padding(end = 12.dp).size(56.dp).clip(RoundedCornerShape(12.dp))) {
                ArtImage(imageUrl, RoundedCornerShape(12.dp)) { Icon(Symbols.Outlined.Podcasts, null, tint = DesignColors.InkSecondary) }
                if (played) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
            }
        }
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
                if (played) Symbols.Outlined.CheckCircle else Symbols.Outlined.RadioButtonUnchecked,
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

private suspend fun loadError(graph: AppGraph, e: Exception, fallbackCode: String, what: String): String {
    graph.logger?.fork("podcasts")?.log(Logger.Level.WARN, what, e)
    if (e is NotAFeedException) return getString(Res.string.podcast_not_a_feed)
    if (e is IOException) return getString(Res.string.podcast_network)
    return errorText(e.errorCode() ?: fallbackCode).load()
}

private const val MAX_QUEUE = 50
private const val PER_PODCAST = 10

/** The Library's Podcast tab: import or export OPML, and + to find a podcast to follow. */
@Composable
internal fun PodcastLibraryActions(graph: AppGraph, coordinator: PlaybackCoordinator, onAdd: () -> Unit) {
    val store = coordinator.podcasts
    val subscriptions by store.subscriptions.collectAsState(store.subscriptionsNow())
    OpmlButtons(graph, coordinator, subscriptions)
    ActionIcon(Symbols.Default.Add, stringResource(Res.string.podcast_add), tint = DesignColors.Accent, onClick = onAdd)
}

/** Import and export of subscriptions as OPML, where the platform can open and create files. */
@Composable
private fun OpmlButtons(graph: AppGraph, coordinator: PlaybackCoordinator, subscriptions: List<Podcast>) {
    val showSnackbar = LocalSnackbar.current
    val store = coordinator.podcasts
    val log = graph.logger?.fork("podcast-opml")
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
    val importLabel = stringResource(Res.string.podcast_opml_import)
    val exportLabel = stringResource(Res.string.podcast_opml_export)
    val actions = ItemActions(
        buildList {
            if (open != null) {
                add(
                    importLabel to {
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
            if (create != null && subscriptions.isNotEmpty()) {
                add(
                    exportLabel to {
                        job("E95004", "exporting podcasts to OPML failed") {
                            val sink = create("sonora-podcasts.opml", "text/x-opml") ?: return@job null
                            val list = store.subscriptionsNow()
                            withContext(Dispatchers.IO) { sink.buffer().use { it.writeUtf8(writeOpml(list)) } }
                            getString(Res.string.podcast_opml_exported, list.size)
                        }
                    },
                )
            }
        },
        title = stringResource(Res.string.podcast_opml),
    )
    if (actions.entries.isNotEmpty()) MoreMenu(actions, inFocusableItem = false)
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
