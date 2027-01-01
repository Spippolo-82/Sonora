package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import io.sonora.core.design.MenuEntry
import io.sonora.core.marks.MarkedItem
import io.sonora.ui.widgets.ActionSheetHeader
import io.sonora.ui.widgets.ActionTile
import io.sonora.ui.widgets.ActionTiles
import io.sonora.ui.widgets.ActionTilesPerRow
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtSectionHeader
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_downloaded
import io.ymusic.ui.resources.a11y_kind_album
import io.ymusic.ui.resources.a11y_kind_channel
import io.ymusic.ui.resources.a11y_kind_live
import io.ymusic.ui.resources.a11y_kind_mix
import io.ymusic.ui.resources.a11y_kind_music_video
import io.ymusic.ui.resources.a11y_kind_playlist
import io.ymusic.ui.resources.a11y_kind_video
import io.ymusic.ui.resources.badge_live
import io.ymusic.ui.resources.cd_collapse
import io.ymusic.ui.resources.cd_expand
import io.ymusic.ui.resources.cd_more
import io.ymusic.ui.resources.cd_view_all
import io.ymusic.ui.resources.chart_top_music_videos
import io.ymusic.ui.resources.chart_top_music_videos_daily
import io.ymusic.ui.resources.chart_top_music_videos_weekly
import io.ymusic.ui.resources.chart_top_songs
import io.ymusic.ui.resources.chart_top_songs_daily
import io.ymusic.ui.resources.chart_top_songs_on_shorts
import io.ymusic.ui.resources.chart_top_songs_on_shorts_daily
import io.ymusic.ui.resources.chart_top_songs_on_shorts_weekly
import io.ymusic.ui.resources.chart_top_songs_weekly
import io.ymusic.ui.resources.chart_trending_music_videos
import io.ymusic.ui.resources.play_all
import io.ymusic.ui.resources.section_subscribed_channels
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.runSuspendCatching

/**
 * The feed building blocks from design/final/feed-components.html: one SectionHeader + the six
 * leaf item components (video/playlist/channel × list/grid). All values mirror the mockup CSS.
 */

internal val ListTitleStyle: TextStyle @Composable get() =
    TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink, lineHeight = 17.5.sp)
internal val ListTitleCompactStyle: TextStyle @Composable get() =
    TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink, lineHeight = 16.sp)
internal val ListSubStyle: TextStyle @Composable get() = TextStyle(fontSize = 11.5.sp, color = DesignColors.InkSecondary)
internal val GridTitleStyle: TextStyle @Composable get() =
    TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink, lineHeight = 15.6.sp)
internal val GridSubStyle: TextStyle @Composable get() = TextStyle(fontSize = 11.sp, color = DesignColors.InkSecondary)

/** What the ⋮ overflow offers for an item; empty = no overflow shown. */
class ItemActions internal constructor(
    val entries: List<MenuEntry>,
    /** Labels drawn with a trailing check — toggle-state items (e.g. "Download location"). */
    val checked: Set<String> = emptySet(),
    /** What the actions are about, heading their sheet. */
    val title: String? = null,
    /** The artist, album or channel under [title]. */
    val subtitle: String? = null,
    /** The actions a swipe on the row can run, as the settings name them. */
    val swipe: Map<SwipeAction, () -> Unit> = emptyMap(),
    /** The entries that are common song actions, by label: the song-menu setting hides and orders these. */
    val kinds: Map<String, SwipeAction> = emptyMap(),
    /** The entries of a YouTube video's menu, by label: the video-menu setting hides and orders these. */
    val videoKinds: Map<String, VideoMenuAction> = emptyMap(),
    /** The item whose heart and stars head the menu. */
    internal val mark: io.sonora.core.model.MediaUri? = null,
    /** Loads the item's cover, shown beside [title] at the head of the sheet. */
    internal val art: (suspend () -> String?)? = null,
    /** Labels shown greyed and not tappable. */
    val disabled: Set<String> = emptySet(),
    /** Whether the item's own list gives it a heart; null where it does not tell. */
    internal val liked: Boolean? = null,
    /** In place of [mark], the items picked together whose hearts and stars head the menu. */
    internal val marks: List<MarkedItem> = emptyList(),
) {
    /** No entry and no heart or stars: nothing to open. */
    internal val isEmpty: Boolean get() = entries.isEmpty() && mark == null && marks.isEmpty()
}

