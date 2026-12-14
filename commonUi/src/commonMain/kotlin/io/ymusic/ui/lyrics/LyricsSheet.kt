package io.ymusic.ui.lyrics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.model.LyricLine
import io.sonora.core.model.LyricWord
import io.sonora.core.model.Lyrics
import io.ymusic.player.PlaybackState
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.artistText
import io.ymusic.ui.percentEncode
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.lyrics_error
import io.ymusic.ui.resources.lyrics_karaoke
import io.ymusic.ui.resources.lyrics_not_found
import io.ymusic.ui.resources.lyrics_other
import io.ymusic.ui.resources.lyrics_source
import io.ymusic.ui.resources.lyrics_timing
import io.ymusic.ui.resources.lyrics_title
import io.ymusic.ui.resources.lyrics_translate
import io.ymusic.ui.resources.lyrics_translate_failed
import io.ymusic.ui.resources.lyrics_translate_same
import io.ymusic.ui.resources.lyrics_translating
import io.ymusic.ui.resources.menu_search_lyrics
import io.ymusic.ui.uiLanguageTag
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.time.TimeSource

private sealed interface LyricsState {
    data object Loading : LyricsState
    data class Done(val result: LyricsResult) : LyricsState
}

/** The current song's lyrics in a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsSheet(coordinator: PlaybackCoordinator, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        LyricsPane(coordinator, showTitle = true, Modifier.fillMaxWidth().fillMaxHeight(0.85f).navigationBarsPadding())
    }
}

/** The current song's lyrics; synced ones follow playback, and a tap on a line seeks there. */
@Composable
fun LyricsPane(coordinator: PlaybackCoordinator, showTitle: Boolean, modifier: Modifier = Modifier) {
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val status by player.status.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val repository = remember(coordinator) { LyricsRepository(coordinator.graph.settings, coordinator.graph.tagEditor) }
    var reloads by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    val translator = remember { LyricsTranslator() }
    val fallbackArtist = artistText(current, status)
    val query = remember(current, fallbackArtist) { current?.let { repository.query(it, fallbackArtist) } }
    val state by produceState<LyricsState>(LyricsState.Loading, query, reloads) {
        value = LyricsState.Loading
        value = LyricsState.Done(query?.let { repository.find(it) } ?: LyricsResult(null, emptyList()))
    }

    val settings = coordinator.graph.settings
    val scope = rememberCoroutineScope()
    val karaoke = settings.string(KARAOKE_KEY, "on").collectAsStateWithLifecycle().value == "on"
    val translate = settings.string(TRANSLATE_KEY, "off").collectAsStateWithLifecycle().value == "on"
    val offsetMs = query?.let { q -> remember(q) { repository.offset(q) }.collectAsStateWithLifecycle().value.toLongOrNull() } ?: 0L
    val lyricsShown = (state as? LyricsState.Done)?.result?.lyrics
    val language = remember(settings) { uiLanguageTag(settings) }
    val translation by produceState<TranslationState>(TranslationState.Off, lyricsShown, translate, language) {
        if (!translate || lyricsShown == null) {
            value = TranslationState.Off
            return@produceState
        }
        value = TranslationState.Loading
        value = try {
            TranslationState.Done(translator.translate(lyricsShown, language))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            coordinator.graph.logger?.fork("lyrics-translate")?.log(Logger.Level.WARN, "translating lyrics failed", e)
            TranslationState.Failed
        }
    }

    if (picking && query != null) {
        LyricsPicker(repository, query, onDismiss = { picking = false }) { pick ->
            picking = false
            scope.launch {
                repository.choose(query, pick)
                reloads++
            }
        }
    }
    Column(modifier) {
        Column(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24)) {
            if (showTitle) {
                Text(
                    stringResource(Res.string.lyrics_title),
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = DesignColors.InkStrong),
                )
            }
            if (query != null) {
                Text(
                    listOfNotNull(query.title, query.artist).joinToString(" · "),
                    style = TextStyle(fontSize = 13.sp, color = DesignColors.InkSecondary),
                    maxLines = 1,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            val shown = (state as? LyricsState.Done)?.result?.lyrics
            if (shown != null) {
                Row(Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (shown.synced) {
                        FilterChip(
                            selected = karaoke,
                            onClick = { scope.launch { settings.putString(KARAOKE_KEY, if (karaoke) "off" else "on") } },
                            label = { Text(stringResource(Res.string.lyrics_karaoke)) },
                        )
                    }
                    FilterChip(
                        selected = translate,
                        onClick = { scope.launch { settings.putString(TRANSLATE_KEY, if (translate) "off" else "on") } },
                        label = { Text(stringResource(Res.string.lyrics_translate)) },
                    )
                    if (shown.synced) {
                        FilterChip(
                            selected = timing || offsetMs != 0L,
                            onClick = { timing = !timing },
                            label = { Text(stringResource(Res.string.lyrics_timing)) },
                        )
                    }
                    AssistChip(onClick = { picking = true }, label = { Text(stringResource(Res.string.lyrics_other)) })
                }
                if (timing && shown.synced && query != null) {
                    TimingRow(offsetMs) { scope.launch { repository.setOffset(query, it) } }
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val s = state) {
                LyricsState.Loading -> PageLoadingIndicator(Modifier.align(Alignment.Center))
                is LyricsState.Done -> {
                    val lyrics = s.result.lyrics
                    if (lyrics != null) {
                        LyricsLines(coordinator, lyrics.shifted(offsetMs), karaoke, (translation as? TranslationState.Done)?.translation)
                    } else {
                        NoLyrics(query, failed = s.result.failures.isNotEmpty()) { picking = true }
                    }
                }
            }
        }
        val note = when (val t = translation) {
            TranslationState.Loading -> stringResource(Res.string.lyrics_translating)
            TranslationState.Failed -> stringResource(Res.string.lyrics_translate_failed)
            is TranslationState.Done -> if (t.translation == null) stringResource(Res.string.lyrics_translate_same) else null
            TranslationState.Off -> null
        }
        note?.let {
            Text(
                it,
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(horizontal = DesignSpacing.Space24),
            )
        }
        (state as? LyricsState.Done)?.result?.lyrics?.let { lyrics ->
            Text(
                stringResource(Res.string.lyrics_source, sourceName(lyrics.source)) +
                    if ((translation as? TranslationState.Done)?.translation != null) " · Google Translate" else "",
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space8),
            )
        }
    }
}

