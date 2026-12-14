package io.ymusic.ui.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.Lyrics
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.artistText

/** The synced lyric line at the playhead, fading from one line to the next; nothing for unsynced or missing lyrics. */
@Composable
internal fun CurrentLyricLine(coordinator: PlaybackCoordinator, modifier: Modifier = Modifier) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val status by player.status.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val repository = remember(coordinator) { LyricsRepository(coordinator.graph.settings, coordinator.graph.tagEditor) }
    val fallbackArtist = artistText(current, status)
    val query = remember(current, fallbackArtist) { current?.let { repository.query(it, fallbackArtist) } }
    val offsetMs = query?.let { q -> remember(q) { repository.offset(q) }.collectAsStateWithLifecycle().value.toLongOrNull() } ?: 0L
    val lyrics by produceState<Lyrics?>(null, query) {
        value = null
        value = query?.let { repository.find(it).lyrics }?.takeIf { it.synced }
    }
    val shifted = remember(lyrics, offsetMs) { lyrics?.shifted(offsetMs) } ?: return
    val index = shifted.lineAt(progress.positionMs)
    val line = shifted.lines.getOrNull(index)?.text?.takeIf { it.isNotBlank() }.orEmpty()
    AnimatedContent(line, modifier, transitionSpec = { fadeIn() togetherWith fadeOut() }) { text ->
        Text(
            text,
            style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
