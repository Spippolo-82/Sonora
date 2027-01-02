package io.sonora.feature.podcast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.ShelfRefresh
import io.sonora.core.design.ShowcaseButton
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.ShowcaseFactKind
import io.sonora.core.design.ShowcasePage
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Episode
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_add
import io.sonora.feature.podcast.resources.podcast_empty
import io.sonora.feature.podcast.resources.podcast_latest
import io.sonora.feature.podcast.resources.podcast_no_results
import io.sonora.feature.podcast.resources.podcast_subscriptions
import io.sonora.feature.podcast.resources.showcase_latest_episode
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Podcasts as a source picks [page]: Home shows the latest episodes and the subscriptions, Library the
 * subscriptions, Search the directory. A subscription opens on its episodes; + opens the search to add one.
 */
@Composable
internal fun PodcastScreen(ui: PodcastUi, page: LibraryPage) {
    val store = ui.service.store
    val pages = SonoraTheme.pages
    val subscriptions by store.subscriptions.collectAsState(store.subscriptionsNow())
    var open by remember(page) { mutableStateOf<Podcast?>(null) }
    var adding by remember(page) { mutableStateOf(false) }
    var term by remember(page) { mutableStateOf("") }
    pages.NestedBackHandler(enabled = open != null || adding) { if (open != null) open = null else adding = false }
    val reveal by ui.service.opened.collectAsState()
    LaunchedEffect(reveal) {
        val podcast = ui.service.takeOpened() ?: return@LaunchedEffect
        adding = false
        open = podcast
    }
    val shown = open
    pages.PageSlide(shown ?: adding, (if (adding) 1 else 0) + (if (shown != null) 1 else 0)) {
        when {
            shown != null -> PodcastPage(
                ui,
                shown,
                subscribed = subscriptions.any { it.feedUrl == shown.feedUrl },
                onBack = { open = null },
                onSearch = { title ->
                    term = title
                    adding = true
                    open = null
                },
            )
            adding || page == LibraryPage.Search -> PodcastSearch(
                ui,
                term.takeIf { adding }.orEmpty(),
                onOpen = { open = it },
                onBack = if (adding) ({ adding = false }) else null,
            )
            else -> PodcastOverview(ui, subscriptions, showLatest = page != LibraryPage.Library, onOpen = { open = it }, onAdd = {
                term = ""
                adding = true
            })
        }
    }
}

/** The latest episodes as a row of cards, then the subscriptions as a grid headed by + to add one. */
@Composable
private fun PodcastOverview(ui: PodcastUi, subscriptions: List<Podcast>, showLatest: Boolean, onOpen: (Podcast) -> Unit, onAdd: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pages = SonoraTheme.pages
    val colors = SonoraTheme.colors
    val progress by ui.service.store.progress.collectAsState(emptyMap())
    val refresh = remember { ShelfRefresh() }
    val (latest, failed) = if (showLatest) rememberLatestEpisodes(ui, subscriptions, refresh) else (emptyList<Pair<Podcast, Episode>>() to null)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + pages.miniPlayerInset()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (refresh.showsNotice) item(span = { GridItemSpan(maxLineSpan) }, key = "stale") { pages.StaleNotice(refresh) }
        if (showLatest && !latest.isNullOrEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "showcase") {
                PodcastShowcase(
                    ui,
                    latest,
                    Modifier.bleed(16.dp).layout { measurable, constraints ->
                        val top = 8.dp.roundToPx()
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height - top) { placeable.place(0, -top) }
                    },
                    onOpen,
                )
            }
        }
        if (showLatest && subscriptions.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    SectionTitle(stringResource(Res.string.podcast_latest))
                    when {
                        latest == null -> Box(Modifier.fillMaxWidth().height(EPISODE_CARD + 72.dp), contentAlignment = Alignment.Center) {
                            SonoraTheme.widgets.LoadingIndicator(Modifier)
                        }
                        latest.isEmpty() -> Hint(failed ?: stringResource(Res.string.podcast_no_results), inset = false)
                        else -> LazyRow(
                            modifier = Modifier.bleed(16.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(latest.size, key = { latest[it].second.audioUrl }) { index ->
                                val (podcast, episode) = latest[index]
                                EpisodeCard(
                                    ui,
                                    podcast,
                                    episode,
                                    progress[episode.audioUrl],
                                    onPlay = { ui.service.play(latest.drop(index), 0) },
                                    onOpenPodcast = { onOpen(podcast) },
                                    onTogglePlayed = { played ->
                                        scope.launch { ui.service.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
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
                PodcastActions(ui, onAdd)
            }
        }
        if (subscriptions.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(horizontalAlignment = Alignment.Start) {
                    Hint(stringResource(Res.string.podcast_empty), inset = false)
                    Button(onClick = onAdd) {
                        Icon(AddIcon, null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.podcast_add))
                    }
                }
            }
        }
        items(subscriptions, key = { it.feedUrl }) { podcast -> PodcastTile(podcast, podcastMenu(ui, podcast)) { onOpen(podcast) } }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = SonoraTheme.pages.shelfTitleStyle(), modifier = Modifier.padding(top = 8.dp, bottom = 8.dp))
}

/** The grid's own padding would clip a full-width child at the screen's edges. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val bleed = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + 2 * bleed, minWidth = constraints.minWidth + 2 * bleed))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-bleed, 0) }
}

/** Home's showcase: a subscription per page with its newest episode, which Play starts. */
@Composable
private fun PodcastShowcase(ui: PodcastUi, latest: List<Pair<Podcast, Episode>>, modifier: Modifier, onOpen: (Podcast) -> Unit) {
    val pages = SonoraTheme.pages
    val newest = remember(latest) { latest.distinctBy { it.first.feedUrl }.shuffled().take(10) }
    val latestLabel = stringResource(Res.string.showcase_latest_episode)
    Box(modifier) {
        pages.Showcase(newest, key = { it.second.audioUrl }) { (podcast, episode) ->
            ShowcasePage(
                title = podcast.title,
                subtitle = episode.title,
                facts = listOfNotNull(
                    episode.publishedMs?.let { ShowcaseFact(pages.shortDate(it), ShowcaseFactKind.Date) },
                    ShowcaseFact.duration(episode.durationMs),
                    podcast.author.takeIf { it.isNotBlank() }?.let { ShowcaseFact(it, ShowcaseFactKind.Author) },
                ),
                onOpen = { onOpen(podcast) },
                primary = ShowcaseButton(PlayIcon, latestLabel) { ui.service.play(listOf(podcast to episode), 0) },
                secondary = null,
                art = podcast.imageUrl ?: episode.imageUrl,
                shareLink = podcast.feedUrl,
            ) { PodcastArt(podcast.imageUrl ?: episode.imageUrl, pages.showcaseCoverShape, Modifier.matchParentSize()) }
        }
    }
}
