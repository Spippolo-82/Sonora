package io.ymusic.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.artistText
import io.ymusic.ui.percentEncode
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lyrics_error
import io.ymusic.ui.resources.lyrics_not_found
import io.ymusic.ui.resources.lyrics_source
import io.ymusic.ui.resources.lyrics_title
import io.ymusic.ui.resources.menu_search_lyrics
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private sealed interface LyricsState {
    data object Loading : LyricsState
    data class Done(val result: LyricsResult) : LyricsState
}

/** The current song's lyrics; synced ones follow playback, and a tap on a line seeks there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(coordinator: PlaybackCoordinator, onDismiss: () -> Unit) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val status by player.status.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val repository = remember(coordinator) { LyricsRepository(coordinator.graph.settings) }
    val fallbackArtist = artistText(current, status)
    val query = remember(current, fallbackArtist) { current?.let { repository.query(it, fallbackArtist) } }
    val state by produceState<LyricsState>(LyricsState.Loading, query) {
        value = LyricsState.Loading
        value = LyricsState.Done(query?.let { repository.find(it) } ?: LyricsResult(null, emptyList()))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.85f).navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24)) {
                Text(
                    stringResource(Res.string.lyrics_title),
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DesignColors.InkStrong),
                )
                if (query != null) {
                    Text(
                        listOfNotNull(query.title, query.artist).joinToString(" · "),
                        style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary),
                        maxLines = 1,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (val s = state) {
                    LyricsState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = DesignColors.Accent)
                    is LyricsState.Done -> {
                        val lyrics = s.result.lyrics
                        if (lyrics != null) {
                            LyricsLines(coordinator, lyrics)
                        } else {
                            NoLyrics(query, failed = s.result.failures.isNotEmpty())
                        }
                    }
                }
            }
            (state as? LyricsState.Done)?.result?.lyrics?.let { lyrics ->
                Text(
                    stringResource(Res.string.lyrics_source, lyrics.source.label),
                    style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                    modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space8),
                )
            }
        }
    }
}

@Composable
private fun LyricsLines(coordinator: PlaybackCoordinator, lyrics: Lyrics) {
    val player = coordinator.player
    val progress by player.progress.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val active by remember(lyrics) { derivedStateOf { lyrics.lineAt(progress.positionMs) } }
    var userScrolled by remember(lyrics) { mutableStateOf(false) }
    var following by remember(lyrics) { mutableStateOf(false) }
    val scrolling = listState.isScrollInProgress
    LaunchedEffect(scrolling) {
        if (scrolling && !following) userScrolled = true
        if (!scrolling && userScrolled) {
            delay(RESUME_FOLLOW_MS)
            userScrolled = false
        }
    }
    LaunchedEffect(active, userScrolled) {
        if (active < 0 || userScrolled || !lyrics.synced) return@LaunchedEffect
        following = true
        try {
            val viewport = listState.layoutInfo.viewportSize.height
            listState.animateScrollToItem(active, scrollOffset = -viewport / 3)
        } finally {
            following = false
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
        verticalArrangement = Arrangement.spacedBy(if (lyrics.synced) 10.dp else 2.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val time = line.timeMs
            val past = lyrics.synced && index < active
            Text(
                line.text.ifEmpty { "♪" },
                style = TextStyle(
                    fontSize = if (lyrics.synced) 20.sp else 16.sp,
                    lineHeight = if (lyrics.synced) 26.sp else 23.sp,
                    fontWeight = if (index == active) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        !lyrics.synced -> DesignColors.Ink
                        index == active -> DesignColors.InkStrong
                        past -> DesignColors.InkSecondary
                        else -> DesignColors.InkFaint
                    },
                ),
                modifier = Modifier.fillMaxWidth().then(
                    if (time != null) {
                        Modifier.clickable {
                            userScrolled = false
                            player.seekTo(time)
                        }
                    } else {
                        Modifier
                    },
                ),
            )
        }
    }
}

private const val RESUME_FOLLOW_MS = 4_000L

@Composable
private fun BoxScope.NoLyrics(query: LyricsQuery?, failed: Boolean) {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.align(Alignment.Center).padding(DesignSpacing.Space24),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        Text(
            stringResource(if (failed) Res.string.lyrics_error else Res.string.lyrics_not_found),
            style = TextStyle(fontSize = 15.sp, color = DesignColors.InkSecondary),
            textAlign = TextAlign.Center,
        )
        if (query != null) {
            TextButton(onClick = { uriHandler.openUri(webSearchUrl(query)) }) {
                Text(stringResource(Res.string.menu_search_lyrics), color = DesignColors.Accent)
            }
        }
    }
}

private fun webSearchUrl(query: LyricsQuery): String {
    val text = listOfNotNull(query.artist, query.title, "lyrics").joinToString(" ")
    return "https://www.google.com/search?q=${percentEncode(text)}"
}
