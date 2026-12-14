package io.sonora.feature.podcast

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.sonora.core.design.LocalShelfRefresh
import io.sonora.core.design.ShelfRefresh
import io.sonora.core.design.SonoraTheme
import io.sonora.core.design.SonoraWidgets
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_network
import io.sonora.feature.podcast.resources.podcast_not_a_feed
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import okio.IOException
import okio.Sink
import okio.Source
import org.jetbrains.compose.resources.getString
import projectcommon.error.errorCode

/** What the podcast pages work with: the feature, the platform's file pickers and a scope that outlives a page. */
internal class PodcastUi(
    val service: PodcastService,
    val log: Logger?,
    val openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    val createDocument: (suspend (suggestedName: String, mimeType: String) -> Sink?)?,
    val scope: CoroutineScope,
)

/** The newest episodes of every subscription, newest first: null while they load, and why the last feed failed. */
@Composable
internal fun rememberLatestEpisodes(
    ui: PodcastUi,
    subscriptions: List<Podcast>,
    refresh: ShelfRefresh? = LocalShelfRefresh.current,
): Pair<List<Pair<Podcast, Episode>>?, String?> {
    if (subscriptions.isEmpty()) return emptyList<Pair<Podcast, Episode>>() to null
    val widgets = SonoraTheme.widgets
    var failed by remember { mutableStateOf<String?>(null) }
    val loaded = SonoraTheme.pages.rememberSavedLoad(
        "podcasts:latest",
        PodcastCodecs::encodeLatest,
        PodcastCodecs::decodeLatest,
        subscriptions.map { it.feedUrl }.hashCode(),
        refresh,
    ) {
        failed = null
        val latest = ui.service.latest()
        latest.error?.let { failed = loadError(ui, widgets, it, "E95002", "loading a podcast feed for the latest episodes failed") }
        // Every feed failed: keep what was saved rather than an empty row.
        latest.error?.takeIf { latest.episodes.isEmpty() }?.let { throw it }
        latest.episodes
    }
    return (loaded.value ?: emptyList<Pair<Podcast, Episode>>().takeIf { loaded.error != null }) to failed.takeIf { !loaded.stale }
}

internal suspend fun loadError(ui: PodcastUi, widgets: SonoraWidgets, e: Exception, fallbackCode: String, what: String): String {
    ui.log?.fork("podcasts")?.log(Logger.Level.WARN, what, e)
    if (e is NotAFeedException) return getString(Res.string.podcast_not_a_feed)
    if (e is IOException) return getString(Res.string.podcast_network)
    return widgets.errorMessage(e.errorCode() ?: fallbackCode)
}

internal fun minutes(ms: Long): String {
    val total = (ms / 60_000).coerceAtLeast(1)
    return if (total >= 60) "${total / 60} h ${total % 60} min" else "$total min"
}
