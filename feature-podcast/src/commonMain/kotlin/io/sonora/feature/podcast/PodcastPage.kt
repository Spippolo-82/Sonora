package io.sonora.feature.podcast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.DetailHeroPage
import io.sonora.core.design.ShelfRefresh
import io.sonora.core.design.ShowcaseButton
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Episode
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.nd_back
import io.sonora.feature.podcast.resources.podcast_episodes
import io.sonora.feature.podcast.resources.podcast_find
import io.sonora.feature.podcast.resources.podcast_load_failed
import io.sonora.feature.podcast.resources.podcast_not_found
import io.sonora.feature.podcast.resources.podcast_not_found_detail
import io.sonora.feature.podcast.resources.podcast_not_found_saved
import io.sonora.feature.podcast.resources.podcast_retry
import io.sonora.feature.podcast.resources.podcast_subscribe
import io.sonora.feature.podcast.resources.podcast_unsubscribe
import kmphttp.HttpStatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** A podcast's details and episodes; a tap plays from that episode on. */
@Composable
internal fun PodcastPage(ui: PodcastUi, podcast: Podcast, subscribed: Boolean, onBack: () -> Unit, onSearch: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val widgets = SonoraTheme.widgets
    val pages = SonoraTheme.pages
    val colors = SonoraTheme.colors
    val store = ui.service.store
    var error by remember(podcast.feedUrl) { mutableStateOf<String?>(null) }
    var notFound by remember(podcast.feedUrl) { mutableStateOf(false) }
    var retry by remember(podcast.feedUrl) { mutableStateOf(0) }
    val progress by store.progress.collectAsState(emptyMap())
    val playingUrl by ui.service.playingUrl.collectAsState(null)
    val refresh = remember(podcast.feedUrl) { ShelfRefresh() }
    val loaded = pages.rememberSavedLoad("podcast:${podcast.feedUrl}", PodcastCodecs::encodeFeed, PodcastCodecs::decodeFeed, retry, refresh) {
        val fresh = try {
            PodcastDirectory.fetch(podcast.feedUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            notFound = e is HttpStatusException && e.notFound
            error = loadError(ui, widgets, e, "E95002", "loading a podcast feed failed")
            throw e
        }
        notFound = false
        if (subscribed && fresh.podcast != podcast) store.subscribe(fresh.podcast)
        fresh
    }
    val feed = loaded.value
    val episodes = feed?.episodes.orEmpty()
    val play: (List<Episode>) -> Unit = { list -> ui.service.play(list.take(MAX_QUEUE).map { podcast to it }, 0) }
    val subscribeLabel = stringResource(if (subscribed) Res.string.podcast_unsubscribe else Res.string.podcast_subscribe)
    val hero = DetailHeroPage(
        title = podcast.title,
        subtitle = podcast.author.ifEmpty { null },
        facts = listOfNotNull(feed?.let { ShowcaseFact(pluralStringResource(Res.plurals.podcast_episodes, episodes.size, episodes.size)) }),
        art = podcast.imageUrl,
        onPlay = episodes.takeIf { it.isNotEmpty() }?.let { { play(it) } },
        onShuffle = episodes.takeIf { it.size > 1 }?.let { { play(it.shuffled()) } },
        actions = listOf(
            ShowcaseButton(if (subscribed) PlayedIcon else AddIcon, subscribeLabel) {
                scope.launch { if (subscribed) store.unsubscribe(podcast.feedUrl) else store.subscribe(feed?.podcast ?: podcast) }
            },
        ),
    ) { shape -> PodcastArt(podcast.imageUrl, shape, Modifier.matchParentSize(), symbolSize = null) }
    val find = ShowcaseButton(SearchIcon, stringResource(Res.string.podcast_find)) { onSearch(podcast.title) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + pages.miniPlayerInset())) {
        item {
            if (notFound) pages.StaleNotice(refresh, stringResource(Res.string.podcast_not_found_saved), find) else pages.StaleNotice(refresh)
            IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
                Icon(BackIcon, stringResource(Res.string.nd_back))
            }
            pages.DetailHero(hero)
            feed?.description?.takeIf { it.isNotEmpty() }?.let {
                Text(
                    it,
                    style = TextStyle(fontSize = 13.sp, color = colors.inkSecondary),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            val failed = error
            when {
                feed == null && failed != null -> pages.PageNotice(
                    PodcastsIcon,
                    stringResource(if (notFound) Res.string.podcast_not_found else Res.string.podcast_load_failed),
                    if (notFound) stringResource(Res.string.podcast_not_found_detail) else failed,
                    ShowcaseButton(RetryIcon, stringResource(Res.string.podcast_retry)) {
                        error = null
                        retry++
                    },
                    find.takeIf { notFound },
                    null,
                    Modifier,
                )
                feed == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    widgets.LoadingIndicator(Modifier)
                }
            }
        }
        items(episodes.size, key = { episodes[it].audioUrl }) { index ->
            val episode = episodes[index]
            val state = progress[episode.audioUrl]
            val played = state?.played == true
            EpisodeRow(
                episode = episode,
                state = state,
                imageUrl = episode.imageUrl ?: podcast.imageUrl,
                playing = episode.audioUrl == playingUrl,
                menu = episodeMenu(ui, podcast, episode, played) { mark ->
                    scope.launch { store.setState(episode.audioUrl, if (mark) EpisodeState(0, true) else null) }
                },
                onPlay = { play(episodes.drop(index)) },
            )
        }
    }
}