/**
 * A header's display title. Scraped titles arrive localized from YouTube and render verbatim; the
 * ones the engine SYNTHESIZES (charts, the subscriptions feed's channel row) carry a stable
 * [YtSectionHeader.titleKey] instead, resolved here — falling back to the engine's English text for
 * a key this build doesn't know, so a newer bundle's chart still shows a title.
 */
@Composable
private fun sectionTitle(header: YtSectionHeader?): String {
    val key = header?.titleKey ?: return header?.title.orEmpty()
    val resource = when (key) {
        "trending_music_videos" -> Res.string.chart_trending_music_videos
        "top_songs" -> Res.string.chart_top_songs
        "top_songs_daily" -> Res.string.chart_top_songs_daily
        "top_songs_weekly" -> Res.string.chart_top_songs_weekly
        "top_music_videos" -> Res.string.chart_top_music_videos
        "top_music_videos_daily" -> Res.string.chart_top_music_videos_daily
        "top_music_videos_weekly" -> Res.string.chart_top_music_videos_weekly
        "top_songs_on_shorts" -> Res.string.chart_top_songs_on_shorts
        "top_songs_on_shorts_daily" -> Res.string.chart_top_songs_on_shorts_daily
        "top_songs_on_shorts_weekly" -> Res.string.chart_top_songs_on_shorts_weekly
        "subscribed_channels" -> Res.string.section_subscribed_channels
        else -> null
    }
    return resource?.let { stringResource(it) } ?: header.title.orEmpty()
}

/**
 * Single-line section header: `[circle icon] · title · [count] · [CTA / collapse toggle]`, any part
 * optional (variants A–D in the mockup).
 */
