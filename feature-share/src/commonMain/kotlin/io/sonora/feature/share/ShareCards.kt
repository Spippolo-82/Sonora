package io.sonora.feature.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LocalSonoraWidgets

/** The card's ground: the cover blurred behind it, the theme's accent, or plain dark. */
internal enum class CardColors { Cover, Theme, Dark }

private val CARD_WIDTH = 320.dp
private val CARD_SHAPE = RoundedCornerShape(28.dp)
private val DARK_GROUND = Color(0xFF141414)

/** The card as the picture shares it, drawn into [layer] as well as on screen. */
@Composable
internal fun ShareCardFrame(
    subject: ShareSubject,
    colors: CardColors,
    layer: GraphicsLayer,
    content: @Composable ColumnScope.(ink: Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (colors == CardColors.Theme) scheme.onPrimaryContainer else Color.White
    Box(
        Modifier.width(CARD_WIDTH)
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
            .clip(CARD_SHAPE),
    ) {
        when (colors) {
            CardColors.Cover -> {
                LocalSonoraWidgets.current.Artwork(subject.artworkUrl, CARD_SHAPE, Modifier.matchParentSize().blur(48.dp)) {
                    Box(Modifier.matchParentSize().background(DARK_GROUND))
                }
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.45f)))
            }
            CardColors.Theme -> Box(Modifier.matchParentSize().background(scheme.primaryContainer))
            CardColors.Dark -> Box(Modifier.matchParentSize().background(DARK_GROUND))
        }
        Column(Modifier.padding(24.dp)) { content(ink) }
    }
}

/** A track's, album's, artist's or playlist's card: its cover large, its name, and what it is. */
@Composable
internal fun ColumnScope.EntityCardContent(subject: ShareSubject, ink: Color) {
    CardArtwork(subject, Modifier.fillMaxWidth().aspectRatio(1f))
    Spacer(Modifier.height(20.dp))
    Text(subject.title, color = ink, fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    subject.subtitle?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, color = ink.copy(alpha = 0.8f), fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    CardFooter(subject, ink)
}

/** A card of lyrics lines under the track's cover and name. */
@Composable
internal fun ColumnScope.LyricsCardContent(subject: ShareSubject, lines: List<String>, ink: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CardArtwork(subject, Modifier.size(56.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(subject.title, color = ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subject.subtitle?.let { Text(it, color = ink.copy(alpha = 0.8f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
    Spacer(Modifier.height(20.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        lines.forEach { line ->
            Text(line, color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
        }
    }
    CardFooter(subject, ink)
}

@Composable
private fun CardArtwork(subject: ShareSubject, modifier: Modifier) {
    val shape = if (subject.round) CircleShape else RoundedCornerShape(16.dp)
    LocalSonoraWidgets.current.Artwork(subject.artworkUrl, shape, modifier.clip(shape), ArtworkPlaceholder)
}

private val ArtworkPlaceholder: @Composable BoxScope.() -> Unit = {
    Box(Modifier.matchParentSize().background(Color.White.copy(alpha = 0.12f)))
}

@Composable
private fun CardFooter(subject: ShareSubject, ink: Color) {
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(subject.kind.uppercase(), color = ink.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
        Spacer(Modifier.weight(1f))
        Text(APP_NAME, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private const val APP_NAME = "Sonora"
