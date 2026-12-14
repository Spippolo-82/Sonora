package io.sonora.feature.podcast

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.ShelfRefresh
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.nd_back
import io.sonora.feature.podcast.resources.podcast_episodes
import io.sonora.feature.podcast.resources.podcast_subscribe
import io.sonora.feature.podcast.resources.podcast_subscribed
import io.sonora.feature.podcast.resources.podcast_unsubscribe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** A podcast's details and episodes; a tap plays from that episode on. */
@Composable
internal fun PodcastPage(ui: PodcastUi, podcast: Podcast, subscribed: Boolean, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val widgets = SonoraTheme.widgets
    val colors = SonoraTheme.colors
    val store = ui.service.store
    var error by remember(podcast.feedUrl) { mutableStateOf<String?>(null) }
    val progress by store.progress.collectAsState(emptyMap())
    val refresh = remember(podcast.feedUrl) { ShelfRefresh() }
    val loaded = SonoraTheme.pages.rememberSavedLoad("podcast:${podcast.feedUrl}", PodcastCodecs::encodeFeed, PodcastCodecs::decodeFeed, 0, refresh) {
        val fresh = try {
            PodcastDirectory.fetch(podcast.feedUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = loadError(ui, widgets, e, "E95002", "loading a podcast feed failed")
            throw e
        }
        if (subscribed && fresh.podcast != podcast) store.subscribe(fresh.podcast)
        fresh
    }
    val feed = loaded.value
    val episodes = feed?.episodes.orEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp + SonoraTheme.pages.miniPlayerInset())) {
        item {
            SonoraTheme.pages.StaleNotice(refresh)
            IconButton(onClick = onBack, modifier = Modifier.padding(4.dp)) {
                Icon(BackIcon, stringResource(Res.string.nd_back))
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(120.dp)) { PodcastArt(podcast.imageUrl, RoundedCornerShape(20.dp), Modifier.matchParentSize(), symbolSize = null) }
                Column(Modifier.weight(1f)) {
                    Text(
                        podcast.title,
                        style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = colors.ink),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (podcast.author.isNotEmpty()) Text(podcast.author, style = TextStyle(fontSize = 14.sp, color = colors.inkSecondary))
                    TextButton(onClick = {
                        scope.launch { if (subscribed) store.unsubscribe(podcast.feedUrl) else store.subscribe(feed?.podcast ?: podcast) }
                    }) {
                        Text(stringResource(if (subscribed) Res.string.podcast_unsubscribe else Res.string.podcast_subscribe), color = colors.accent)
                    }
                    if (subscribed) Text(stringResource(Res.string.podcast_subscribed), style = TextStyle(fontSize = 12.sp, color = colors.inkSecondary))
                }
            }
            feed?.description?.takeIf { it.isNotEmpty() }?.let {
                Text(
                    it,
                    style = TextStyle(fontSize = 13.sp, color = colors.inkSecondary),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(16.dp),
                )
            }
            val failed = error
            when {
                feed == null && failed != null -> Hint(failed)
                feed == null -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    SonoraTheme.widgets.LoadingIndicator(Modifier)
                }
                else -> Text(
                    stringResource(Res.string.podcast_episodes, episodes.size),
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = colors.ink),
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
                onPlay = { ui.service.play(episodes.drop(index).take(MAX_QUEUE).map { podcast to it }, 0) },
                onTogglePlayed = { played ->
                    scope.launch { store.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                },
            )
        }
    }
}
