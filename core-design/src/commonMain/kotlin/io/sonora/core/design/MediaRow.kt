package io.sonora.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** What leads a [MediaRow]: a cover (square, round or 16:9) or a track number, in the same width. */
@Immutable
sealed interface MediaRowLead {
    @Immutable
    data class Art(val wide: Boolean = false, val round: Boolean = false, val content: @Composable BoxScope.(Shape) -> Unit) : MediaRowLead

    @Immutable
    data class Number(val value: Int) : MediaRowLead
}

/** A small icon after the subtitle, such as "downloaded"; [label] is read out. */
@Immutable
data class MediaRowBadge(val icon: ImageVector, val label: String)

val MediaRowArtSize = 52.dp
val MediaRowArtShape = RoundedCornerShape(12.dp)
val MediaRowPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)

/**
 * The one row for a song, video, episode, album or artist in a list, for every source and feature: the [lead], the
 * title (in the accent while [playing]), a subtitle line after the [sourceIcon] and before the [badge], an optional
 * [progress] bar, then the [duration] and [trailing] (a menu, a check, a button). The caller's [modifier] carries the
 * gestures; the row draws the content only. [contentModifier] goes on the lead, the texts and the duration, such as
 * semantics that a row reading itself out as one label clears.
 */
@Composable
fun MediaRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    lead: MediaRowLead? = null,
    sourceIcon: ImageVector? = null,
    badge: MediaRowBadge? = null,
    playing: Boolean = false,
    dimmed: Boolean = false,
    progress: Float? = null,
    duration: String? = null,
    titleLines: Int = 1,
    contentPadding: PaddingValues = MediaRowPadding,
    contentModifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (lead) {
            is MediaRowLead.Art -> {
                val shape = if (lead.round) CircleShape else MediaRowArtShape
                val size = if (lead.wide) Modifier.size(MediaRowArtSize * 16 / 9, MediaRowArtSize) else Modifier.size(MediaRowArtSize)
                Box(contentModifier.then(size).clip(shape).alpha(if (dimmed) DIMMED_ALPHA else 1f), contentAlignment = Alignment.Center) { lead.content(this, shape) }
            }
            is MediaRowLead.Number -> Text(
                lead.value.toString(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (playing) scheme.primary else scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = contentModifier.width(MediaRowArtSize),
            )
            null -> {}
        }
        Column(contentModifier.weight(1f).alpha(if (dimmed) DIMMED_ALPHA else 1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (playing) scheme.primary else scheme.onSurface,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrEmpty() || sourceIcon != null || badge != null) {
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    sourceIcon?.let { Icon(it, null, Modifier.size(14.dp), tint = scheme.onSurfaceVariant) }
                    if (!subtitle.isNullOrEmpty()) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                    badge?.let { Icon(it.icon, it.label, Modifier.size(14.dp), tint = scheme.primary) }
                }
            }
            progress?.let {
                LinearProgressIndicator(
                    progress = { it.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = scheme.primary,
                    trackColor = scheme.outlineVariant,
                    drawStopIndicator = {},
                )
            }
        }
        duration?.let { Text(it, contentModifier, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
        trailing()
    }
}

private const val DIMMED_ALPHA = 0.5f
