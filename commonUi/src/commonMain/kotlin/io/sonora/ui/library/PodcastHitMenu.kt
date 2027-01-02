package io.sonora.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.KeptColor
import io.sonora.core.design.MediaRowBadge
import io.sonora.core.design.PodcastMenuSlot
import io.sonora.core.design.collectSlots
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ItemActions
import io.ymusic.ui.SearchHit
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_downloaded
import org.jetbrains.compose.resources.stringResource

/** The menu the podcasts give [hit], a podcast or an episode; null for any other, and while podcasts are off. */
@Composable
internal fun podcastHitMenu(graph: AppGraph, hit: SearchHit): ItemActions? {
    val podcast = hit.podcast ?: return null
    val slots by graph.core.uiExtensions.collectSlots<PodcastMenuSlot>()
    val menu = slots.firstOrNull() ?: return null
    val entries = hit.episode?.let { menu.episode(podcast, it) } ?: menu.podcast(podcast)
    return ItemActions(entries, title = hit.title, subtitle = hit.subtitle, art = { hit.art })
}

/** The green check of an episode kept on the device. */
@Composable
internal fun keptBadge(graph: AppGraph, hit: SearchHit): MediaRowBadge? {
    val episode = hit.episode ?: return null
    val kept by graph.episodes.addresses.collectAsStateWithLifecycle()
    return MediaRowBadge(Symbols.Rounded.CheckCircle, stringResource(Res.string.nd_downloaded), leading = true, tint = KeptColor).takeIf { episode.audioUrl in kept }
}
