package io.sonora.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalAlbum
import io.sonora.core.model.CanonicalArtist
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.spi.LibraryBrowsableCapability
import io.sonora.core.spi.capability
import io.sonora.ui.sources.CanonicalOpener
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ArtImage
import io.ymusic.ui.CoverBadgeMarks
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchKind
import io.ymusic.ui.ShowcaseAction
import io.ymusic.ui.ShowcaseIconButton
import io.ymusic.ui.ShowcasePrimaryButton
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberCoverMark
import io.ymusic.ui.rememberMarkUri
import io.ymusic.ui.rememberShowcaseSeed
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.resources.search_kind_album
import io.ymusic.ui.resources.search_kind_artist
import io.ymusic.ui.showcaseColors
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The artist, else the album, whose name is what was searched; null when none is. */
internal fun topResult(hits: List<SearchHit>, query: String): SearchHit? {
    fun named(kind: SearchKind) = hits.firstOrNull { it.kind == kind && it.entity != null && it.title.equals(query, ignoreCase = true) }
    return named(SearchKind.Artists) ?: named(SearchKind.Albums)
}

/** The best match in its cover's colors, as the showcase draws an item: a tap opens it, Play and Shuffle play it. */
@Composable
internal fun TopResultCard(graph: AppGraph, hit: SearchHit, sourceLabel: String?, opener: CanonicalOpener?, onOpen: () -> Unit) {
    val colors = showcaseColors(rememberShowcaseSeed(hit.art))
    val scope = rememberCoroutineScope()
    val entity = hit.entity
    val browsable = entity != null && opener != null && graph.core.queries.registered(entity.uri.sourceType)
        .any { it.id == entity.uri.instanceId && it.capability<LibraryBrowsableCapability>() != null }
    fun play(shuffle: Boolean) {
        if (entity == null || opener == null) return
        scope.launch {
            try {
                val tracks = tracksOf(graph, entity)
                if (tracks.isNotEmpty()) opener.play(if (shuffle) tracks.shuffled() else tracks, 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("unified-search")?.log(Logger.Level.WARN, "the top result failed to play", e)
            }
        }
    }
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(shape)
            .background(Brush.linearGradient(listOf(colors.band, colors.band.copy(alpha = 0.55f))))
            .clickable(onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val artShape = if (hit.round) CircleShape else RoundedCornerShape(16.dp)
        Box(Modifier.size(88.dp)) {
            Box(Modifier.matchParentSize().clip(artShape)) { ArtImage(hit.art, artShape) { ThumbPlaceholder(hit.kind.icon, 36.dp) } }
            CoverBadgeMarks(rememberCoverMark(rememberMarkUri(graph, hit), hit.liked, hit.stars), hit.round)
        }
        Column(Modifier.weight(1f)) {
            val kind = stringResource(if (hit.kind == SearchKind.Artists) Res.string.search_kind_artist else Res.string.search_kind_album)
            Text(
                listOfNotNull(kind, sourceLabel).joinToString(" · ").uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.accent,
            )
            Text(hit.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = colors.onBand, maxLines = 2, overflow = TextOverflow.Ellipsis)
            hit.subtitle?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onBand.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (browsable) {
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShowcasePrimaryButton(ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = { play(false) }), colors, enabled = true)
                    ShowcaseIconButton(ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.nd_shuffle), onClick = { play(true) }), colors, enabled = true)
                }
            }
        }
    }
}

private suspend fun tracksOf(graph: AppGraph, entity: CanonicalEntity): List<CanonicalTrack> {
    val library = graph.core.queries.registered(entity.uri.sourceType).firstOrNull { it.id == entity.uri.instanceId }
        ?.capability<LibraryBrowsableCapability>() ?: return emptyList()
    return when (entity) {
        is CanonicalAlbum -> library.albumTracks(entity.uri)
        is CanonicalArtist -> library.artistAlbums(entity.uri).take(ARTIST_ALBUMS).flatMap { library.albumTracks(it.uri) }
        else -> emptyList()
    }
}

private const val ARTIST_ALBUMS = 12