@Composable
private fun LyricsLines(coordinator: PlaybackCoordinator, lyrics: Lyrics, karaoke: Boolean, translation: LyricsTranslation?) {
    val player = coordinator.player
    val position by rememberSmoothPosition(coordinator, smooth = karaoke && lyrics.synced)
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
        contentPadding = PaddingValues(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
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
                    !lyrics.synced -> DesignColors.Ink
                    index == active -> DesignColors.InkStrong
                    past -> DesignColors.InkSecondary
                    else -> DesignColors.InkFaint
                },
            )
            Column(
                Modifier.fillMaxWidth().then(
                    if (time != null) {
                        Modifier.clickable {
                            userScrolled = false
                            player.seekTo(time)
                        }
                    } else {
                        Modifier
                    },
                ),
            ) {
                if (karaoke && index == active && line.text.isNotEmpty()) {
                    Text(karaokeText(line, lyrics.endOf(index), position, DesignColors.Accent), style = style.copy(color = DesignColors.InkFaint))
                } else {
                    Text(line.text.ifEmpty { "♪" }, style = style)
                }
                translation?.lines?.getOrNull(index)?.takeIf { it.isNotBlank() }?.let { translated ->
                    Text(
                        translated,
                        style = TextStyle(
                            fontSize = if (lyrics.synced) 15.sp else 14.sp,
                            lineHeight = 20.sp,
                            color = if (index == active) DesignColors.InkSecondary else DesignColors.InkFaint,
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

/** The playhead, advanced every frame between the player's progress updates while [smooth]. */
@Composable
private fun rememberSmoothPosition(coordinator: PlaybackCoordinator, smooth: Boolean): androidx.compose.runtime.State<Long> {
    val player = coordinator.player
    val progress by player.progress.collectAsStateWithLifecycle()
    val status by player.status.collectAsStateWithLifecycle()
    val config by player.config.collectAsStateWithLifecycle()
    val position = remember { mutableLongStateOf(progress.positionMs) }
    val playing = status.playWhenReady && (status.state as? PlaybackState.Prepared)?.ended != true
    LaunchedEffect(progress.positionMs, playing, smooth, config.speed) {
        val base = progress.positionMs
        position.longValue = base
        if (!smooth || !playing) return@LaunchedEffect
        val mark = TimeSource.Monotonic.markNow()
        while (true) {
            withFrameMillis { }
            position.longValue = base + (mark.elapsedNow().inWholeMilliseconds * config.speed).toLong()
        }
    }
    return position
}

private sealed interface TranslationState {
    data object Off : TranslationState
    data object Loading : TranslationState
    data object Failed : TranslationState
    data class Done(val translation: LyricsTranslation?) : TranslationState
}

private const val KARAOKE_KEY = "lyrics.karaoke"
private const val TRANSLATE_KEY = "lyrics.translate"
private const val ESTIMATED_CHAR_MS = 80L
private const val RESUME_FOLLOW_MS = 4_000L

@Composable
private fun BoxScope.NoLyrics(query: LyricsQuery?, failed: Boolean, onPick: () -> Unit) {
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
            TextButton(onClick = onPick) { Text(stringResource(Res.string.lyrics_other), color = DesignColors.Accent) }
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
