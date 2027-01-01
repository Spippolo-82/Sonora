package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.sonora.core.design.ShowcaseFact
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import org.jetbrains.compose.resources.stringResource

private val HeroCover = 196.dp

/** One of the actions beside a page's Play button, drawn as a round icon button: download, share. */
internal class DetailChip(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The head of an album, playlist or artist page, the same for every source and drawn like the home's showcase: a wash
 * in the colors of the cover at [art], the cover beside the title, a subtitle that opens [onSubtitle] when given and
 * the pill of [facts]; under them Play, Shuffle, the heart and the stars where the page keeps them, then [chips] at
 * the end of the row, then [extras]. A page whose main action is not Play gives it as [wide], filling the rest of the
 * row after its heart and stars. A free-text [meta] shows in the pill when there are no [facts].
 */
@Composable
internal fun DetailHero(
    title: String,
    cover: @Composable BoxScope.(Shape) -> Unit,
    subtitle: String? = null,
    onSubtitle: (() -> Unit)? = null,
    meta: String? = null,
    facts: List<ShowcaseFact> = emptyList(),
    art: String? = null,
    round: Boolean = false,
    coverSize: Dp = HeroCover,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    liked: Boolean? = null,
    onLike: () -> Unit = {},
    rating: Int? = null,
    onRate: (Int) -> Unit = {},
    chips: List<DetailChip> = emptyList(),
    wide: (@Composable (Modifier) -> Unit)? = null,
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = if (round) CircleShape else ShowcaseCoverShape
    val colors = showcaseColors(rememberShowcaseSeed(art))
    val pill = facts.ifEmpty { metaFacts(meta) }
    TintChrome(colors.band)
    Column(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(
                0f to colors.band,
                0.55f to colors.band.copy(alpha = 0.6f),
                1f to colors.band.copy(alpha = 0f),
            ),
        ),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val size = ((maxWidth - 32.dp) * 0.3f).coerceIn(112.dp, coverSize.coerceAtMost(HeroCover))
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(size).shadow(14.dp, shape).clip(shape), contentAlignment = Alignment.Center) { cover(shape) }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.onBand,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onBand.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp).clip(MaterialTheme.shapes.small)
                                .then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier)
                                .padding(vertical = 2.dp),
                        )
                    }
                    ShowcaseFactsPill(pill, colors.onBand)
                }
            }
        }
        if (onPlay != null || onShuffle != null || liked != null || rating != null || chips.isNotEmpty() || wide != null) {
            DetailActionRow(colors, onPlay, onShuffle, liked, onLike, rating, onRate, chips, wide)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, content = extras)
    }
}

/** A source's own subtitle line, split at its separators into the segments of the pill. */
private fun metaFacts(meta: String?): List<ShowcaseFact> =
    meta?.split(" · ", " • ")?.map(String::trim)?.filter(String::isNotEmpty)?.map(::ShowcaseFact).orEmpty()

/** Play, then Shuffle, the heart and the stars as round tonal buttons, the [chips] at the far end; a null action shows dimmed. */
@Composable
private fun DetailActionRow(
    colors: ShowcaseColors,
    onPlay: (() -> Unit)?,
    onShuffle: (() -> Unit)?,
    liked: Boolean?,
    onLike: () -> Unit,
    rating: Int?,
    onRate: (Int) -> Unit,
    chips: List<DetailChip>,
    wide: (@Composable (Modifier) -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f, fill = wide != null), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onPlay != null || onShuffle != null) {
                ShowcasePrimaryButton(
                    ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.nd_play_all), onClick = { onPlay?.invoke() }),
                    colors,
                    enabled = onPlay != null,
                    Modifier.weight(1f, fill = false).alpha(if (onPlay != null) 1f else DISABLED_ALPHA),
                )
                Box(Modifier.alpha(if (onShuffle != null) 1f else DISABLED_ALPHA)) {
                    ShowcaseIconButton(
                        ShowcaseAction(Symbols.Default.Shuffle, stringResource(Res.string.nd_shuffle), onClick = { onShuffle?.invoke() }),
                        colors,
                        enabled = onShuffle != null,
                    )
                }
            }
            liked?.let { ShowcaseHeart(ShowcaseFavorite(it, onLike), colors) }
            rating?.let {
                Box(Modifier.height(48.dp).clip(CircleShape).background(colors.onBand.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                    HoldRatingStar(it, onRate, Modifier.padding(horizontal = 4.dp), hitSize = 48.dp, offTint = colors.onBand)
                }
            }
            wide?.invoke(Modifier.weight(1f, fill = false).widthIn(max = WideActionMax).fillMaxWidth().heightIn(min = 48.dp))
        }
        if (chips.isNotEmpty()) {
            Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                chips.forEach { chip -> ShowcaseIconButton(ShowcaseAction(chip.icon, chip.label, chip.onClick), colors, enabled = true) }
            }
        }
    }
}

private val WideActionMax = 320.dp
private const val DISABLED_ALPHA = 0.38f