@Composable
fun SectionHeader(
    header: YtSectionHeader?,
    modifier: Modifier = Modifier,
    collapsed: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    onCta: (() -> Unit)? = null,
) {
    Row(
        // Sections separate as hairline + air: the feed draws a divider above every section but
        // the first, and this top inset is the air on both sides of it.
        modifier.fillMaxWidth().padding(
            start = DesignSpacing.MarginCompact,
            end = DesignSpacing.MarginCompact,
            top = DesignSpacing.Space16,
            bottom = DesignSpacing.Space8,
        ),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The scanning anchor: a small accent tick before the title — the same accent the tab
        // underline uses — so a section boundary registers in peripheral vision while scrolling,
        // where a bold-only title blends into the item titles around it.
        Box(
            Modifier
                .size(width = 4.dp, height = 16.dp)
                .background(DesignColors.Accent, RoundedCornerShape(2.dp)),
        )
        if (header != null && header.iconThumbs.isNotEmpty()) {
            Box(
                Modifier.size(26.dp).clip(CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                ThumbImage(header.iconThumbs, CircleShape) {
                    ThumbPlaceholder(Symbols.Outlined.MusicNote, 14.dp, DesignColors.PlaceholderDim)
                }
            }
        }
        Text(
            sectionTitle(header),
            // A step above the 13.5sp item titles — with the tick, what makes headers land at a
            // glance rather than reading as another row of metadata.
            style = ShelfTitleStyle.copy(fontSize = 19.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = true).semantics { heading() },
        )
        header?.count?.let {
            Text(it, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, color = DesignColors.InkFaint))
        }
        when {
            // A navigable CTA owns the header slot even on a collapsible section — the collapse
            // toggle also lives in the Show-more pill under the rows, the View-all link only here.
            onToggle != null && header?.ctaDeeplink == null && header?.ctaAction == null -> ActionIcon(
                Symbols.Default.KeyboardArrowDown,
                stringResource(if (collapsed == false) Res.string.cd_collapse else Res.string.cd_expand),
                Modifier.rotate(if (collapsed == false) 180f else 0f),
                iconSize = 20.dp,
                tint = DesignColors.InkSoft,
                onClick = onToggle,
            )
            header?.ctaText != null || header?.ctaToken != null || header?.ctaDeeplink != null || header?.ctaAction != null -> {
                val playAll = header.ctaAction == YtSectionHeader.CTA_PLAY_ALL
                val cta = if (onCta != null && (header.ctaDeeplink != null || playAll)) onCta else null
                val label = header.ctaText ?: stringResource(if (playAll) Res.string.play_all else Res.string.cd_view_all)
                // The tap padding bleeds out of the layout, so the bigger target doesn't make the header taller.
                Box(if (cta != null) Modifier.bleed(SectionCtaPaddingH, SectionCtaPaddingV) else Modifier) {
                    Row(
                        if (cta != null) {
                            Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(role = Role.Button, onClick = cta)
                                .padding(horizontal = SectionCtaPaddingH, vertical = SectionCtaPaddingV)
                        } else {
                            Modifier
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (playAll) {
                            Icon(Symbols.Default.PlayArrow, null, Modifier.size(18.dp), tint = DesignColors.InkSoft)
                        }
                        // A tappable CTA always says what it does — the engine's label when it sent
                        // one, the app's localized text otherwise (shelf endpoints carry no text).
                        val text = if (header.ctaText != null || cta != null) label else null
                        text?.let { Text(it, style = TextStyle(fontSize = 13.5.sp, color = DesignColors.InkSoft)) }
                        if (!playAll) {
                            Icon(Symbols.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(18.dp), tint = DesignColors.InkSoft)
                        }
                    }
                }
            }
        }
    }
}

private val SectionCtaPaddingH = 10.dp
private val SectionCtaPaddingV = 6.dp

/** video / playlist / channel — list form, one row size per band: 92dp square thumb, or 16:9
 *  160×90 when [wide] (the [FeedLayout.WideList] band). [compactTitle] on narrow screens ([feedCompactTitleFor]). */
@Composable
fun FeedListItem(
    item: YtFeedItem,
    actions: ItemActions,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
    compactTitle: Boolean = false,
) = SwipeActionsRow(actions) { FeedListItemContent(item, actions, onClick, modifier, wide, compactTitle) }

@Composable
private fun FeedListItemContent(item: YtFeedItem, actions: ItemActions, onClick: (() -> Unit)?, modifier: Modifier, wide: Boolean, compactTitle: Boolean) {
    Row(
        modifier
            .fillMaxWidth()
            .itemPress(onClick, actions)
            .a11yRowLabel(feedItemLabel(item))
            // The trailing inset is the ⋮ button's own touch padding, so the row stops 4dp short of
            // the edge — same as the Library song row, so the two lists' dots align.
            .padding(
                start = DesignSpacing.MarginCompact,
                end = DesignSpacing.Space4,
                top = DesignSpacing.ListRowVertical,
                bottom = DesignSpacing.ListRowVertical,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        when {
            item.kind == YtFeedItem.KIND_CHANNEL -> CircleThumb(item, 74.dp, Modifier.clearAndSetSemantics {})
            wide -> RectThumb(item, width = 160.dp, height = 90.dp, Modifier.clearAndSetSemantics {})
            else -> RectThumb(item, width = 92.dp, height = 92.dp, Modifier.clearAndSetSemantics {})
        }
        Spacer(Modifier.width(DesignSpacing.Space16))
        // A row with no ⋮ has nothing to absorb that inset, so the text restores the full 16dp itself.
        val bare = actions.entries.isEmpty()
        Column(Modifier.weight(1f).padding(end = if (bare) 12.dp else 0.dp).clearAndSetSemantics {}) {
            Text(
                item.title,
                style = if (compactTitle) ListTitleCompactStyle else ListTitleStyle,
                maxLines = if (wide) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(sub, style = ListSubStyle, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (actions.entries.isNotEmpty()) MoreMenu(actions, Modifier.align(Alignment.Top).padding(top = 2.dp), inFocusableItem = onClick != null)
    }
}

/** video / playlist — grid card: 16:9 thumb + title/sub row with the ⋮ beside the title. */
@Composable
fun FeedGridCard(
    item: YtFeedItem,
    actions: ItemActions,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    inset: Dp = GRID_CARD_INSET,
) {
    if (item.kind == YtFeedItem.KIND_CHANNEL) {
        ChannelGridCard(item, actions, onClick, modifier, inset)
        return
    }
    // clip → clickable → padding: the hover/ripple gets rounded corners and a breathing inset
    // around the content (grid callers shave the inset off their gaps to keep the visual metrics).
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .itemPress(onClick, actions)
            .a11yRowLabel(feedItemLabel(item))
            .padding(inset),
    ) {
        // Content is inset on all four sides (top==bottom, left==right). The
        // playlist stack tab draws OVERLAPPING into the top inset (the mockup's `top:-5px` overlay)
        // — no reserved strip, so every card's thumb sits at the same offset.
        Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            if (item.kind == YtFeedItem.KIND_PLAYLIST) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .offset(y = (-4).dp)
                        .height(4.dp)
                        .background(DesignColors.StackTab, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                )
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                ThumbImage(item.thumbs, RoundedCornerShape(8.dp)) {
                    ThumbPlaceholder(Symbols.Outlined.Image, 22.dp)
                }
                WatchedBar(item, Modifier.align(Alignment.BottomCenter))
                Badges(item, Modifier.align(Alignment.BottomEnd).padding(4.dp), textSize = 11, iconSize = 14.dp)
                VideoBadgeMarks(item)
                if (isAvailableOffline(item)) AvailableOfflineMark(Modifier.align(Alignment.TopStart))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).clearAndSetSemantics {}) {
                Text(item.title, style = GridTitleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sub = listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = GridSubStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                }
            }
            if (actions.entries.isNotEmpty()) {
                MoreMenu(
                    actions,
                    Modifier.overhangEnd(inset).padding(top = 5.dp),
                    inFocusableItem = onClick != null,
                    hitSize = GRID_MENU_HIT,
                )
            }
        }
    }
}

/** Lays the element out [overhang] narrower than it measures, its end spilling past its slot. */
private fun Modifier.overhangEnd(overhang: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0))
    layout((placeable.width - overhang.roundToPx()).coerceAtLeast(0), placeable.height) {
        placeable.placeRelative(0, 0)
    }
}

