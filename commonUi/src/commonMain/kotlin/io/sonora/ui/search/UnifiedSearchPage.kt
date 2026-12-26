package io.sonora.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.TabPill
import io.sonora.ui.sources.CanonicalOpener
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.SearchHit
import io.ymusic.ui.SearchInputBar
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SearchSource
import io.ymusic.ui.SourceAnswer
import io.ymusic.ui.VoiceStatus
import io.ymusic.ui.rememberVoiceQuery
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.search_all
import io.ymusic.ui.resources.search_all_sources
import io.ymusic.ui.resources.search_everywhere_hint
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The one Search: a field that asks every active source at once, the recent searches while it is empty, chips to
 * keep one source and pills to keep one kind. The YouTube chip shows YouTube's own full search, with its kinds and
 * filters; its suggestions show under the field while YouTube or YouTube Music is on.
 */
@Composable
internal fun UnifiedSearchScreen(
    graph: AppGraph,
    state: SearchState,
    sources: List<SearchSource>,
    fanOut: SearchFanOut?,
    coordinator: PlaybackCoordinator,
    opener: CanonicalOpener?,
    onYouTubeItem: (YtFeedItem) -> Unit,
    onDeeplink: (String, String?) -> Unit,
    onClose: () -> Unit,
    autoFocus: Boolean = false,
) {
    val log = remember { graph.logger?.fork("unified-search") }
    val query = state.query
    val youtube = sources.any { AppSource.onYouTubeAccount(it.key) }
    val only = state.only?.takeIf { key -> sources.any { it.key == key } }
    val onYouTube = only == SearchState.YOUTUBE_KEY
    val recentStored by remember(graph) { graph.settings.flow(AppSettings.recentSearches) }.collectAsStateWithLifecycle()
    val recent = recentStored.lines().filter { it.isNotBlank() }
    val voice = rememberVoiceQuery(graph, log)
    var filters by remember { mutableStateOf(false) }
    fun listen() {
        val listen = graph.speechToText ?: return
        voice.toggle(listen, onPartial = state::setQuery) { spoken ->
            val term = spoken.trim()
            state.setQuery(term)
            state.remember(term)
        }
    }
    LaunchedEffect(state.voicePending) {
        if (!state.voicePending) return@LaunchedEffect
        state.voicePending = false
        listen()
    }
    val sourceKeys = sources.map { it.key }
    LaunchedEffect(query, sourceKeys) {
        if (state.answered == query to sourceKeys) return@LaunchedEffect
        state.answered = null
        state.answers.clear()
        if (query.isEmpty()) return@LaunchedEffect
        delay(DEBOUNCE_MS)
        askSources(query, sources, fanOut, state, log)
        state.answered = query to sourceKeys
    }
    LaunchedEffect(query, youtube) {
        if (!youtube || query.isEmpty()) {
            state.suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(SUGGEST_DEBOUNCE_MS)
        state.suggestions = try {
            state.youtube.suggest(query).filter { !it.equals(query, ignoreCase = true) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.INFO, "the YouTube suggestions failed", e)
            emptyList()
        }
    }
    LaunchedEffect(query, onYouTube) {
        if (!onYouTube || query.isEmpty()) return@LaunchedEffect
        if (state.youtube.submitted != null && state.youtube.submitted != query) delay(YOUTUBE_DEBOUNCE_MS)
        state.youtube.search(query)
    }

    Column(Modifier.fillMaxSize()) {
        SearchInputBar(
            value = state.field,
            onValue = { state.field = it },
            onSubmit = { state.remember(it) },
            onBack = { if (state.field.text.isEmpty()) onClose() else state.field = TextFieldValue("") },
            autoFocus = autoFocus,
            placeholder = stringResource(Res.string.search_everywhere_hint),
            onVoice = graph.speechToText?.let { { listen() } },
            voiceListening = voice.status == VoiceStatus.Listening,
            voiceLevel = { voice.level.floatValue },
            focusKey = state.focusRequests,
            trailing = if (onYouTube && query.isNotEmpty()) {
                { YouTubeFilterButton(state.youtube) { filters = true } }
            } else {
                null
            },
        )
        if (query.isEmpty()) {
            RecentSearches(
                recent,
                onPick = { term ->
                    state.setQuery(term)
                    state.remember(term)
                },
                onInsert = { term -> state.setQuery("$term ") },
                onForget = state::forget,
                onForgetAll = state::forgetAll,
            )
            return@Column
        }
        if (state.suggestions.isNotEmpty()) {
            SuggestionPills(state.suggestions, query) { term ->
                state.setQuery(term)
                state.remember(term)
            }
        }
        if (sources.size > 1 || youtube) SourceChips(sources, only) { state.only = it }
        if (onYouTube) {
            YouTubeSearchResults(
                state.youtube,
                coordinator,
                onOpen = { item ->
                    state.remember(query)
                    onYouTubeItem(item)
                },
                onDeeplink = onDeeplink,
            )
            return@Column
        }
        val hits = sources.filter { only == null || it.key == only }
            .flatMap { state.answers[it.key]?.hits.orEmpty() }
            .distinctBy { it.key }
        KindPills(hits, state.kind) { state.kind = it }
        val shows = Triple(query, state.kind, only)
        SideEffect { state.showing(shows) }
        SearchResultList(
            graph,
            query,
            hits,
            state.kind,
            sources,
            state.answers,
            loading = state.answers.values.any { it.hits == null } || state.answered == null,
            opener = opener,
            listState = state.listState,
            onKind = { state.kind = it },
        ) { hit ->
            state.remember(query)
            hit.open()
        }
    }
    if (filters) YouTubeFilterSheet(state.youtube) { filters = false }
}

/** Every source's own search, then [fanOut] for the ones it answers, into [SearchState.answers]. */
private suspend fun askSources(query: String, sources: List<SearchSource>, fanOut: SearchFanOut?, state: SearchState, log: Logger?) = coroutineScope {
    sources.forEach { state.answers[it.key] = SourceAnswer(null, false) }
    sources.forEach { source ->
        val find = source.find ?: return@forEach
        launch {
            state.answers[source.key] = try {
                SourceAnswer(find(query), false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.fork("source", mapOf("source" to source.key))?.log(Logger.Level.WARN, "a source's search failed", e)
                SourceAnswer(emptyList(), true, e)
            }
        }
    }
    val fanOutKeys = sources.filter { it.find == null }.map { it.key }.toSet()
    if (fanOut == null || fanOutKeys.isEmpty()) {
        fanOutKeys.forEach { key -> state.answers[key] = SourceAnswer(emptyList(), false) }
        return@coroutineScope
    }
    launch {
        fanOut.answers(query, fanOutKeys).collect { (key, answer) -> state.answers[key] = answer }
        fanOutKeys.forEach { key -> if (state.answers[key]?.hits == null) state.answers[key] = SourceAnswer(emptyList(), false) }
    }
}

@Composable
private fun SourceChips(sources: List<SearchSource>, only: String?, onOnly: (String?) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") { AppChip(stringResource(Res.string.search_all_sources), selected = only == null) { onOnly(null) } }
        items(sources, key = { it.key }) { source ->
            AppChip(source.label, selected = only == source.key, icon = source.icon) { onOnly(if (only == source.key) null else source.key) }
        }
    }
}

@Composable
private fun KindPills(hits: List<SearchHit>, kind: SearchKind?, onKind: (SearchKind?) -> Unit) {
    val kinds = SearchKind.entries.filter { k -> hits.any { it.kind == k } || kind == k }
    if (kinds.isEmpty()) return
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item(key = "all") { TabPill(stringResource(Res.string.search_all), selected = kind == null) { onKind(null) } }
        items(kinds, key = { it.name }) { entry ->
            TabPill(stringResource(entry.label), selected = kind == entry) { onKind(if (kind == entry) null else entry) }
        }
    }
}

private const val DEBOUNCE_MS = 350L
private const val SUGGEST_DEBOUNCE_MS = 250L
private const val YOUTUBE_DEBOUNCE_MS = 500L
