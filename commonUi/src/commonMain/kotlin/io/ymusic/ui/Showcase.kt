package io.ymusic.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val SHOWCASE_TAG = "showcase"

internal val ShowcaseCoverShape = RoundedCornerShape(16.dp)

internal class ShowcaseAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
)

/** One page of a [Showcase]: [cover] fills the cover box, clipped to [ShowcaseCoverShape]. */
internal class ShowcaseSlide(
    val title: String,
    val subtitle: String?,
    val facts: String?,
    val onOpen: () -> Unit,
    val primary: ShowcaseAction,
    val secondary: ShowcaseAction?,
    val wide: Boolean = false,
    val cover: @Composable BoxScope.() -> Unit,
)

/**
 * The top of every source's home, as in Rufin: one item full width on a band in the accent, its cover beside the
 * title, subtitle and facts, two actions under them. A swipe brings the next item; a tap on the cover opens it.
 * A page whose item changes (by [key]) fades to the new one with [RefreshCrossfade].
 */
@Composable
internal fun <T> Showcase(items: List<T>, busy: Boolean, key: (T) -> Any? = { it }, slide: @Composable (T) -> ShowcaseSlide) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    HorizontalPager(pager, Modifier.fillMaxWidth().testTag(SHOWCASE_TAG), key = { it }) { page ->
        RefreshCrossfade(items[page], key) { ShowcasePage(slide(it), busy) }
    }
}

@Composable
private fun ShowcasePage(slide: ShowcaseSlide, busy: Boolean) {
    val band = MaterialTheme.colorScheme.primaryContainer
    val onBand = MaterialTheme.colorScheme.onPrimaryContainer
    val bandEnd = lerp(band, MaterialTheme.colorScheme.primary, 0.25f)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverHeight = ((maxWidth - 32.dp) * 0.3f).coerceIn(112.dp, 196.dp)
        val coverWidth: Dp = if (slide.wide) coverHeight * 16f / 9f else coverHeight
        val textStart = 16.dp + coverWidth.coerceAtMost(maxWidth * 0.4f) + 16.dp
        val coverShown = if (slide.wide) coverWidth.coerceAtMost(maxWidth * 0.4f) else coverWidth
        val compact = maxWidth - textStart < 300.dp
        val coverShownHeight = if (slide.wide) coverShown * 9f / 16f else coverHeight
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(band, bandEnd)))
                    .padding(start = textStart, end = 16.dp, top = 24.dp, bottom = 12.dp)
                    .heightIn(min = coverShownHeight * 0.9f - 20.dp),
                contentAlignment = Alignment.BottomStart,
            ) {
                // Reserves the tallest text block, so every page has the same height and its actions sit at the same
                // place: a crossfade between two pages then never shows two sets of buttons.
                Column(Modifier.alpha(0f).clearAndSetSemantics {}) {
                    Text("", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, minLines = 2)
                    Text("", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
                    Text("", style = MaterialTheme.typography.bodySmall, minLines = 2, modifier = Modifier.padding(top = 6.dp))
                }
                Column {
                    Text(
                        slide.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onBand,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    slide.subtitle?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = onBand.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    slide.facts?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = onBand.copy(alpha = 0.8f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
            Row(
                Modifier.padding(start = textStart, end = 16.dp, top = 12.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShowcasePill(slide.primary, primary = true, enabled = !busy, Modifier.weight(1f, fill = false))
                slide.secondary?.let { ShowcasePill(it, primary = false, enabled = !busy, iconOnly = compact) }
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        Box(
            Modifier.padding(start = 16.dp, top = 24.dp).size(coverShown, coverShownHeight)
                .shadow(14.dp, ShowcaseCoverShape)
                .clip(ShowcaseCoverShape)
                .clickable(onClick = slide.onOpen),
            contentAlignment = Alignment.Center,
        ) {
            slide.cover(this)
        }
    }
}

/** The primary action in the accent, the other in a tonal fill. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShowcasePill(action: ShowcaseAction, primary: Boolean, enabled: Boolean, modifier: Modifier = Modifier, iconOnly: Boolean = false) {
    val container = if (primary) DesignColors.Accent else MaterialTheme.colorScheme.secondaryContainer
    val content = if (primary) DesignColors.OnAccent else MaterialTheme.colorScheme.onSecondaryContainer
    val interaction = remember { MutableInteractionSource() }
    val shape = expressivePressShape(interaction, rest = 20.dp, pressed = 10.dp)
    Row(
        modifier.height(40.dp).clip(shape).background(container)
            .combinedClickable(
                interactionSource = interaction,
                indication = ripple(),
                enabled = enabled,
                onClick = action.onClick,
                onLongClick = action.onLongClick,
            )
            .then(if (iconOnly) Modifier.a11yActionLabel(action.label).padding(horizontal = 11.dp) else Modifier.padding(start = 14.dp, end = 18.dp)),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(action.icon, null, Modifier.size(18.dp), tint = content)
        if (!iconOnly) {
            Text(action.label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
