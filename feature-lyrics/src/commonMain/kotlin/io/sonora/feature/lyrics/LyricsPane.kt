package io.sonora.feature.lyrics

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.PlaybackControl
import io.sonora.feature.lyrics.resources.Res
import io.sonora.feature.lyrics.resources.lyrics_error
import io.sonora.feature.lyrics.resources.lyrics_karaoke
import io.sonora.feature.lyrics.resources.lyrics_not_found
import io.sonora.feature.lyrics.resources.lyrics_other
import io.sonora.feature.lyrics.resources.lyrics_source
import io.sonora.feature.lyrics.resources.lyrics_timing
import io.sonora.feature.lyrics.resources.lyrics_title
import io.sonora.feature.lyrics.resources.lyrics_translate
import io.sonora.feature.lyrics.resources.lyrics_translate_failed
import io.sonora.feature.lyrics.resources.lyrics_translate_same
import io.sonora.feature.lyrics.resources.lyrics_translating
import io.sonora.feature.lyrics.resources.menu_search_lyrics
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private sealed interface LyricsState {
    data object Loading : LyricsState
    data class Done(val result: LyricsResult) : LyricsState
}

/** The current song's lyrics; synced ones follow playback, and a tap on a line seeks there. */
@Composable
internal fun LyricsPane(
    control: PlaybackControl,
    repository: LyricsRepository,
    settings: SettingsStore,
    log: Logger?,
    showTitle: Boolean,
    modifier: Modifier = Modifier,
) {
    val current by control.nowPlaying.collectAsStateWithLifecycle()
    var reloads by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    val translator = remember { LyricsTranslator() }
    val query = remember(current) { current?.let(repository::query) }
    val state by produceState<LyricsState>(LyricsState.Loading, query, reloads) {
        value = LyricsState.Loading
        value = LyricsState.Done(query?.let { repository.find(it) } ?: LyricsResult(null, emptyList()))
    }

    val scope = rememberCoroutineScope()
    val karaoke = settings.string(KARAOKE_KEY, "on").collectAsStateWithLifecycle().value == "on"
    val translate = settings.string(TRANSLATE_KEY, "off").collectAsStateWithLifecycle().value == "on"
    val offsetMs = query?.let { q -> remember(q) { repository.offset(q) }.collectAsStateWithLifecycle().value.toLongOrNull() } ?: 0L
    val lyricsShown = (state as? LyricsState.Done)?.result?.lyrics
    val systemLanguage = Locale.current.language
    val language = remember(settings) { settings.flow(AppSettings.uiLanguage).value.ifBlank { systemLanguage } }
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
            log?.fork("lyrics-translate")?.log(Logger.Level.WARN, "translating lyrics failed", e)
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
        Column(Modifier.fillMaxWidth().padding(horizontal = SonoraTheme.spacing.xl)) {
            if (showTitle) {
                Text(
                    stringResource(Res.string.lyrics_title),
                    style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = SonoraTheme.colors.inkStrong),
                )
            }
            if (query != null) {
                Text(
                    listOfNotNull(query.title, query.artist).joinToString(" · "),
                    style = TextStyle(fontSize = 13.sp, color = SonoraTheme.colors.inkSecondary),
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
                LyricsState.Loading -> SonoraTheme.widgets.LoadingIndicator(Modifier.align(Alignment.Center))
                is LyricsState.Done -> {
                    val lyrics = s.result.lyrics
                    if (lyrics != null) {
                        LyricsLines(control, lyrics.shifted(offsetMs), karaoke, (translation as? TranslationState.Done)?.translation)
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
                style = TextStyle(fontSize = 12.sp, color = SonoraTheme.colors.inkSecondary),
                modifier = Modifier.padding(horizontal = SonoraTheme.spacing.xl),
            )
        }
        (state as? LyricsState.Done)?.result?.lyrics?.let { lyrics ->
            Text(
                stringResource(Res.string.lyrics_source, sourceName(lyrics.source)) +
                    if ((translation as? TranslationState.Done)?.translation != null) " · Google Translate" else "",
                style = TextStyle(fontSize = 12.sp, color = SonoraTheme.colors.inkSecondary),
                modifier = Modifier.padding(horizontal = SonoraTheme.spacing.xl, vertical = SonoraTheme.spacing.s),
            )
        }
    }
}

private sealed interface TranslationState {
    data object Off : TranslationState
    data object Loading : TranslationState
    data object Failed : TranslationState
    data class Done(val translation: LyricsTranslation?) : TranslationState
}

private const val KARAOKE_KEY = "lyrics.karaoke"
private const val TRANSLATE_KEY = "lyrics.translate"

@Composable
private fun BoxScope.NoLyrics(query: LyricsQuery?, failed: Boolean, onPick: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Column(
        Modifier.align(Alignment.Center).padding(SonoraTheme.spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SonoraTheme.spacing.s),
    ) {
        Text(
            stringResource(if (failed) Res.string.lyrics_error else Res.string.lyrics_not_found),
            style = TextStyle(fontSize = 15.sp, color = SonoraTheme.colors.inkSecondary),
            textAlign = TextAlign.Center,
        )
        if (query != null) {
            TextButton(onClick = onPick) { Text(stringResource(Res.string.lyrics_other), color = SonoraTheme.colors.accent) }
            TextButton(onClick = { uriHandler.openUri(webSearchUrl(query)) }) {
                Text(stringResource(Res.string.menu_search_lyrics), color = SonoraTheme.colors.accent)
            }
        }
    }
}

private fun webSearchUrl(query: LyricsQuery): String {
    val text = listOfNotNull(query.artist, query.title, "lyrics").joinToString(" ")
    return "https://www.google.com/search?q=${percentEncode(text)}"
}

/** Every byte but RFC 3986 unreserved. */
private fun percentEncode(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val code = byte.toInt() and 0xFF
        val char = code.toChar()
        if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' || char in "-._~") {
            append(char)
        } else {
            append('%')
            append(HEX[code shr 4])
            append(HEX[code and 0x0F])
        }
    }
}

private const val HEX = "0123456789ABCDEF"
