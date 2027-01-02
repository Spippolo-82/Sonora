package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.marks.CoverMark
import io.sonora.core.marks.MarkedItem
import io.sonora.core.marks.markUri
import io.sonora.core.model.CanonicalEntity
import io.sonora.core.model.MediaUri
import io.sonora.core.playback.SourceTracks
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cover_favorite
import io.ymusic.ui.resources.rating_stars
import io.ymusic.ui.server.RatingGold
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Which marks the covers of a grid carry, as the user set them in Personalization. */
@Immutable
internal data class CoverBadges(val favorite: Boolean = true, val rating: Boolean = true)

internal val LocalCoverBadges = compositionLocalOf { CoverBadges() }

private val Scrim = Color.Black.copy(alpha = 0.55f)

/**
 * The heart and stars of the item [uri] names, for a cover outside the Library: what its list says ([liked], [stars],
 * null where it does not tell) joined with what is kept on this device.
 */
@Composable
internal fun rememberCoverMark(uri: MediaUri?, liked: Boolean? = null, stars: Int? = null): CoverMark {
    val marks = LocalPlayback.current?.graph?.marks
    val listed = CoverMark(liked == true, stars ?: 0)
    if (marks == null || uri == null) return listed
    val mark by remember(marks, uri, liked, stars) { marks.listed().map { it.of(uri, liked, stars) }.distinctUntilChanged() }.collectAsState(listed)
    return mark
}

@Composable
internal fun rememberCoverMark(item: MarkedItem?): CoverMark = rememberCoverMark(item?.uri, item?.liked, item?.stars)

/** What the heart and stars of [item] are kept under, a downloaded copy's being its song's; null until known. */
@Composable
internal fun rememberMarkUri(graph: AppGraph, item: PlayableItem, ref: String? = null): MediaUri? {
    val episodes by graph.episodeFiles.collectAsState()
    val uri = remember(graph, item, ref, episodes) { ref?.let(SourceTracks::uriOfRef) ?: graph.markUriOf(item) }
    return produceState(uri, uri) { value = uri?.let { graph.tracks.originOf(it) } }.value
}

/** What the heart and stars of a found [hit] are kept under; null until known, and for what has none. */
@Composable
internal fun rememberMarkUri(graph: AppGraph, hit: SearchHit): MediaUri? =
    produceState(hit.rated, graph, hit) { value = hit.rated ?: hit.entity?.let { graph.tracks.markUriOf(it) } }.value

/** What the heart and stars of [entity] are kept under; null until known, and for a playlist. */
@Composable
internal fun rememberMarkUri(graph: AppGraph, entity: CanonicalEntity): MediaUri? =
    produceState<MediaUri?>(null, graph, entity) { value = graph.tracks.markUriOf(entity) }.value

/** The heart and stars of a YouTube video, album or artist on its thumbnail; nothing for a playlist. */
@Composable
internal fun BoxScope.FeedBadgeMarks(item: YtFeedItem) {
    remember(item) { item.markUri() }?.let { RowBadgeMarks(rememberCoverMark(it), round = item.kind == YtFeedItem.KIND_CHANNEL) }
}

/** A heart at the cover's top end and its stars along the bottom; on a [round] cover both stand on its edge. */
@Composable
internal fun BoxScope.CoverBadgeMarks(mark: CoverMark, round: Boolean = false) {
    val shown = LocalCoverBadges.current
    if (shown.favorite && mark.liked) Heart(Modifier.align(Alignment.TopEnd).padding(if (round) 0.dp else 6.dp), inset = 4.dp, size = 14.dp)
    if (shown.rating && mark.stars > 0) {
        val spoken = spokenStars(mark.stars)
        Row(
            Modifier.align(if (round) Alignment.BottomCenter else Alignment.BottomStart).padding(if (round) 0.dp else 6.dp)
                .background(Scrim, RoundedCornerShape(8.dp)).padding(horizontal = 4.dp, vertical = 2.dp).semantics { contentDescription = spoken },
        ) {
            repeat(5) { index ->
                Icon(Symbols.Filled.Star, null, tint = if (index < mark.stars) RatingGold else Color.White.copy(alpha = 0.35f), modifier = Modifier.size(11.dp))
            }
        }
    }
}

/** [CoverBadgeMarks] for a row's small art, its stars as one and their number. */
@Composable
internal fun BoxScope.RowBadgeMarks(mark: CoverMark, round: Boolean = false) {
    val shown = LocalCoverBadges.current
    if (shown.favorite && mark.liked) Heart(Modifier.align(Alignment.TopEnd).then(if (round) Modifier.offset(2.dp, (-2).dp) else Modifier.padding(2.dp)), inset = 3.dp, size = 10.dp)
    if (shown.rating && mark.stars > 0) {
        val spoken = spokenStars(mark.stars)
        Row(
            Modifier.align(if (round) Alignment.BottomCenter else Alignment.BottomStart).then(if (round) Modifier.offset(y = 3.dp) else Modifier.padding(2.dp))
                .background(Scrim, RoundedCornerShape(7.dp)).padding(horizontal = 4.dp, vertical = 1.dp).clearAndSetSemantics { contentDescription = spoken },
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Symbols.Filled.Star, null, tint = RatingGold, modifier = Modifier.size(10.dp))
            Text(mark.stars.toString(), style = TextStyle(fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Color.White))
        }
    }
}

/** The heart and stars beside a row's duration, for a row led by its number; nothing where it has none. */
@Composable
internal fun InlineMarks(mark: CoverMark) {
    val shown = LocalCoverBadges.current
    val stars = mark.stars.takeIf { shown.rating && it > 0 }
    if (stars == null && !(shown.favorite && mark.liked)) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (shown.favorite && mark.liked) Icon(Symbols.Filled.Favorite, stringResource(Res.string.cover_favorite), Modifier.size(14.dp), tint = HeartRed)
        stars?.let {
            val spoken = spokenStars(it)
            Row(Modifier.clearAndSetSemantics { contentDescription = spoken }, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Symbols.Filled.Star, null, Modifier.size(14.dp), tint = RatingGold)
                Text(it.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun Heart(modifier: Modifier, inset: Dp, size: Dp) =
    Icon(Symbols.Filled.Favorite, stringResource(Res.string.cover_favorite), tint = HeartRed, modifier = modifier.background(Scrim, CircleShape).padding(inset).size(size))

@Composable
private fun spokenStars(stars: Int): String = pluralStringResource(Res.plurals.rating_stars, stars, stars)
