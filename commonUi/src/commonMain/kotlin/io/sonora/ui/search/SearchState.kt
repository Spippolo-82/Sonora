package io.sonora.ui.search

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.ymusic.dynamicengine.yt.YtFilterGroup
import io.ymusic.dynamicengine.yt.search
import io.ymusic.dynamicengine.yt.searchSuggestions
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppSource
import io.ymusic.ui.Pager
import io.ymusic.ui.SearchKind
import io.ymusic.ui.SourceAnswer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The one Search's state, held by the shell so a page opened from a result comes back to the same query,
 * results and scroll. [only] is the source the results are narrowed to; [YOUTUBE_KEY] there shows YouTube's own
 * full search ([youtube]) instead of its first few videos.
 */
internal class SearchState(private val graph: AppGraph, private val scope: CoroutineScope) {
    var field by mutableStateOf(TextFieldValue(""))
    var kind by mutableStateOf<SearchKind?>(null)
    var only by mutableStateOf<String?>(null)
    val answers = mutableStateMapOf<String, SourceAnswer>()

    /** The query and sources [answers] hold, so coming back from a result does not ask again. */
    var answered by mutableStateOf<Pair<String, List<String>>?>(null)
    var suggestions by mutableStateOf(emptyList<String>())

    /** Starts voice input once Search shows; Search clears it. */
    var voicePending by mutableStateOf(false)
    var focusRequests by mutableStateOf(0)
    val listState = LazyListState()
    private var listShows: Any? = null
    val youtube = YouTubeSearch(graph, scope)

    val query get() = field.text.trim()

    fun setQuery(text: String) {
        field = TextFieldValue(text, TextRange(text.length))
    }

    /** Opens on [query] (or keeps the current one), narrowed to the source keyed [source] when given. */
    fun open(query: String?, source: String?, voice: Boolean = false) {
        if (query != null) {
            setQuery(query)
            remember(query)
        }
        if (source != null) {
            only = source
            kind = null
        }
        if (voice) voicePending = true
        if (query == null && !voice) focusRequests++
    }

    /** Back to the top when the list shows other results, not when it comes back to the same ones. */
    fun showing(results: Any) {
        if (listShows != null && listShows != results) listState.requestScrollToItem(0)
        listShows = results
    }

    fun remember(term: String) {
        scope.launch { keepRecentSearch(graph.settings, term) }
    }

    fun forget(term: String) {
        val next = recentSearches(graph.settings).filter { it != term }
        scope.launch { graph.settings.put(AppSettings.recentSearches, next.joinToString("\n")) }
    }

    fun forgetAll() {
        scope.launch { graph.settings.put(AppSettings.recentSearches, "") }
    }

    fun close() = youtube.close()

    companion object {
        val YOUTUBE_KEY = AppSource.YouTube.key
    }
}

/** YouTube's full search inside Search: the paged results, its server-made filters and the filter in use. */
internal class YouTubeSearch(private val graph: AppGraph, scope: CoroutineScope) {
    private val log = graph.logger?.fork("youtube-search")
    var submitted by mutableStateOf<String?>(null)
        private set
    var filterParams by mutableStateOf<String?>(null)
        private set
    val listState = LazyListState()
    val pager = Pager(scope, logger = log) { continuation ->
        graph.engines.search(
            query = if (continuation == null) submitted else null,
            params = if (continuation == null) filterParams else null,
            continuation = continuation,
            logger = log,
        )
    }

    /** Searches [query] unless it already shows, keeping the filter only for the same words. */
    fun search(query: String) {
        if (query == submitted) return
        submitted = query
        filterParams = null
        listState.requestScrollToItem(0)
        pager.refresh()
    }

    fun filter(params: String?) {
        filterParams = params
        listState.requestScrollToItem(0)
        pager.refresh()
    }

    private var typeTitle: String? = null

    /** The "Type" group among [groups], known by its title once a search without filters has shown it. */
    fun typeGroup(groups: List<YtFilterGroup>): YtFilterGroup? =
        groups.firstOrNull { it.title == typeTitle } ?: groups.firstOrNull(::isTypeGroup)?.also { typeTitle = it.title }

    suspend fun suggest(text: String): List<String> = graph.engines.searchSuggestions(text, logger = log)

    fun close() = pager.close()
}

private const val RECENT_MAX = 30
private const val LEGACY_HISTORY_KEY = "search.history"

/** Puts [term] first in the one list of recent searches every Search shares, Android Auto's included. */
suspend fun keepRecentSearch(settings: SettingsStore, term: String) {
    val trimmed = term.trim()
    if (trimmed.isEmpty()) return
    val next = (listOf(trimmed) + recentSearches(settings).filter { !it.equals(trimmed, ignoreCase = true) }).take(RECENT_MAX)
    settings.put(AppSettings.recentSearches, next.joinToString("\n"))
}

internal fun recentSearches(settings: SettingsStore): List<String> =
    settings.flow(AppSettings.recentSearches).value.lines().filter { it.isNotBlank() }

/** The YouTube search's own history joins the one list of recent searches, once, and its key goes away. */
internal suspend fun mergeLegacyHistory(settings: SettingsStore) {
    val legacy = settings.string(LEGACY_HISTORY_KEY, "").value.split('\n').filter { it.isNotBlank() }
    if (legacy.isEmpty()) return
    val merged = (recentSearches(settings) + legacy).distinctBy { it.lowercase() }.take(RECENT_MAX)
    settings.put(AppSettings.recentSearches, merged.joinToString("\n"))
    settings.remove(LEGACY_HISTORY_KEY)
}
