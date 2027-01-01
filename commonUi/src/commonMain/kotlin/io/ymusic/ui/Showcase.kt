package io.ymusic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ShowcaseFact
import io.sonora.ui.art.ArtSeeds

internal const val SHOWCASE_TAG = "showcase"

internal val ShowcaseCoverShape = RoundedCornerShape(16.dp)

internal class ShowcaseAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val onLongClick: (() -> Unit)? = null,
)

/** The heart of a showcase page, [liked] or not. */
internal class ShowcaseFavorite(val liked: Boolean, val onToggle: () -> Unit)

/**
 * One page of a [Showcase]: [cover] fills the cover box, clipped to [ShowcaseCoverShape]; [art] is the cover's
 * address, whose colors tint the showcase while the page is shown.
 */
internal class ShowcaseSlide(
    val title: String,
    val subtitle: String?,
    val facts: List<ShowcaseFact>,
    val onOpen: () -> Unit,
    val primary: ShowcaseAction,
    val secondary: ShowcaseAction?,
    val favorite: ShowcaseFavorite? = null,
    val art: String? = null,
    val wide: Boolean = false,
    val cover: @Composable BoxScope.() -> Unit,
)

/** The colors of the page shown, taken from its cover. */
internal class ShowcaseColors(val band: Color, val onBand: Color, val accent: Color, val onAccent: Color)

/**
 * The top of every source's home, as in Rufin: one item full width over a wash in its cover's colors that fades
 * into the page, its cover beside the title, subtitle and a pill of facts, the actions under them. A swipe brings
 * the next item; a tap on the cover opens it. A page whose item changes (by [key]) fades to the new one with
 * [RefreshCrossfade]. [atTop] when nothing sits above it, so its wash reaches up behind the bars.
 */
@Composable
internal fun <T> Showcase(
    items: List<T>,
    busy: Boolean,
    key: (T) -> Any? = { it },
    atTop: Boolean = false,
    slide: @Composable (T) -> ShowcaseSlide,
) {
    if (items.isEmpty()) return
    val pager = rememberPagerState { items.size }
    val seeds = remember { mutableStateMapOf<Any?, Color>() }
    val colors = showcaseColors(items.getOrNull(pager.currentPage)?.let { seeds[key(it)] })
    if (atTop) TintChrome(colors.band)
    var pillSpace by remember(LocalDensity.current) { mutableStateOf(FACTS_PILL_SPACE) }
    Column(
        Modifier.fillMaxWidth().testTag(SHOWCASE_TAG).background(
            Brush.verticalGradient(
                0f to colors.band,
                0.55f to colors.band.copy(alpha = 0.6f),
                1f to colors.band.copy(alpha = 0f),
            ),
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val others = maxWidth >= ShowcaseOthersMinWidth && items.size > 1
            Row(verticalAlignment = Alignment.CenterVertically) {
                HorizontalPager(pager, Modifier.weight(1f), key = { it }) { page ->
                    RefreshCrossfade(items[page], key) { item ->
                        val s = slide(item)
                        val seed = rememberShowcaseSeed(s.art)
                        LaunchedEffect(seed) { if (seed != null) seeds[key(item)] = seed }
                        ShowcasePage(s, busy, colors, pillSpace) { pillSpace = maxOf(pillSpace, it) }
                    }
                }
                if (others) ShowcaseOthers(items, pager, key, colors, slide)
            }
        }
        ShowcaseDots(items.size, pager.currentPage, colors)
    }
}

@Composable
internal fun showcaseColors(seed: Color?): ShowcaseColors {
    val dark = DesignColors.isDark
    val fallback = MaterialTheme.colorScheme
    val target = remember(seed, dark, fallback) {
        val scheme = seed?.let { materialScheme(it, dark) } ?: fallback
        ShowcaseColors(scheme.primaryContainer, scheme.onPrimaryContainer, scheme.primary, scheme.onPrimary)
    }
    val spec = tween<Color>(SHOWCASE_BLEND_MS)
    val band by animateColorAsState(target.band, spec)
    val onBand by animateColorAsState(target.onBand, spec)
    val accent by animateColorAsState(target.accent, spec)
    val onAccent by animateColorAsState(target.onAccent, spec)
    return ShowcaseColors(band, onBand, accent, onAccent)
}

/** The dominant color of the cover at [url]; null while it loads and for a cover without one. */
@Composable
internal fun rememberShowcaseSeed(url: String?): Color? {
    val loader = LocalImageLoader.current
    return produceState(url?.let(ArtSeeds::cached), url, loader) {
        if (url == null || loader == null) return@produceState
        value = ArtSeeds.of(loader, url)
    }.value
}

private const val SHOWCASE_BLEND_MS = 500
private val ShowcaseButtonsBesideCoverMinWidth = 400.dp

@Composable
private fun ShowcasePage(slide: ShowcaseSlide, busy: Boolean, colors: ShowcaseColors, pillSpace: Dp, onPillHeight: (Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val coverHeight = ((maxWidth - 32.dp) * 0.3f).coerceIn(112.dp, if (maxWidth >= ShowcaseBigCoverMinWidth) 228.dp else 196.dp)
        val coverShown: Dp = if (slide.wide) (coverHeight * 16f / 9f).coerceAtMost(maxWidth * 0.4f) else coverHeight
        val coverShownHeight = if (slide.wide) coverShown * 9f / 16f else coverHeight
        val textStart = 16.dp + coverShown + 16.dp
        // Beside a small cover the heart leaves the button too little room for its label.
        val fromEdge = slide.wide || slide.favorite != null && maxWidth < ShowcaseButtonsBesideCoverMinWidth * LocalDensity.current.fontScale.coerceAtLeast(1f)
        Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(coverShown, coverShownHeight)
                        .shadow(14.dp, ShowcaseCoverShape)
                        .clip(ShowcaseCoverShape)
                        .clickable(onClick = slide.onOpen),
                    contentAlignment = Alignment.Center,
                ) {
                    slide.cover(this)
                }
                Spacer(Modifier.width(16.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    // Reserves the tallest text block, so every page has the same height and its actions sit at the
                    // same place: a crossfade between two pages then never shows two sets of buttons.
                    Column(Modifier.alpha(0f).clearAndSetSemantics {}) {
                        Text("", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, minLines = 2)
                        Text("", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(pillSpace))
                    }
                    ShowcaseText(slide, colors, onPillHeight)
                }
            }
            Row(
                Modifier.padding(start = if (fromEdge) 16.dp else textStart, end = 16.dp, top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShowcasePrimaryButton(slide.primary, colors, enabled = !busy, Modifier.weight(1f, fill = false))
                slide.secondary?.let { ShowcaseIconButton(it, colors, enabled = !busy) }
                slide.favorite?.let { ShowcaseHeart(it, colors) }
                if (busy) PageLoadingIndicator(Modifier.size(32.dp), color = colors.onBand)
            }
        }
    }
}

@Composable
private fun ShowcaseText(slide: ShowcaseSlide, colors: ShowcaseColors, onPillHeight: (Dp) -> Unit) {
    val density = LocalDensity.current
    Column {
        Text(
            slide.title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = colors.onBand,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        slide.subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBand.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        ShowcaseFactsPill(slide.facts.filter { it.text.isNotBlank() }, colors.onBand, Modifier.onSizeChanged { onPillHeight(with(density) { it.height.toDp() }) })
    }
}
