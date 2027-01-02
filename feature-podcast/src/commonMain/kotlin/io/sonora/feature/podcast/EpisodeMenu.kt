package io.sonora.feature.podcast

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.PodcastMenuSlot
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Episode
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_add_to_playlist
import io.sonora.feature.podcast.resources.podcast_download
import io.sonora.feature.podcast.resources.podcast_mark_played
import io.sonora.feature.podcast.resources.podcast_mark_unplayed
import io.sonora.feature.podcast.resources.podcast_play
import io.sonora.feature.podcast.resources.podcast_queue
import io.sonora.feature.podcast.resources.podcast_queue_next
import io.sonora.feature.podcast.resources.podcast_remove_download
import io.sonora.feature.podcast.resources.podcast_share
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val NothingKept: StateFlow<Set<String>> = MutableStateFlow(emptySet())

/** Whether [episode] is downloaded. */
@Composable
internal fun isKept(ui: PodcastUi, episode: Episode): Boolean {
    val kept by (ui.service.actions?.downloaded ?: NothingKept).collectAsState()
    return episode.audioUrl in kept
}

/** An episode's ⋮: queue it, add it to a playlist, download it or remove its download, share it, mark it played or not; each where the app can. */
@Composable
internal fun episodeMenu(ui: PodcastUi, podcast: Podcast, episode: Episode): List<MenuEntry> {
    val next = stringResource(Res.string.podcast_queue_next)
    val queue = stringResource(Res.string.podcast_queue)
    val download = stringResource(Res.string.podcast_download)
    val remove = stringResource(Res.string.podcast_remove_download)
    val share = stringResource(Res.string.podcast_share)
    val addToPlaylist = stringResource(Res.string.podcast_add_to_playlist)
    val states by ui.service.progress.collectAsState(emptyMap())
    val played = states[episode.audioUrl]?.played == true
    val mark = stringResource(if (played) Res.string.podcast_mark_unplayed else Res.string.podcast_mark_played)
    val actions = ui.service.actions
    val stream = episode.toStream(podcast)
    val kept = isKept(ui, episode)
    return listOfNotNull(
        actions?.let { MenuEntry(next, PlayNextIcon) { ui.service.queue(podcast, listOf(episode), next = true) } },
        actions?.let { MenuEntry(queue, QueueIcon) { ui.service.queue(podcast, listOf(episode), next = false) } },
        actions?.addToPlaylist?.let { add -> MenuEntry(addToPlaylist, PlaylistAddIcon) {
            ui.service.keep(listOf(episode))
            add(listOf(stream))
        } },
        actions?.download?.takeIf { !kept }?.let { start -> MenuEntry(download, ImportIcon) { start(listOf(stream)) } },
        actions?.removeDownload?.takeIf { kept }?.let { delete -> MenuEntry(remove, DeleteIcon) { delete(stream) } },
        actions?.share?.let { open -> MenuEntry(share, ShareIcon) { open(stream) } },
        MenuEntry(mark, if (played) UnplayedIcon else PlayedIcon) {
            ui.scope.launch { ui.service.setState(episode.audioUrl, if (played) null else EpisodeState(0, true)) }
        },
    )
}

/** A podcast's ⋮: play its newest episodes, queue them, add them to a playlist. */
@Composable
internal fun podcastMenu(ui: PodcastUi, podcast: Podcast): List<MenuEntry> {
    val play = stringResource(Res.string.podcast_play)
    val next = stringResource(Res.string.podcast_queue_next)
    val last = stringResource(Res.string.podcast_queue)
    val addToPlaylist = stringResource(Res.string.podcast_add_to_playlist)
    val widgets = SonoraTheme.widgets
    val snackbar = widgets.rememberSnackbar()
    val service = ui.service
    fun newest(then: (List<Episode>) -> Unit): () -> Unit = {
        ui.scope.launch {
            try {
                then(service.fetch(podcast.feedUrl).episodes.take(MAX_QUEUE))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar(loadError(ui, widgets, e, "E95009", "the episodes of a podcast could not be read for its menu"))
            }
        }
    }
    val actions = service.actions
    return listOfNotNull(
        MenuEntry(play, PlayIcon, newest { episodes -> service.play(episodes.map { podcast to it }, 0) }),
        actions?.let { MenuEntry(next, PlayNextIcon, newest { service.queue(podcast, it, next = true) }) },
        actions?.let { MenuEntry(last, QueueIcon, newest { service.queue(podcast, it, next = false) }) },
        actions?.addToPlaylist?.let { add -> MenuEntry(addToPlaylist, PlaylistAddIcon, newest { episodes ->
            service.keep(episodes)
            add(episodes.map { it.toStream(podcast) })
        }) },
    )
}

internal class PodcastMenus(private val ui: PodcastUi) : PodcastMenuSlot {
    override val id = PODCAST_FEATURE
    override val ownerId = PODCAST_FEATURE

    @Composable
    override fun episode(podcast: Podcast, episode: Episode): List<MenuEntry> = episodeMenu(ui, podcast, episode)

    @Composable
    override fun podcast(podcast: Podcast): List<MenuEntry> = podcastMenu(ui, podcast)
}
