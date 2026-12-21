package io.sonora.feature.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.SonoraTheme
import io.sonora.core.model.LyricLine
import io.sonora.core.model.LyricWord
import io.sonora.core.model.Lyrics
import io.sonora.core.spi.PlaybackControl
import kotlinx.coroutines.delay
import kotlin.time.TimeSource

@Composable
internal fun LyricsLines(control: PlaybackControl, lyrics: Lyrics, karaoke: Boolean, translation: LyricsTranslation?) {
    val position by rememberSmoothPosition(control, smooth = karaoke && lyrics.synced)
    val listState = rememberLazyListState()
    val active by remember(lyrics) { derivedStateOf { lyrics.lineAt(position) } }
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
        contentPadding = PaddingValues(horizontal = SonoraTheme.spacing.xl, vertical = SonoraTheme.spacing.l),
        verticalArrangement = Arrangement.spacedBy(if (lyrics.synced) 10.dp else 2.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val time = line.timeMs
            val past = lyrics.synced && index < active
            val style = TextStyle(
                fontSize = if (lyrics.synced) 20.sp else 16.sp,
                lineHeight = if (lyrics.synced) 26.sp else 23.sp,
                fontWeight = if (index == active) FontWeight.Bold else FontWeight.Medium,
                color = when {
                    !lyrics.synced -> SonoraTheme.colors.ink
                    index == active -> SonoraTheme.colors.inkStrong
                    past -> SonoraTheme.colors.inkSecondary
                    else -> SonoraTheme.colors.inkFaint
                },
            )
            Column(
                Modifier.fillMaxWidth().then(
                    if (time != null) {
                        Modifier.clickable {
                            userScrolled = false
                            control.seekTo(time)
                        }
                    } else {
                        Modifier
                    },
                ),
            ) {
                if (karaoke && index == active && line.text.isNotEmpty()) {
                    Text(karaokeText(line, lyrics.endOf(index), position, SonoraTheme.colors.accent), style = style.copy(color = SonoraTheme.colors.inkFaint))
                } else {
                    Text(line.text.ifEmpty { "♪" }, style = style)
                }
                translation?.lines?.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { translated ->
                    Text(
                        translated,
                        style = TextStyle(
                            fontSize = if (lyrics.synced) 15.sp else 14.sp,
                            lineHeight = 20.sp,
                            color = if (index == active) SonoraTheme.colors.inkSecondary else SonoraTheme.colors.inkFaint,
                        ),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

/**
 * The line with what has been sung so far in the accent color, character by character within the current word.
 * Lines without word timings spread their duration over their characters.
 */
private fun karaokeText(line: LyricLine, lineEnd: Long?, position: Long, sungColor: Color): AnnotatedString {
    val start = line.timeMs ?: 0L
    val words = line.words ?: listOf(LyricWord(start, line.text))
    val end = lineEnd ?: (start + line.text.length * ESTIMATED_CHAR_MS)
    return buildAnnotatedString {
        words.forEachIndexed { i, word ->
            val wordEnd = (words.getOrNull(i + 1)?.startMs ?: end).coerceAtLeast(word.startMs + 1)
            val fraction = ((position - word.startMs).toFloat() / (wordEnd - word.startMs)).coerceIn(0f, 1f)
            val sung = (word.text.length * fraction).toInt()
            withStyle(SpanStyle(color = sungColor)) { append(word.text.substring(0, sung)) }
            append(word.text.substring(sung))
        }
    }
}

/**
 * The playhead, advanced every frame between the player's progress updates while [smooth]. An update a little
 * behind what is shown holds the playhead until the player catches up, so the sung color never steps back.
 */
@Composable
private fun rememberSmoothPosition(control: PlaybackControl, smooth: Boolean): State<Long> {
    val head by control.head.collectAsStateWithLifecycle()
    val position = remember { mutableLongStateOf(head.positionMs) }
    LaunchedEffect(head.positionMs, head.playing, smooth, head.speed) {
        val base = head.positionMs
        if (!smooth || !head.playing) {
            position.longValue = base
            return@LaunchedEffect
        }
        val held = position.longValue.takeIf { it - base in 1..MAX_HOLD_MS } ?: base
        position.longValue = held
        val mark = TimeSource.Monotonic.markNow()
        while (true) {
            withFrameMillis { }
            position.longValue = maxOf(held, base + (mark.elapsedNow().inWholeMilliseconds * head.speed).toLong())
        }
    }
    return position
}

private const val ESTIMATED_CHAR_MS = 80L
private const val MAX_HOLD_MS = 400L
private const val RESUME_FOLLOW_MS = 4_000L
