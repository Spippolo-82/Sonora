package io.sonora.core.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What leads a [MediaRow]: a cover (square, round or 16:9) or a track number, in the same width. */
@Immutable
sealed interface MediaRowLead {
    @Immutable
    data class Art(
        val wide: Boolean = false,
        val round: Boolean = false,
        /** Drawn over the art and not cut to its shape, such as a favorite's heart. */
        val marks: (@Composable BoxScope.() -> Unit)? = null,
        val content: @Composable BoxScope.(Shape) -> Unit,
    ) : MediaRowLead

    @Immutable
    data class Number(val value: Int) : MediaRowLead
}

/** A small icon after the subtitle, or before it when [leading], such as "downloaded"; [label] is read out. */
@Immutable
data class MediaRowBadge(val icon: ImageVector, val label: String, val leading: Boolean = false, val tint: Color = Color.Unspecified)

/** The green of what is kept on the device. */
val KeptColor: Color @Composable get() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF8CCB8C) else Color(0xFF3D7A3D)

val MediaRowArtSize = 52.dp
val MediaRowArtShape = RoundedCornerShape(12.dp)
val MediaRowDurationWidth = 72.dp
val MediaRowPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)

/**
 * The one row for a song, video, episode, album or artist in a list, for every source and feature: the [lead], the
 * title (in the accent while [playing]), a subtitle line after the [sourceIcon] and before the [badge] (after it when [MediaRowBadge.leading]), an optional
 * [progress] bar, then the [marks] (a numbered row's heart and stars, which have no cover to sit on), the [duration] and [trailing] (a menu, a check, a button). The caller's [modifier] carries the
 * gestures; the row draws the content only. [contentModifier] goes on the lead, the texts and the duration, such as
 * semantics that a row reading itself out as one label clears. With [columns], for a wide window, the subtitle gives
 * way to one cell each after the title, the [sourceIcon] in the first, under a [MediaRowHeader].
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
    columns: List<String?> = emptyList(),
    contentPadding: PaddingValues = MediaRowPadding,
    contentModifier: Modifier = Modifier,
    sourceIconTint: Color = Color.Unspecified,
    marks: (@Composable () -> Unit)? = null,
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
                Box(contentModifier.then(size)) {
                    Box(Modifier.matchParentSize().clip(shape).alpha(if (dimmed) DIMMED_ALPHA else 1f), contentAlignment = Alignment.Center) { lead.content(this, shape) }
                    lead.marks?.invoke(this)
                }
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
        Column(contentModifier.weight(if (columns.isEmpty()) 1f else MEDIA_ROW_TITLE_WEIGHT).alpha(if (dimmed) DIMMED_ALPHA else 1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (playing) scheme.primary else scheme.onSurface,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (columns.isEmpty() && (!subtitle.isNullOrEmpty() || sourceIcon != null || badge != null)) {
                Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    sourceIcon?.let { Icon(it, null, Modifier.size(14.dp), tint = sourceIconTint.takeOrElse { scheme.onSurfaceVariant }) }
                    val mark = @Composable { badge?.let { Icon(it.icon, it.label, Modifier.size(14.dp), tint = it.tint.takeOrElse { scheme.primary }) } }
                    if (badge?.leading == true) mark()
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
                    if (badge?.leading != true) mark()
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
        columns.forEachIndexed { index, text ->
            Row(
                contentModifier.weight(MEDIA_ROW_COLUMN_WEIGHT).alpha(if (dimmed) DIMMED_ALPHA else 1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (index == 0) sourceIcon?.let { Icon(it, null, Modifier.size(14.dp), tint = sourceIconTint.takeOrElse { scheme.onSurfaceVariant }) }
                Text(text.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        marks?.invoke()
        duration?.let {
            val cell = if (columns.isEmpty()) contentModifier else contentModifier.width(MediaRowDurationWidth)
            Text(it, cell, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.End)
        }
        trailing()
    }
}

/** The names over a list of [MediaRow]s with columns, cell for cell; [trailing] is the width the rows' own trailing takes. */
@Composable
fun MediaRowHeader(title: String, columns: List<String>, duration: String?, trailing: Dp, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(MediaRowPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(MediaRowArtSize))
            val cell: @Composable (String, Modifier, TextAlign) -> Unit = { text, cellModifier, align ->
                Text(text, cellModifier, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
            }
            cell(title, Modifier.weight(MEDIA_ROW_TITLE_WEIGHT), TextAlign.Start)
            columns.forEach { cell(it, Modifier.weight(MEDIA_ROW_COLUMN_WEIGHT), TextAlign.Start) }
            duration?.let { cell(it, Modifier.width(MediaRowDurationWidth), TextAlign.End) }
            Spacer(Modifier.width(trailing))
        }
        HorizontalDivider(color = scheme.outlineVariant)
    }
}

private const val MEDIA_ROW_TITLE_WEIGHT = 3f
private const val MEDIA_ROW_COLUMN_WEIGHT = 2f

private const val DIMMED_ALPHA = 0.5f
