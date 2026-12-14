package io.sonora.feature.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.sonora.core.model.Lyrics
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.LyricsFeature
import io.sonora.core.spi.PlaybackControl
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_lyrics_pick
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource

/** The most lines a lyrics card holds. */
internal const val MAX_CARD_LINES = 6

private const val DEFAULT_CARD_LINES = 4

/** The lyrics of [uri] while it is the track that plays; null otherwise or while there are none. */
@Composable
internal fun rememberPlayingLyrics(features: FeatureRegistry, uri: MediaUri): Lyrics? {
    val flow = remember(features) { features.get<LyricsFeature>()?.nowPlayingLyrics() ?: flowOf(null) }
    val playing by flow.collectAsState(null)
    return playing?.takeIf { it.first == uri }?.second
}

/** The sung line at the play head and those after it, as many as [DEFAULT_CARD_LINES]; the first lines when unsynced. */
internal fun defaultLyricsSelection(lyrics: Lyrics, features: FeatureRegistry): List<Int> {
    val position = features.get<PlaybackControl>()?.head?.value?.positionMs ?: 0L
    val start = lyrics.lineAt(position).coerceAtLeast(0)
    return lyrics.lines.indices.drop(start).filter { lyrics.lines[it].text.isNotBlank() }.take(DEFAULT_CARD_LINES)
}

/** [selection] with [index] picked or unpicked, in lyrics order; a pick past [MAX_CARD_LINES] lines is ignored. */
internal fun toggleLine(selection: List<Int>, index: Int): List<Int> = when {
    index in selection -> selection - index
    selection.size >= MAX_CARD_LINES -> selection
    else -> (selection + index).sorted()
}

/** The lyrics' lines to tap onto the card, the picked ones lit. */
@Composable
internal fun LyricsLinePicker(lyrics: Lyrics, selection: List<Int>, onToggle: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(Res.string.share_lyrics_pick),
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        lyrics.lines.forEachIndexed { index, line ->
            if (line.text.isBlank()) return@forEachIndexed
            val picked = index in selection
            Text(
                line.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (picked) scheme.onSecondaryContainer else scheme.onSurface,
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (picked) scheme.secondaryContainer else Color.Transparent)
                    .clickable(role = Role.Checkbox) { onToggle(index) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
