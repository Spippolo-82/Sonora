package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import io.ymusic.ui.server.RatingGold
import org.jetbrains.compose.resources.stringResource

internal val DetailCoverSize = 220.dp

private val HeroCover = 124.dp
private val ActionHeight = 56.dp

/** One of the actions under a page's head, as a chip: download, add to a playlist, share. */
internal class DetailChip(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * The head of an album, playlist or artist page, the same for every source: a dark card with the cover and the title,
 * a subtitle that opens [onSubtitle] when given and a meta line; under it Play, Shuffle, the heart and the stars where
 * the page keeps them, then [chips] and [extras].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailHero(
    title: String,
    cover: @Composable BoxScope.(Shape) -> Unit,
    subtitle: String? = null,
    onSubtitle: (() -> Unit)? = null,
    meta: String? = null,
    round: Boolean = false,
    coverSize: Dp = HeroCover,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    liked: Boolean? = null,
    onLike: () -> Unit = {},
    rating: Int? = null,
    onRate: (Int) -> Unit = {},
    chips: List<DetailChip> = emptyList(),
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = if (round) CircleShape else RoundedCornerShape(20.dp)
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val band = if (dark) scheme.primaryContainer else scheme.onPrimaryContainer
    val onBand = if (dark) scheme.onPrimaryContainer else scheme.primaryContainer
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(28.dp)).background(band).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(Modifier.size(coverSize.coerceAtMost(HeroCover)).shadow(12.dp, shape).clip(shape), contentAlignment = Alignment.Center) { cover(shape) }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    fontWeight = FontWeight.Bold,
                    color = onBand,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = onBand.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp).clip(RoundedCornerShape(10.dp))
                            .then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier)
                            .padding(vertical = 2.dp),
                    )
                }
                if (meta != null) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = onBand.copy(alpha = 0.7f), modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        if (onPlay != null || onShuffle != null || liked != null || rating != null) {
            DetailActionRow(onPlay, onShuffle, liked, onLike, rating, onRate)
        }
        if (chips.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                chips.forEach { chip -> AppChip(chip.label, selected = false, icon = chip.icon, onClick = chip.onClick) }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, content = extras)
    }
}

/** Play across the page, then Shuffle, the heart and the stars as square tonal buttons; a null action shows disabled. */
@Composable
private fun DetailActionRow(onPlay: (() -> Unit)?, onShuffle: (() -> Unit)?, liked: Boolean?, onLike: () -> Unit, rating: Int?, onRate: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val playInteraction = remember { MutableInteractionSource() }
        Button(
            onClick = { onPlay?.invoke() },
            enabled = onPlay != null,
            interactionSource = playInteraction,
            shape = expressivePressShape(playInteraction, rest = ActionHeight / 2, pressed = 14.dp),
            modifier = Modifier.weight(1f).height(ActionHeight),
        ) {
            Icon(Symbols.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val shuffleInteraction = remember { MutableInteractionSource() }
        FilledTonalIconButton(
            onClick = { onShuffle?.invoke() },
            enabled = onShuffle != null,
            interactionSource = shuffleInteraction,
            shape = expressivePressShape(shuffleInteraction, rest = 18.dp, pressed = 12.dp),
            modifier = Modifier.size(ActionHeight),
        ) {
            Icon(Symbols.Default.Shuffle, stringResource(Res.string.nd_shuffle))
        }
        liked?.let {
            Box(
                Modifier.size(ActionHeight).clip(RoundedCornerShape(18.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedHeart(it, onLike, hitSize = ActionHeight, offTint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        rating?.let {
            Box(
                Modifier.height(ActionHeight).clip(RoundedCornerShape(18.dp)).background(RatingGold.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                HoldRatingStar(it, onRate, Modifier.padding(horizontal = 4.dp), hitSize = ActionHeight, offTint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
    }
}