/** channel — grid card: centered circle avatar + name + subtitle, the ⋮ in the corner. */
@Composable
private fun ChannelGridCard(
    item: YtFeedItem,
    actions: ItemActions,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    inset: Dp = GRID_CARD_INSET,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .itemPress(onClick, actions)
            .a11yRowLabel(feedItemLabel(item))
            .padding(inset),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            CircleThumb(item, 76.dp, Modifier.clearAndSetSemantics {})
            Text(
                item.title,
                style = GridTitleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp).clearAndSetSemantics {},
            )
            item.subtitleLine1?.let {
                Text(
                    it,
                    style = GridSubStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).clearAndSetSemantics {},
                )
            }
        }
        if (actions.entries.isNotEmpty()) MoreMenu(actions, Modifier.align(Alignment.TopEnd), inFocusableItem = onClick != null)
    }
}

/** The bordered "Show more (N)" / "Show less" pill under a collapsible section. */
@Composable
fun ShowMoreButton(label: String, expanded: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ChipTapArea(onClick, modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) { indication ->
        Row(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .border(1.dp, DesignColors.OutlineSoft, RoundedCornerShape(999.dp))
                .then(indication)
                .chipPadding(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = TextStyle(fontSize = ChipTextSize, fontWeight = FontWeight.SemiBold, color = DesignColors.InkMuted))
            Icon(
                Symbols.Default.KeyboardArrowDown,
                null,
                Modifier.size(15.dp).rotate(if (expanded) 180f else 0f),
                tint = DesignColors.InkMuted,
            )
        }
    }
}

