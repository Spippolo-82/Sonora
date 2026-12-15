package io.sonora.feature.podcast

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import io.sonora.core.design.FeatureExtension
import io.sonora.core.design.HomeSectionSlot
import io.sonora.core.design.LibraryPage
import io.sonora.core.design.LibraryTabSlot
import io.sonora.core.design.SonoraTheme
import io.sonora.core.design.UiExtensionRegistry
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PodcastFeature
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_extension_hint
import io.sonora.feature.podcast.resources.podcast_latest
import io.sonora.feature.podcast.resources.section_podcasts
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import okio.Sink
import okio.Source
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal const val PODCAST_FEATURE = "podcasts"

/** The id of the Home's latest-episodes shelf, as the Home layout names it. */
const val PODCAST_LATEST_SECTION = "podcasts.latest"

/**
 * Installs podcasts for a platform shell: the [PodcastFeature], the podcasts page as a Library tab and the
 * Home's latest-episodes shelf. [scope] outlives every page, for imports that finish after one closes.
 */
fun installPodcasts(
    features: FeatureRegistry,
    ui: UiExtensionRegistry,
    settings: SettingsStore,
    openDocument: (suspend (mimeTypes: List<String>) -> Source?)?,
    createDocument: (suspend (suggestedName: String, mimeType: String) -> Sink?)?,
    scope: CoroutineScope,
    log: Logger?,
) {
    val service = PodcastService(features, settings, scope, log)
    val pages = PodcastUi(service, log, openDocument, createDocument, scope)
    features.install<PodcastFeature>(service)
    ui.register(PodcastsTab(pages))
    ui.register(LatestEpisodesSection(pages))
    val enabled = settings.flow(AppSettings.podcastsEnabled)
    ui.register(
        FeatureExtension(
            PODCAST_FEATURE,
            Res.string.section_podcasts,
            Res.string.podcast_extension_hint,
            enabled,
            icon = PodcastsIcon,
            order = 40,
        ) { settings.put(AppSettings.podcastsEnabled, it) },
    )
    ui.showWhile(PODCAST_FEATURE, enabled, scope)
}

private class PodcastsTab(private val ui: PodcastUi) : LibraryTabSlot {
    override val id = PODCAST_FEATURE
    override val ownerId = PODCAST_FEATURE
    override val label: StringResource = Res.string.section_podcasts
    override val icon: ImageVector get() = PodcastsIcon

    @Composable
    override fun Content(page: LibraryPage) = PodcastScreen(ui, page)

    @Composable
    override fun Actions(openPage: (LibraryPage) -> Unit) = PodcastActions(ui) { openPage(LibraryPage.Search) }
}

/** The newest episodes of the subscriptions as a Home shelf; a podcast's name opens it. */
private class LatestEpisodesSection(private val ui: PodcastUi) : HomeSectionSlot {
    override val id = PODCAST_LATEST_SECTION
    override val ownerId = PODCAST_FEATURE
    override val title: StringResource? = null

    @Composable
    override fun Content() {
        val service = ui.service
        val scope = rememberCoroutineScope()
        val subscriptions by service.subscriptions.collectAsState(service.subscriptionsNow())
        val progress by service.progress.collectAsState(emptyMap())
        val (latest, failed) = rememberLatestEpisodes(ui, subscriptions)
        when {
            latest == null -> Box(Modifier.fillMaxWidth().height(190.dp), contentAlignment = Alignment.Center) {
                SonoraTheme.widgets.LoadingIndicator(Modifier)
            }
            latest.isEmpty() -> failed?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            else -> {
                Text(
                    stringResource(Res.string.podcast_latest),
                    style = SonoraTheme.pages.shelfTitleStyle(),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
                )
                SonoraTheme.pages.ShelfItems(latest.withIndex().toList(), key = { it.value.second.audioUrl }) { (index, pair) ->
                    val (podcast, episode) = pair
                    EpisodeCard(
                        podcast,
                        episode,
                        progress[episode.audioUrl],
                        onPlay = { service.play(latest.drop(index), 0) },
                        onOpenPodcast = { service.open(podcast) },
                        onTogglePlayed = { played ->
                            scope.launch { service.setState(episode.audioUrl, if (played) EpisodeState(0, true) else null) }
                        },
                    )
                }
            }
        }
    }
}
