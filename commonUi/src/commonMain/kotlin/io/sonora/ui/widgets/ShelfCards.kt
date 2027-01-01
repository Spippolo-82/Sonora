package io.sonora.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MediaCard
import io.sonora.core.design.MediaCardRound
import io.sonora.core.design.MediaCardSquare
import io.sonora.core.design.ShelfAction
import io.sonora.core.design.ShelfHeader
import io.ymusic.ui.ArtImage
import io.ymusic.ui.ItemActions
import io.ymusic.ui.LocalShelfLayout
import io.ymusic.ui.ThumbPlaceholder
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.itemPress
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.server_see_all
import org.jetbrains.compose.resources.stringResource

/** A Home shelf's [ShelfHeader], its round button opening the whole list when there is one. */
@Composable
internal fun HomeShelfHeader(title: String, onSeeAll: (() -> Unit)?) = HomeShelfHeader(title, null, onSeeAll)

/** As above, led by the [logo] of the service that fills the shelf. */
@Composable
internal fun HomeShelfHeader(title: String, logo: ImageVector?, onSeeAll: (() -> Unit)?) {
    val label = stringResource(Res.string.server_see_all)
    ShelfHeader(
        title,
        leading = logo?.let { { Icon(it, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) } },
        action = onSeeAll?.let { ShelfAction(Symbols.Default.ChevronRight, label, it) },
    )
}

/** A [MediaCard] over one cover url, at the Home's card size; [overlay] marks the cover, a long press opens [menu]. */
@Composable
internal fun ArtShelfCard(
    art: String?,
    title: String,
    subtitle: String?,
    placeholder: ImageVector,
    round: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    menu: ItemActions? = null,
    onClick: () -> Unit,
) {
    val scale = LocalShelfLayout.current.scale
    MediaCard(
        title = title,
        width = (if (round) MediaCardRound else MediaCardSquare) * scale,
        modifier = Modifier.itemPress(onClick, menu),
        subtitle = subtitle,
        round = round,
        overlay = overlay,
    ) { shape -> ArtImage(art, shape) { ThumbPlaceholder(placeholder, 40.dp) } }
}

/** The card that makes something new on a shelf: a dashed tile, so it never passes for an item without a cover. */
@Composable
internal fun NewShelfCard(icon: ImageVector, label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dash = scheme.outline
    MediaCard(title = label, width = MediaCardSquare * LocalShelfLayout.current.scale, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val radius = CornerRadius(16.dp.toPx())
                drawRoundRect(scheme.surfaceContainerHigh, cornerRadius = radius)
                drawRoundRect(
                    dash,
                    cornerRadius = radius,
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(40.dp), tint = scheme.onSurfaceVariant) }
    }
}

/** A short label in a cover's bottom end corner, such as a playlist's song count. */
@Composable
internal fun BoxScope.CoverLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
            .drawBehind { drawRoundRect(Color.Black.copy(alpha = 0.6f), cornerRadius = CornerRadius(6.dp.toPx())) }
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/**
 * What a shelf says in place of its cards: [icon], two lines and, with [action], a button doing [onClick]; the whole row
 * does it too. With a [second] action as well, both buttons go under the lines, [second] first.
 */
@Composable
internal fun ShelfNotice(
    icon: ImageVector,
    title: String,
    detail: String,
    action: String? = null,
    onClick: (() -> Unit)? = null,
    second: Pair<String, () -> Unit>? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val inline = second == null && action != null && onClick != null
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null && second == null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(start = 16.dp, end = if (inline) 8.dp else 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = scheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            if (second != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = second.second) { Text(second.first) }
                    if (action != null && onClick != null) TextButton(onClick = onClick) { Text(action) }
                }
            }
        }
        if (inline) TextButton(onClick = onClick) { Text(action) }
    }
}
