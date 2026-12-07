package io.ymusic.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.player.formatProgressClock
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppTextField
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.lyrics_artist
import io.ymusic.ui.resources.lyrics_automatic
import io.ymusic.ui.resources.lyrics_earlier
import io.ymusic.ui.resources.lyrics_error
import io.ymusic.ui.resources.lyrics_later
import io.ymusic.ui.resources.lyrics_none_found
import io.ymusic.ui.resources.lyrics_other
import io.ymusic.ui.resources.lyrics_reset
import io.ymusic.ui.resources.lyrics_search
import io.ymusic.ui.resources.lyrics_song
import io.ymusic.ui.resources.lyrics_source_file
import io.ymusic.ui.resources.lyrics_synced
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource

/** A lyrics source as the user reads it. */
@Composable
internal fun sourceName(source: String): String =
    if (source == LyricsRepository.EMBEDDED_LABEL) stringResource(Res.string.lyrics_source_file) else source

/** Moves synced lyrics in half-second steps: earlier when they come late, later when they come early. */
@Composable
internal fun TimingRow(offsetMs: Long, onChange: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onChange(offsetMs - TIMING_STEP_MS) }) { Text(stringResource(Res.string.lyrics_earlier)) }
        Text(
            formatOffset(offsetMs),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        FilledTonalButton(onClick = { onChange(offsetMs + TIMING_STEP_MS) }) { Text(stringResource(Res.string.lyrics_later)) }
        TextButton(onClick = { onChange(0L) }, enabled = offsetMs != 0L) { Text(stringResource(Res.string.lyrics_reset)) }
    }
}

private fun formatOffset(ms: Long): String {
    val sign = if (ms > 0) "+" else if (ms < 0) "−" else ""
    return "$sign${kotlin.math.abs(ms)} ms"
}

private const val TIMING_STEP_MS = 500L

private sealed interface Candidates {
    data object Loading : Candidates
    data object Failed : Candidates
    data class Done(val list: List<LyricsCandidate>) : Candidates
}

/** Lyrics to show instead of the ones found: the song file's and server's own, and LRCLIB's for a search. */
@Composable
internal fun LyricsPicker(repository: LyricsRepository, query: LyricsQuery, onDismiss: () -> Unit, onPick: (String?) -> Unit) {
    var title by remember { mutableStateOf(query.title) }
    var artist by remember { mutableStateOf(query.artist.orEmpty()) }
    var searches by remember { mutableStateOf(0) }
    var candidates by remember { mutableStateOf<Candidates>(Candidates.Loading) }
    LaunchedEffect(searches) {
        candidates = Candidates.Loading
        candidates = try {
            Candidates.Done(repository.candidates(query, title.trim(), artist.trim()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Candidates.Failed
        }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.lyrics_other)) },
        confirmButton = { TextButton(onClick = { onPick(null) }) { Text(stringResource(Res.string.lyrics_automatic)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(title, { title = it }, stringResource(Res.string.lyrics_song), Modifier.fillMaxWidth())
                AppTextField(artist, { artist = it }, stringResource(Res.string.lyrics_artist), Modifier.fillMaxWidth())
                TextButton(onClick = { searches++ }, enabled = title.isNotBlank() && artist.isNotBlank()) {
                    Icon(Symbols.Default.Search, null)
                    Text(stringResource(Res.string.lyrics_search), Modifier.padding(start = 8.dp))
                }
                Box(Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 360.dp), contentAlignment = Alignment.Center) {
                    when (val c = candidates) {
                        Candidates.Loading -> PageLoadingIndicator()
                        Candidates.Failed -> Text(stringResource(Res.string.lyrics_error), style = MaterialTheme.typography.bodyMedium)
                        is Candidates.Done -> if (c.list.isEmpty()) {
                            Text(stringResource(Res.string.lyrics_none_found), style = MaterialTheme.typography.bodyMedium)
                        } else {
                            LazyColumn(Modifier.fillMaxWidth()) {
                                items(c.list, key = { it.pick }) { candidate -> CandidateRow(candidate) { onPick(candidate.pick) } }
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun CandidateRow(candidate: LyricsCandidate, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(candidate.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val line = listOfNotNull(
                candidate.artist,
                candidate.album,
                candidate.durationMs?.let { formatProgressClock(it) },
                sourceName(candidate.source),
            ).joinToString(" · ")
            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (candidate.synced) {
            Text(
                stringResource(Res.string.lyrics_synced),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.padding(start = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}
