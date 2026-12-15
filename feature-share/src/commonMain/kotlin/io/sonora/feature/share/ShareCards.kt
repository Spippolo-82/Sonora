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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LocalSonoraWidgets

/** The card's ground: a gradient from the cover's own color, the theme's accent, or plain dark. */
internal enum class CardColors { Dynamic, Theme, Static }

private val CARD_SHAPE = RoundedCornerShape(32.dp)
private val STATIC_GROUND = Color(0xFF161616)

/** The card as the picture shares it, drawn into [layer] as well as on screen. */
@Composable
internal fun ShareCardFrame(
    subject: ShareSubject,
    colors: CardColors,
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.(ink: Color) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val seed = LocalSonoraWidgets.current.rememberArtworkColor(subject.artworkUrl)
    val ground = when (colors) {
        CardColors.Dynamic -> {
            val tint = seed ?: scheme.primary
            Brush.linearGradient(
                listOf(lerp(STATIC_GROUND, tint, 0.12f), lerp(STATIC_GROUND, tint, 0.38f)),
                start = Offset.Zero,
                end = Offset.Infinite,
            )
        }
        CardColors.Theme -> SolidColor(scheme.primaryContainer)
        CardColors.Static -> SolidColor(STATIC_GROUND)
    }
    val ink = if (colors == CardColors.Theme) scheme.onPrimaryContainer else Color.White
    Column(
        modifier
            .drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            }
            .clip(CARD_SHAPE)
            .background(ground)
            .padding(24.dp),
    ) { content(ink) }
}

/** A song's, album's, artist's or playlist's card: its cover large, its name, who made it, and the app. */
@Composable
internal fun ColumnScope.EntityCardContent(subject: ShareSubject, ink: Color) {
    CardArtwork(subject, Modifier.fillMaxWidth().aspectRatio(1f))
    Spacer(Modifier.height(20.dp))
    Text(subject.title, color = ink, fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    subject.subtitle?.let {
        Spacer(Modifier.height(4.dp))
        Text(it, color = ink.copy(alpha = 0.8f), fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    CardFooter(ink)
}

/** A card of lyrics lines under the song's cover and name. */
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
    Spacer(Modifier.height(24.dp))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        lines.forEach { line ->
            Text(line, color = ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp)
        }
    }
    CardFooter(ink)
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
private fun CardFooter(ink: Color) {
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        LocalSonoraWidgets.current.AppMark(Modifier.size(24.dp))
        Spacer(Modifier.width(8.dp))
        Text(APP_NAME, color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

private const val APP_NAME = "Sonora"
