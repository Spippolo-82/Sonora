package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_play_all
import io.ymusic.ui.resources.nd_shuffle
import org.jetbrains.compose.resources.stringResource

internal val DetailCoverSize = 220.dp

/**
 * The head of an album, playlist or artist page, the same for every source: the cover large, the title, a subtitle
 * that opens [onSubtitle] when given, a meta line, then [extras] (stars, favorite, download) and Play and Shuffle.
 */
@Composable
internal fun DetailHero(
    title: String,
    cover: @Composable BoxScope.(Shape) -> Unit,
    subtitle: String? = null,
    onSubtitle: (() -> Unit)? = null,
    meta: String? = null,
    round: Boolean = false,
    coverSize: androidx.compose.ui.unit.Dp = DetailCoverSize,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    extras: @Composable ColumnScope.() -> Unit = {},
) {
    val shape = if (round) CircleShape else RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(coverSize).clip(shape), contentAlignment = Alignment.Center) { cover(shape) }
            Spacer(Modifier.height(16.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp).clip(RoundedCornerShape(10.dp))
                        .then(if (onSubtitle != null) Modifier.clickable(onClick = onSubtitle) else Modifier)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            if (meta != null) {
                Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
            extras()
        }
        if (onPlay != null || onShuffle != null) DetailPlayButtons(onPlay, onShuffle)
    }
}

/** Play and Shuffle side by side across the page; a button whose action is null shows disabled. */
@Composable
internal fun DetailPlayButtons(onPlay: (() -> Unit)?, onShuffle: (() -> Unit)?, modifier: Modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), trailing: @Composable () -> Unit = {}) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { onPlay?.invoke() }, enabled = onPlay != null, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.PlayArrow, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_play_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        OutlinedButton(onClick = { onShuffle?.invoke() }, enabled = onShuffle != null, modifier = Modifier.weight(1f)) {
            Icon(Symbols.Default.Shuffle, null)
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.nd_shuffle), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}
