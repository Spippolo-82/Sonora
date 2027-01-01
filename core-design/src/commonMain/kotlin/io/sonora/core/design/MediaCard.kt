package io.sonora.core.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val MediaCardShape = RoundedCornerShape(16.dp)
val MediaCardSquare = 140.dp
val MediaCardWide = 220.dp
val MediaCardRound = 96.dp

/**
 * The one card for an album, playlist, video or artist on a shelf, for every source and feature: the cover at
 * [aspectRatio] (16:9 for a video) or [round] for an artist, [overlay] on it (a duration, a count), then a
 * two-line title and a subtitle, centered under a round cover. The caller's [modifier] carries the gestures;
 * a [trailing] menu sits beside the texts. A [width] left unspecified leaves it to the [modifier] (a card as wide as
 * the page). [contentModifier] goes on the cover and the texts, such as semantics a card reading itself out as one label clears.
 */
@Composable
fun MediaCard(
    title: String,
    width: Dp,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    aspectRatio: Float = 1f,
    round: Boolean = false,
    overlay: @Composable BoxScope.() -> Unit = {},
    contentModifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    art: @Composable BoxScope.(Shape) -> Unit,
) {
    val shape = if (round) CircleShape else MediaCardShape
    val align = if (round) TextAlign.Center else TextAlign.Start
    Column(modifier.width(width)) {
        Box(contentModifier.fillMaxWidth().aspectRatio(if (round) 1f else aspectRatio)) {
            Box(Modifier.matchParentSize().clip(shape)) {
                art(shape)
                if (!round) overlay()
            }
            // At the corners of a round cover, which its clip cuts.
            if (round) overlay()
        }
        if (trailing == null) {
            CardTexts(title, subtitle, align, contentModifier)
        } else {
            Row {
                Column(Modifier.weight(1f)) { CardTexts(title, subtitle, align, contentModifier) }
                trailing()
            }
        }
    }
}

@Composable
private fun CardTexts(title: String, subtitle: String?, align: TextAlign, modifier: Modifier) {
    Text(
        title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
        modifier = modifier.fillMaxWidth().padding(top = 6.dp),
    )
    if (!subtitle.isNullOrBlank()) {
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = align,
            modifier = modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}
