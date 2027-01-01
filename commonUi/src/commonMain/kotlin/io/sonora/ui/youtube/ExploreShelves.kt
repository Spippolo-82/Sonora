package io.sonora.ui.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaCard
import io.sonora.core.design.MediaCardRound
import io.sonora.core.design.MediaCardSquare
import io.sonora.core.design.MediaCardWide
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtSection
import io.ymusic.ui.Badges
import io.ymusic.ui.FeedBadgeMarks
import io.ymusic.ui.GRID_MENU_HIT
import io.ymusic.ui.MoreMenu
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SwipeActionsRow
import io.ymusic.ui.ThumbImage
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.WatchedBar
import io.ymusic.ui.a11yRowLabel
import io.ymusic.ui.a11ySilent
import io.ymusic.ui.feedItemLabel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemActions
import io.ymusic.ui.itemPress
import io.ymusic.ui.rememberItemClick

/** How a section of the YouTube feed is drawn as a shelf. */
internal enum class ShelfKind { Songs, Cards, Channels, Moods, Feed }

internal fun shelfKindOf(section: YtSection): ShelfKind = when {
    section.layout == YtSection.LAYOUT_TAGS || section.items.all { it.kind == YtFeedItem.KIND_TAG } -> ShelfKind.Moods
    section.layout == YtSection.LAYOUT_CAROUSEL || section.items.all { it.kind == YtFeedItem.KIND_CHANNEL } -> ShelfKind.Channels
    section.header == null -> ShelfKind.Feed
    section.items.all { it.kind == YtFeedItem.KIND_VIDEO } && (section.playMode == YtSection.PLAY_QUEUE || section.items.all { it.squareThumb() }) -> ShelfKind.Songs
    else -> ShelfKind.Cards
}

internal fun YtFeedItem.squareThumb(): Boolean {
    val thumb = thumbs.lastOrNull() ?: return false
    val w = thumb.w ?: return false
    val h = thumb.h ?: return false
    return w in (h * 9 / 10)..(h * 11 / 10)
}

internal fun YtFeedItem.subtitle(): String? = listOfNotNull(subtitleLine1, subtitleLine2).joinToString(" · ").ifBlank { null }

/** [FeedItemRow] in a list that scrolls down, where a video swipes as any song does. */
@Composable
internal fun SwipeableFeedRow(
    item: YtFeedItem,
    section: YtSection,
    coordinator: PlaybackCoordinator,
    onOpen: ((YtFeedItem) -> Unit)?,
    onPlayItem: ((YtFeedItem) -> Unit)?,
) = SwipeActionsRow(itemActions(item, coordinator).takeIf { item.kind == YtFeedItem.KIND_VIDEO }) { FeedItemRow(item, section, coordinator, onOpen, onPlayItem) }

/** One video, playlist or channel as a [MediaRow]: the rows of a headerless feed, the columns of a songs shelf. */
@Composable
internal fun FeedItemRow(
    item: YtFeedItem,
    section: YtSection,
    coordinator: PlaybackCoordinator,
    onOpen: ((YtFeedItem) -> Unit)?,
    onPlayItem: ((YtFeedItem) -> Unit)?,
    modifier: Modifier = Modifier,
    padding: PaddingValues = io.sonora.core.design.MediaRowPadding,
) {
    val actions = itemActions(item, coordinator)
    val wide = item.kind == YtFeedItem.KIND_VIDEO && !item.squareThumb()
    MediaRow(
        title = item.title,
        modifier = modifier.itemPress(rememberItemClick(item, section, coordinator, onOpen, onPlayItem), actions).a11yRowLabel(feedItemLabel(item)),
        subtitle = item.subtitle(),
        lead = MediaRowLead.Art(wide = wide, round = item.kind == YtFeedItem.KIND_CHANNEL, marks = { FeedBadgeMarks(item) }) { shape ->
            ThumbImage(item.thumbs, shape) { ThumbPlaceholder(Symbols.Default.MusicNote, 22.dp) }
        },
        duration = item.duration?.takeIf { !wide },
        contentPadding = padding,
        contentModifier = Modifier.a11ySilent(),
    ) {
        if (!actions.isEmpty) MoreMenu(actions)
    }
}

