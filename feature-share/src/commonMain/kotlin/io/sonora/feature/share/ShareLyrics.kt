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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.LyricsFeature
import io.sonora.core.spi.PlaybackControl
import io.sonora.feature.share.resources.Res
import io.sonora.feature.share.resources.share_lyrics_pick
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

/** The most lines a lyrics card holds. */
internal const val MAX_CARD_LINES = 6

private const val DEFAULT_CARD_LINES = 4

/** [track]'s lyrics with whether they are the playing ones, or null while loading, without lyrics or a lyrics feature. */
internal class ShareLyrics(val lyrics: Lyrics, val playing: Boolean)

@Composable
internal fun rememberShareLyrics(features: FeatureRegistry, track: CanonicalTrack?, log: Logger?): ShareLyrics? =
    produceState<ShareLyrics?>(null, features, track) {
        val feature = features.get<LyricsFeature>() ?: return@produceState
        if (track == null) return@produceState
        value = try {
            val playing = feature.nowPlayingLyrics().first()?.takeIf { it.first == track.uri }?.second
            playing?.let { ShareLyrics(it, playing = true) } ?: feature.lyricsOf(track)?.let { ShareLyrics(it, playing = false) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "share: lyrics of ${track.uri} failed", e)
            null
        }
    }.value

/** The sung line at the play head and those after it while the song plays; its first lines otherwise. */
internal fun defaultLyricsSelection(shared: ShareLyrics, features: FeatureRegistry): List<Int> {
    val lyrics = shared.lyrics
    val position = if (shared.playing) features.get<PlaybackControl>()?.head?.value?.positionMs ?: 0L else 0L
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
internal fun LyricsLinePicker(lyrics: Lyrics, selection: List<Int>, modifier: Modifier, onToggle: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (picked) scheme.secondaryContainer else Color.Transparent)
                    .clickable(role = Role.Checkbox) { onToggle(index) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}
