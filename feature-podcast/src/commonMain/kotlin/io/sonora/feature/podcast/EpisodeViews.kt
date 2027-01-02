package io.sonora.feature.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.KeptColor
import io.sonora.core.design.MediaCardShape
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowBadge
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Episode
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.podcast_downloaded
import io.sonora.feature.podcast.resources.podcast_left
import io.sonora.feature.podcast.resources.podcast_mark_played
import io.sonora.feature.podcast.resources.podcast_mark_unplayed
import org.jetbrains.compose.resources.stringResource

internal val EPISODE_CARD = 150.dp

/** A podcast's or episode's picture from [url], else the podcasts symbol. */
@Composable
internal fun PodcastArt(url: String?, shape: Shape, modifier: Modifier = Modifier, symbolSize: Dp? = 48.dp) {
    SonoraTheme.widgets.Artwork(url, shape, modifier) {
        Icon(PodcastsIcon, null, tint = SonoraTheme.colors.inkSecondary, modifier = symbolSize?.let { Modifier.size(it) } ?: Modifier)
    }
}

/** A latest episode: its picture (else the podcast's), how far it was listened to, its title, podcast and date. */
@Composable
internal fun EpisodeCard(
    ui: PodcastUi,
    podcast: Podcast,
    episode: Episode,
    state: EpisodeState?,
    onPlay: () -> Unit,
    onOpenPodcast: () -> Unit,
    onTogglePlayed: (Boolean) -> Unit,
) {
    val colors = SonoraTheme.colors
    val played = state?.played == true
    val duration = episode.durationMs
    val position = state?.positionMs?.takeIf { !played && it > 0 }
    val size = EPISODE_CARD * SonoraTheme.pages.shelfScale()
    Column(Modifier.width(size).clip(MediaCardShape).then(SonoraTheme.pages.itemPress(episode.title, episodeMenu(ui, podcast, episode), onPlay))) {
        Box(Modifier.size(size).clip(MediaCardShape)) {
            PodcastArt(episode.imageUrl ?: podcast.imageUrl, MediaCardShape, Modifier.matchParentSize())
            if (played) Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
            if (position != null && duration != null && duration > 0) {
                LinearProgressIndicator(
                    progress = { (position.toFloat() / duration).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(4.dp),
                    color = colors.accent,
                    trackColor = Color.Black.copy(alpha = 0.35f),
                )
            }
        }
        Text(
            episode.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (played) colors.inkFaint else colors.ink),
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(Modifier.clickable(onClick = onOpenPodcast), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isKept(ui, episode)) Icon(KeptIcon, stringResource(Res.string.podcast_downloaded), Modifier.size(14.dp), tint = KeptColor)
            Text(
                podcast.title,
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.accent),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                episodeMeta(episode, position),
                style = TextStyle(fontSize = 12.sp, color = colors.inkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            SonoraTheme.pages.ActionIcon(
                if (played) PlayedIcon else UnplayedIcon,
                stringResource(if (played) Res.string.podcast_mark_unplayed else Res.string.podcast_mark_played),
                tint = if (played) colors.accent else colors.inkSecondary,
                iconSize = 18.dp,
                hitSize = 32.dp,
            ) { onTogglePlayed(!played) }
        }
    }
}

/** An episode in a list, in the accent while [playing], checked while [kept] on the device; [menu] is its ⋮. */
@Composable
internal fun EpisodeRow(
    episode: Episode,
    state: EpisodeState?,
    imageUrl: String?,
    playing: Boolean,
    kept: Boolean,
    menu: List<MenuEntry>,
    onPlay: () -> Unit,
) {
    val played = state?.played == true
    val duration = episode.durationMs
    val position = state?.positionMs?.takeIf { !played && it > 0 }
    MediaRow(
        title = episode.title,
        modifier = SonoraTheme.pages.itemPress(episode.title, menu, onPlay),
        badge = MediaRowBadge(KeptIcon, stringResource(Res.string.podcast_downloaded), leading = true, tint = KeptColor).takeIf { kept },
        subtitle = episodeMeta(episode, position),
        lead = imageUrl?.let { MediaRowLead.Art { shape -> PodcastArt(it, shape, Modifier.matchParentSize(), symbolSize = null) } },
        playing = playing,
        dimmed = played && !playing,
        progress = if (position != null && duration != null && duration > 0) position.toFloat() / duration else null,
        titleLines = 2,
    ) {
        SonoraTheme.pages.MoreMenu(episode.title, menu)
    }
}

/** The episode's date and its length, or what is left of it once started at [position]. */
@Composable
private fun episodeMeta(episode: Episode, position: Long?): String {
    val duration = episode.durationMs
    return listOfNotNull(
        episode.publishedMs?.let { SonoraTheme.pages.shortDate(it) },
        when {
            position != null && duration != null -> stringResource(Res.string.podcast_left, minutes(duration - position))
            duration != null -> minutes(duration)
            else -> null
        },
    ).joinToString(" · ")
}

@Composable
internal fun PodcastTile(podcast: Podcast, menu: List<MenuEntry>, onClick: () -> Unit) {
    val colors = SonoraTheme.colors
    Column(SonoraTheme.pages.itemPress(podcast.title, menu, onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) { PodcastArt(podcast.imageUrl, MediaCardShape, Modifier.matchParentSize()) }
        Text(
            podcast.title,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.ink),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (podcast.author.isNotEmpty()) {
            Text(podcast.author, style = TextStyle(fontSize = 12.sp, color = colors.inkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun Hint(text: String, inset: Boolean = true) {
    Text(
        text,
        style = TextStyle(fontSize = 14.sp, color = SonoraTheme.colors.inkSecondary),
        modifier = Modifier.padding(horizontal = if (inset) 16.dp else 0.dp, vertical = 16.dp),
    )
}
