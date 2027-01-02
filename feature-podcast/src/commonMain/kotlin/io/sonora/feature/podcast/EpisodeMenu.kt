package io.sonora.feature.podcast

import androidx.compose.runtime.Composable
import io.sonora.core.design.MenuEntry
import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_add_to_playlist
import io.sonora.feature.podcast.resources.podcast_download
import io.sonora.feature.podcast.resources.podcast_mark_played
import io.sonora.feature.podcast.resources.podcast_mark_unplayed
import io.sonora.feature.podcast.resources.podcast_queue
import io.sonora.feature.podcast.resources.podcast_share
import org.jetbrains.compose.resources.stringResource

/** An episode's ⋮: queue it, download it, share it, add it to a playlist, mark it played or not; each where the app can. */
@Composable
internal fun episodeMenu(ui: PodcastUi, podcast: Podcast, episode: Episode, played: Boolean, onTogglePlayed: (Boolean) -> Unit): List<MenuEntry> {
    val queue = stringResource(Res.string.podcast_queue)
    val download = stringResource(Res.string.podcast_download)
    val share = stringResource(Res.string.podcast_share)
    val addToPlaylist = stringResource(Res.string.podcast_add_to_playlist)
    val mark = stringResource(if (played) Res.string.podcast_mark_unplayed else Res.string.podcast_mark_played)
    val actions = ui.service.actions
    val stream = episode.toStream(podcast)
    return listOfNotNull(
        actions?.let { MenuEntry(queue, QueueIcon) { ui.service.queue(podcast, episode, next = false) } },
        actions?.addToPlaylist?.let { add -> MenuEntry(addToPlaylist, PlaylistAddIcon) {
            ui.service.keep(episode)
            add(listOf(stream))
        } },
        actions?.download?.let { start -> MenuEntry(download, ImportIcon) { start(listOf(stream)) } },
        actions?.share?.let { open -> MenuEntry(share, ShareIcon) { open(stream) } },
        MenuEntry(mark, if (played) UnplayedIcon else PlayedIcon) { onTogglePlayed(!played) },
    )
}