/** One video or playlist of a headerless feed as a card filling its column, with its menu; a channel stays a row. */
@Composable
internal fun FeedItemCard(
    item: YtFeedItem,
    section: YtSection,
    coordinator: PlaybackCoordinator,
    onOpen: ((YtFeedItem) -> Unit)?,
    onPlayItem: ((YtFeedItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (item.kind == YtFeedItem.KIND_CHANNEL) {
        FeedItemRow(item, section, coordinator, onOpen, onPlayItem, modifier, padding = PaddingValues(vertical = 4.dp))
        return
    }
    val actions = itemActions(item, coordinator)
    MediaCard(
        title = item.title,
        width = Dp.Unspecified,
        modifier = modifier.clip(FeedCardShape).itemPress(rememberItemClick(item, section, coordinator, onOpen, onPlayItem), actions).a11yRowLabel(feedItemLabel(item)),
        subtitle = item.subtitle(),
        aspectRatio = 16f / 9f,
        overlay = {
            WatchedBar(item, Modifier.align(Alignment.BottomCenter))
            Badges(item, Modifier.align(Alignment.BottomEnd).padding(8.dp), textSize = 12, iconSize = 16.dp)
            FeedBadgeMarks(item)
        },
        contentModifier = Modifier.a11ySilent(),
        trailing = { if (!actions.isEmpty) MoreMenu(actions, Modifier.offset(x = 12.dp), hitSize = GRID_MENU_HIT) },
    ) { shape -> ThumbImage(item.thumbs, shape) { ThumbPlaceholder(Symbols.Outlined.OndemandVideo, 48.dp) } }
}

/** Songs four to a column, the columns scrolling sideways, the next one peeking in. */
@Composable
internal fun SongsShelf(section: YtSection, coordinator: PlaybackCoordinator, columnWidth: Dp, onOpen: ((YtFeedItem) -> Unit)?, onPlayItem: ((YtFeedItem) -> Unit)?) {
    val columns = section.items.chunked(SONGS_PER_COLUMN)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(columns, key = { i, _ -> i }) { _, column ->
            Column(Modifier.width(columnWidth)) {
                column.forEach { item ->
                    FeedItemRow(item, section, coordinator, onOpen, onPlayItem, padding = PaddingValues(vertical = 4.dp))
                }
            }
        }
    }
}

/** Playlists, albums and videos as cards: square for a square cover, 16:9 for a video's frame. */
@Composable
internal fun CardsShelf(section: YtSection, coordinator: PlaybackCoordinator, onOpen: ((YtFeedItem) -> Unit)?, onPlayItem: ((YtFeedItem) -> Unit)?) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(section.items, key = { i, item -> "$i:${item.id}" }) { _, item ->
            val square = item.kind != YtFeedItem.KIND_VIDEO && item.squareThumb() || item.album
            MediaCard(
                title = item.title,
                width = if (square) MediaCardSquare else MediaCardWide,
                modifier = Modifier.itemPress(rememberItemClick(item, section, coordinator, onOpen, onPlayItem), itemActions(item, coordinator))
                    .a11yRowLabel(feedItemLabel(item)),
                subtitle = item.subtitle(),
                contentModifier = Modifier.a11ySilent(),
                aspectRatio = if (square) 1f else 16f / 9f,
                overlay = {
                    WatchedBar(item, Modifier.align(Alignment.BottomCenter))
                    Badges(item, Modifier.align(Alignment.BottomEnd).padding(6.dp), textSize = 11, iconSize = 14.dp)
                    FeedBadgeMarks(item)
                },
            ) { shape -> ThumbImage(item.thumbs, shape) { ThumbPlaceholder(Symbols.AutoMirrored.Outlined.QueueMusic, 32.dp) } }
        }
    }
}

@Composable
internal fun ChannelsShelf(section: YtSection, coordinator: PlaybackCoordinator, onOpen: ((YtFeedItem) -> Unit)?, width: Dp = MediaCardRound) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        itemsIndexed(section.items, key = { i, item -> "$i:${item.id}" }) { _, item ->
            MediaCard(
                title = item.title,
                width = width,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).itemPress(rememberItemClick(item, section, coordinator, onOpen, null), itemActions(item, coordinator))
                    .a11yRowLabel(feedItemLabel(item)),
                subtitle = item.subtitleLine1,
                contentModifier = Modifier.a11ySilent(),
                round = true,
                overlay = { FeedBadgeMarks(item) },
            ) { shape -> ThumbImage(item.thumbs, shape) { ThumbPlaceholder(Symbols.Outlined.Person, 32.dp) } }
        }
    }
}

/** Moods and genres as tiles on two rows, each edged in its own color. */
@Composable
internal fun MoodsShelf(section: YtSection, onOpen: ((YtFeedItem) -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    LazyHorizontalGrid(
        GridCells.Fixed(2),
        Modifier.fillMaxWidth().height(MOOD_HEIGHT * 2 + 8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(section.items, key = { i, item -> "$i:${item.id}" }) { _, item ->
            Row(
                Modifier.width(MOOD_WIDTH).height(MOOD_HEIGHT).clip(RoundedCornerShape(12.dp)).background(scheme.surfaceContainerHigh)
                    .clickable(enabled = onOpen != null) { onOpen?.invoke(item) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(6.dp).fillMaxHeight().background(item.accentColor() ?: scheme.primary))
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}

private fun YtFeedItem.accentColor(): Color? = accent?.toLongOrNull(16)?.let { Color(it.toInt()) }

/** Barely rounded at the foot, where the subtitle starts at the very edge. */
private val FeedCardShape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 2.dp, bottomEnd = 2.dp)
private const val SONGS_PER_COLUMN = 4
private val MOOD_WIDTH = 150.dp
private val MOOD_HEIGHT = 48.dp