/** A KIND_TAG section (Explore's Moods & genres, and the New releases / Charts / Moods & genres entry
 *  buttons) rendered as a wrap of navigation pills — no artwork, each opens its browse via [onOpen]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagFlow(items: List<YtFeedItem>, onOpen: ((YtFeedItem) -> Unit)?, itemModifier: (Int) -> Modifier = { Modifier }) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item -> TagPill(item.title, item.accent, itemModifier(index)) { onOpen?.invoke(item) } }
    }
}

/** A [YtSection.LAYOUT_CAROUSEL] row: avatar-over-name cells scrolling horizontally at every width. */
@Composable
internal fun ChannelCarousel(items: List<YtFeedItem>, onOpen: ((YtFeedItem) -> Unit)?, itemModifier: (Int) -> Modifier = { Modifier }) {
    val rowState = rememberLazyListState()
    LazyRow(
        Modifier.horizontalMouseDragScroll(rowState),
        state = rowState,
        contentPadding = PaddingValues(horizontal = DesignSpacing.MarginCompact - DesignSpacing.Space4),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
    ) {
        items(items.size) { i ->
            val item = items[i]
            Column(
                Modifier
                    .width(CAROUSEL_CELL_WIDTH)
                    .clip(RoundedCornerShape(20.dp))
                    .then(itemModifier(i))
                    .then(if (onOpen != null) Modifier.clickable { onOpen(item) } else Modifier)
                    .padding(DesignSpacing.Space4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space4),
            ) {
                CircleThumb(item, 64.dp)
                Text(
                    item.title,
                    style = GridSubStyle.copy(color = DesignColors.Ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val CAROUSEL_CELL_WIDTH = 80.dp

/** One navigation pill: a rounded, softly-filled chip whose border takes the tag's backend accent
 *  colour (YouTube Music's per-mood/genre colour, 8-hex AARRGGBB) when present. */
@Composable
private fun TagPill(label: String, accent: String?, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    val border = remember(accent) { accent?.let { runCatching { Color(it.toLong(16)) }.getOrNull() } } ?: DesignColors.OutlineSoft
    ChipTapArea(onClick, modifier) { indication ->
        Text(
            label,
            style = TextStyle(fontSize = ChipTextSize, fontWeight = FontWeight.Medium, color = DesignColors.Ink),
            maxLines = 1,
            // Fill + border are shape-aware (anti-aliased) and drawn BEFORE the clip; clipping first would
            // hard-cut the border's outer half against an aliased edge (the jagged look). Clip last, only
            // so the click ripple stays inside the pill.
            modifier = Modifier
                .background(DesignColors.SurfaceElevated, shape)
                .border(1.dp, border, shape)
                .clip(shape)
                .then(indication)
                .chipPadding(),
        )
    }
}

internal val MoreMenuHitSize = 40.dp

/** A tap runs [onClick]; on touch screens a long press opens [actions] as their sheet. */
@Composable
internal fun Modifier.itemPress(onClick: (() -> Unit)?, actions: ItemActions?): Modifier {
    val longPress = rememberLongPressSheet(actions)
    return when {
        onClick != null && longPress != null -> this.combinedClickable(onLongClickLabel = stringResource(Res.string.cd_more), onLongClick = longPress, onClick = onClick)
        onClick != null -> this.clickable(onClick = onClick)
        else -> this
    }
}

/** On touch screens, what a long press on an item does: open [actions] as the ⋮ sheet; null where there is none. */
@Composable
internal fun rememberLongPressSheet(actions: ItemActions?): (() -> Unit)? {
    if (!sheetMenus || actions == null || actions.isEmpty) return null
    var open by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    if (open) ActionSheet(actions) { open = false }
    return {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        open = true
    }
}

/** Touch screens open an item's actions as a sheet from the bottom, where the thumb is; pointers and TV keep the menu. */
internal val sheetMenus: Boolean get() = platformUsesTouch && !platformIsTelevision

/**
 * An item's actions as a bottom sheet: the shared head (cover, title, stars and heart), the first [ActionTilesPerRow]
 * actions as tiles when there are more, the rest as rows, the checked ones marked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionSheet(actions: ItemActions, onDismiss: () -> Unit) {
    SonoraSheet(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            val mark = rememberMenuMark(actions)
            actions.title?.let { title ->
                val load = actions.art
                val url by produceState<String?>(null, load) { value = load?.let { runSuspendCatching { it() }.getOrNull() } }
                ActionSheetHeader(title, actions.subtitle, url, showArt = load != null, mark = mark)
            } ?: mark?.let { MarkRow(it, Modifier.padding(horizontal = 12.dp)) }
            val arranged = actions.arranged()
            val tiles = if (actions.title != null && arranged.size > ActionTilesPerRow) {
                arranged.filter { it.label !in actions.checked }.take(ActionTilesPerRow)
            } else {
                emptyList()
            }
            if (tiles.isNotEmpty()) {
                ActionTiles(
                    tiles.map { ActionTile(rememberVectorPainter(it.icon), it.label, it.label !in actions.disabled, it.onClick) },
                    onDismiss,
                )
            }
            val rows = arranged - tiles.toSet()
            if (rows.isNotEmpty()) {
                SegmentedList(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = if (tiles.isEmpty()) 4.dp else 12.dp)) {
                    rows.forEach { entry ->
                        val enabled = entry.label !in actions.disabled
                        ListTile(
                            entry.label,
                            modifier = Modifier.alpha(if (enabled) 1f else 0.38f),
                            lead = { Icon(entry.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                            trailing = if (entry.label in actions.checked) {
                                { Icon(Symbols.Default.Check, null, tint = DesignColors.Accent) }
                            } else {
                                null
                            },
                            onClick = if (enabled) {
                                {
                                    onDismiss()
                                    entry.onClick()
                                }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * A ⋮ menu. In a focusable item ([inFocusableItem]) it is not a focus stop, so Tab moves item to
 * item: the keyboard opens it with Shift+F10 or the context-menu key on its item (in an [itemList]),
 * a screen reader through the item's custom action, which merges into the item. A TV remote has
 * neither key nor Tab, so there it stays focusable, entered from its item (see [itemList]).
 */
@Composable
internal fun MoreMenu(
    actions: ItemActions,
    modifier: Modifier = Modifier,
    inFocusableItem: Boolean = true,
    hitSize: Dp = MoreMenuHitSize,
) {
    var open by remember { mutableStateOf(false) }
    var openedByKey by remember { mutableStateOf(false) }
    var pointer by remember { mutableStateOf<Offset?>(null) }
    var height by remember { mutableStateOf(0) }
    val moreLabel = stringResource(Res.string.cd_more)
    val itemMenu = if (inFocusableItem) {
        Modifier
            .itemMenuAnchor { at ->
                openedByKey = at == null
                pointer = at
                open = true
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(moreLabel) {
                        open = true
                        true
                    },
                )
            }
    } else {
        Modifier
    }
    Box(modifier.then(itemMenu).onSizeChanged { height = it.height }) {
        ActionIcon(
            Symbols.Default.MoreVert,
            moreLabel,
            modifier = if (inFocusableItem) {
                Modifier.focusProperties { canFocus = platformIsTelevision }.tvExitSideways()
            } else {
                Modifier
            },
            hitSize = hitSize,
            tint = DesignColors.IconDots,
            onClick = { open = true },
        )
        val dismiss = {
            open = false
            openedByKey = false
            pointer = null
        }
        if (sheetMenus) {
            if (open) ActionSheet(actions, onDismiss = dismiss)
            return@Box
        }
        val at = pointer?.let { with(LocalDensity.current) { DpOffset(it.x.toDp(), (it.y - height).toDp()) } } ?: DpOffset.Zero
        DropdownMenu(expanded = open, onDismissRequest = dismiss, offset = at) {
            val firstEntry = remember { FocusRequester() }
            rememberMenuMark(actions)?.let { MarkRow(it, Modifier.padding(horizontal = 4.dp)) }
            val arranged = actions.arranged()
            val firstEnabled = arranged.indexOfFirst { it.label !in actions.disabled }
            arranged.forEachIndexed { index, entry ->
                val label = entry.label
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(entry.icon, contentDescription = null) },
                    trailingIcon = if (label in actions.checked) {
                        { Icon(Symbols.Default.Check, contentDescription = null, tint = DesignColors.Accent) }
                    } else {
                        null
                    },
                    onClick = { entry.onClick(); dismiss() },
                    enabled = label !in actions.disabled,
                    modifier = if (index == firstEnabled) Modifier.focusRequester(firstEntry) else Modifier,
                )
            }
            if (openedByKey && firstEnabled >= 0) {
                LaunchedEffect(Unit) { firstEntry.requestFocus() }
            }
        }
    }
}

/**
 * What a screen reader says for a feed card, in place of its children: the kind (the thumbnail
 * is the only visual cue), the title, the length in words (a clock badge reads "five oh three"),
 * the subtitle, then the thumbnail's downloaded mark.
 */
@Composable
internal fun feedItemLabel(item: YtFeedItem): String {
    val kind = when {
        item.kind == YtFeedItem.KIND_CHANNEL -> Res.string.a11y_kind_channel
        item.id.startsWith("RD") && item.kind == YtFeedItem.KIND_PLAYLIST -> Res.string.a11y_kind_mix
        item.album -> Res.string.a11y_kind_album
        item.kind == YtFeedItem.KIND_PLAYLIST -> Res.string.a11y_kind_playlist
        item.kind != YtFeedItem.KIND_VIDEO -> null
        item.live -> Res.string.a11y_kind_live
        item.musicVideo -> Res.string.a11y_kind_music_video
        else -> Res.string.a11y_kind_video
    }
    val sub = listOfNotNull(item.subtitleLine1, item.subtitleLine2).joinToString(" · ")
    return listOfNotNull(
        kind?.let { stringResource(it) },
        item.title,
        item.durationMs?.let { spokenDuration(it) },
        item.itemCount?.takeIf { it !in sub },
        sub,
        if (isAvailableOffline(item)) stringResource(Res.string.a11y_downloaded) else null,
    ).filter { it.isNotEmpty() }.joinToString(", ")
}

@Composable
private fun CircleThumb(item: YtFeedItem, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        ThumbImage(item.thumbs, CircleShape) {
            ThumbPlaceholder(Symbols.Outlined.Person, 28.dp)
        }
    }
}

/** Square/16:9 list thumbnail; playlists get the stacked-cards shadow behind it. */
@Composable
private fun RectThumb(
    item: YtFeedItem,
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val stacked = item.kind == YtFeedItem.KIND_PLAYLIST
    val stackFar = DesignColors.StackFar
    val stackNear = DesignColors.StackNear
    Box(
        modifier
            .size(width = width, height = height)
            .then(if (stacked) Modifier.drawBehind { drawPlaylistStack(stackFar, stackNear) } else Modifier)
            .clip(RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        ThumbImage(item.thumbs, RoundedCornerShape(10.dp)) {
            ThumbPlaceholder(Symbols.Outlined.Image, if (height < 80.dp) 21.dp else 30.dp)
        }
        WatchedBar(item, Modifier.align(Alignment.BottomCenter))
        Badges(item, Modifier.align(Alignment.BottomEnd).padding(4.dp), textSize = 11, iconSize = 14.dp)
        VideoBadgeMarks(item)
        if (isAvailableOffline(item)) AvailableOfflineMark(Modifier.align(Alignment.TopStart))
    }
}

/** The narrowest a grid card may render — the column count is however many of these fit. A TV's 1200dp screen
 *  (see the app's TV density) fits four columns beside the open rail. */
val GRID_CARD_MIN_WIDTH: Dp get() = if (platformIsTelevision) 200.dp else 270.dp

/** The hover/ripple's breathing room inside a grid card; grid gaps subtract it (2× between cards). */
val GRID_CARD_INSET = 8.dp

/** A grid card ⋮'s hit circle; its end overhangs into the card inset to bring the glyph to the edge. */
val GRID_MENU_HIT = 32.dp

/** YouTube's watch-progress bar along the thumbnail's bottom edge; nothing when unwatched. */
@Composable
internal fun WatchedBar(item: YtFeedItem, modifier: Modifier) {
    val percent = item.watchedPercent ?: return
    Box(modifier.fillMaxWidth().height(3.dp).background(DesignColors.WatchedTrack)) {
        Box(Modifier.fillMaxWidth(percent / 100f).fillMaxHeight().background(DesignColors.WatchedFill))
    }
}

/** YouTube's red LIVE pill. */
@Composable
internal fun LiveBadge(textSize: Int, modifier: Modifier = Modifier) {
    Text(
        stringResource(Res.string.badge_live),
        style = TextStyle(fontSize = textSize.sp, fontWeight = FontWeight.Bold, color = Color.White),
        modifier = modifier.background(Color(0xFFCC0000), RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 2.dp),
    )
}

/** Duration / item-count / LIVE badge in the thumbnail's bottom-right corner. A Mix (RD… id, the
 *  endless YouTube radio) swaps the playlist glyph for the infinity mark. */
@Composable
internal fun Badges(item: YtFeedItem, modifier: Modifier, textSize: Int, iconSize: androidx.compose.ui.unit.Dp) {
    val badgeText = TextStyle(fontSize = textSize.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
    when {
        item.live -> LiveBadge(textSize, modifier)
        // Any playlist-kind item gets the corner glyph — a count when the source gave one (WEB),
        // just the icon when it didn't (YouTube Music cards). The glyph names the kind: an endless
        // Mix (RD… id) → infinity, an album → the record, anything else → the playlist mark.
        item.kind == YtFeedItem.KIND_PLAYLIST || item.itemCount != null -> Row(
            modifier.background(DesignColors.BadgeScrim, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                when {
                    item.id.startsWith("RD") -> Symbols.Default.AllInclusive
                    item.album -> Symbols.Outlined.Album
                    else -> Symbols.AutoMirrored.Filled.PlaylistPlay
                },
                null,
                Modifier.size(iconSize),
                tint = Color.White,
            )
            item.itemCount?.let { Text(it, style = badgeText) }
        }
        item.duration != null -> Row(
            modifier.background(DesignColors.BadgeInk, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 2.dp)
                .spokenAs(
                    listOfNotNull(
                        if (item.musicVideo) stringResource(Res.string.a11y_kind_music_video) else null,
                        spokenLength(item.durationMs, item.duration) ?: item.duration,
                    ).joinToString(", "),
                ),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // YouTube's music-video mark: the note glyph ahead of the duration.
            if (item.musicVideo) {
                Icon(Symbols.Outlined.MusicNote, null, Modifier.size(iconSize), tint = Color.White)
            }
            Text(item.duration!!, style = badgeText)
        }
        item.musicVideo -> Icon(
            Symbols.Outlined.MusicNote,
            null,
            modifier
                .background(DesignColors.BadgeInk, RoundedCornerShape(3.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .size(iconSize)
                .spokenAs(stringResource(Res.string.a11y_kind_music_video)),
            tint = Color.White,
        )
        item.album -> Icon(
            Symbols.Outlined.Album,
            null,
            modifier
                .background(DesignColors.BadgeScrim, RoundedCornerShape(3.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .size(iconSize)
                .spokenAs(stringResource(Res.string.a11y_kind_album)),
            tint = Color.White,
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawPlaylistStack(stackFar: Color, stackNear: Color) {
    // The two card edges peeking up-right behind a playlist thumb (mockup box-shadow offsets).
    val r = CornerRadius(6.dp.toPx())
    fun layer(offsetPx: Float, shrinkPx: Float, color: Color) {
        drawRoundRect(
            color = color,
            topLeft = Offset(offsetPx + shrinkPx, -offsetPx + shrinkPx),
            size = Size(size.width - 2 * shrinkPx, size.height - 2 * shrinkPx),
            cornerRadius = r,
        )
    }
    layer(8.dp.toPx(), 2.dp.toPx(), stackFar)
    layer(4.dp.toPx(), 1.dp.toPx(), stackNear)
}
