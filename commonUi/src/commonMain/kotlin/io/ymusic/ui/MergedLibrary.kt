package io.ymusic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.ui.library.LibraryKindGroup
import io.sonora.ui.library.MergedLibraryFilters
import io.sonora.ui.library.MergedLibraryResults
import io.sonora.ui.library.MergedPlaylistActions
import io.sonora.ui.library.MergedSortLabels
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.library_all_sources
import io.ymusic.ui.resources.library_items
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.TimeSource

/**
 * One source's share of the Library: for each of its [kinds], [load] tells what it listed last and lists it again.
 */
internal class LibrarySource(
    val key: String,
    val icon: ImageVector,
    val label: String,
    val kinds: Set<SearchKind>,
    /** Extra buttons beside Sort while [SearchKind] is shown, such as adding a podcast. */
    val actions: (@Composable (SearchKind) -> Unit)? = null,
    val load: (SearchKind) -> LibraryLoad,
)

/**
 * One kind of a source: [saved] what it listed last, null when nothing is saved; [fresh] emits what it holds so far,
 * growing as pages arrive, and completes once it has everything.
 */
internal class LibraryLoad(val saved: suspend () -> List<SearchHit>?, val fresh: Flow<List<SearchHit>>)

/** [saved]: the hits shown come from what was saved last, until the source lists them again. */
private class LibraryAnswer(val hits: List<SearchHit>, val done: Boolean, val failed: Boolean, val saved: Boolean = false)

/**
 * What the merged Library loaded, kept while the user is on other screens: coming back shows it as it was, at the
 * same scroll position, and refetches a network source's list only once it is [ON_OPEN_FRESH_MS] old. The device's
 * and the podcasts' lists are read again every time: they are cheap, and can change while the Library is away (a
 * playlist deleted from its page, a scan).
 */
private class LibraryMemory {
    val answers = mutableStateMapOf<String, LibraryAnswer>()
    val doneAt = HashMap<String, Long>()
    val refresh = ShelfRefresh()

    fun upToDate(source: LibrarySource, slot: String, nowMs: Long): Boolean {
        if (source.key == AppSource.Local.key || source.key == AppSource.Podcasts.key) return false
        val answer = answers[slot] ?: return false
        val at = doneAt[slot] ?: return false
        return answer.done && !answer.failed && !answer.saved && nowMs - at < ON_OPEN_FRESH_MS
    }
}

private val libraryMemories = HashMap<AppGraph, LibraryMemory>()

internal val MergedLibraryKinds = listOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs, SearchKind.Podcasts)

/**
 * The Library of every active source at once: one kind at a time, every source's items in one list by name, with
 * the same chips as Search to keep one kind or one source. A kind loads when it is first shown.
 */
@Composable
internal fun MergedLibraryScreen(graph: AppGraph, sources: List<LibrarySource>, onMixedPlaylist: (Long) -> Unit = {}) {
    val kinds = MergedLibraryKinds.filter { k -> sources.any { k in it.kinds } }
    var picked by rememberSaveable { mutableStateOf(MergedLibraryKinds.first()) }
    val kind = picked.takeIf { it in kinds } ?: kinds.firstOrNull() ?: return
    var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val sort = rememberSortState("merged-library", graph.settings)
    var grid by rememberSaveable { mutableStateOf(false) }
    var reloads by remember { mutableStateOf(0) }
    val memory = remember(graph) { libraryMemories.getOrPut(graph) { LibraryMemory() } }
    val refresh = memory.refresh
    val answers = memory.answers
    fun slot(source: LibrarySource) = source.key + "|" + kind.name
    val holders = sources.filter { kind in it.kinds }
    LaunchedEffect(graph) {
        val mixedChanges = graph.mixedPlaylists?.changes ?: emptyFlow()
        merge(mixedChanges.map { }, graph.smartPlaylists.playlists.drop(1).map { }).collect {
            answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
            reloads++
        }
    }
    val askedAtOpen = remember { refresh.asked }
    LaunchedEffect(kind, holders.map { it.key }, reloads, refresh.attempt) {
        coroutineScope {
            holders.forEach { source ->
                val slot = slot(source)
                if (memory.upToDate(source, slot, Clock.System.now().toEpochMilliseconds())) {
                    refresh.refreshed(slot)
                    return@forEach
                }
                val load = source.load(kind)
                refresh.loading(slot)
                launch {
                    val opened = TimeSource.Monotonic.markNow()
                    val shown = answers[slot]?.hits?.takeIf { it.isNotEmpty() }
                    val saved = shown ?: load.saved()
                    answers[slot] = LibraryAnswer(saved.orEmpty(), done = false, failed = false, saved = saved != null)
                    try {
                        var fresh = emptyList<SearchHit>()
                        load.fresh.collect {
                            fresh = it
                            if (saved == null) answers[slot] = LibraryAnswer(it, done = false, failed = false)
                        }
                        if (saved != null) delay(CALM_REFRESH - opened.elapsedNow())
                        answers[slot] = LibraryAnswer(fresh, done = true, failed = false)
                        memory.doneAt[slot] = Clock.System.now().toEpochMilliseconds()
                        refresh.refreshed(slot)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        graph.logger?.fork("merged-library", mapOf("source" to source.key, "kind" to kind.name))
                            ?.log(Logger.Level.WARN, "a source's library failed to load", e)
                        if (saved != null) {
                            answers[slot] = LibraryAnswer(saved, done = true, failed = false, saved = true)
                            refresh.failed(slot, asked = refresh.asked != askedAtOpen)
                        } else {
                            answers[slot] = LibraryAnswer(answers[slot]?.hits.orEmpty(), done = true, failed = true)
                        }
                    } finally {
                        refresh.settled(slot)
                    }
                }
            }
        }
    }
    // A source without this kind is no filter here (YouTube on Podcasts); it stays chosen for the kinds it has.
    val picks = chosen.filter { key -> holders.any { it.key == key } }
    val shownSources = if (picks.isEmpty()) holders else holders.filter { it.key in picks }
    val shownAnswers = shownSources.map { answers[slot(it)] }
    val order = holders.map { it.key }
    val hits = remember(shownAnswers, sort.index, sort.descending) {
        val byTitle = compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.title }
        val comparator = when (sort.index) {
            1 -> compareBy(String.CASE_INSENSITIVE_ORDER) { hit: SearchHit -> hit.subtitle.orEmpty() }.then(byTitle)
            2 -> compareBy { hit: SearchHit -> order.indexOf(hit.source) }.then(byTitle)
            else -> byTitle
        }
        shownAnswers.flatMap { it?.hits.orEmpty() }.distinctBy { it.key }.sortedWith(if (sort.descending) comparator.reversed() else comparator)
    }
    val loading = shownAnswers.any { it == null || (!it.done && !it.saved) }
    val failed = shownSources.filter { answers[slot(it)]?.failed == true }
    val icons = sources.associate { it.key to it.icon }

    Column(Modifier.fillMaxSize()) {
        LibraryKindGroup(kinds, kind) { picked = it }
        MergedLibraryFilters(
            holders,
            kind,
            picks,
            sort,
            grid,
            onPicks = { chosen = it },
            onGrid = { grid = it },
        )
        MergedPlaylistActions(graph, showChips = kind == SearchKind.Playlists, onMixedPlaylist = onMixedPlaylist) {
            answers.remove(AppSource.Local.key + "|" + SearchKind.Playlists.name)
            reloads++
        }
        val count = pluralStringResource(Res.plurals.library_items, hits.size, hits.size)
        val from = if (picks.isEmpty()) stringResource(Res.string.library_all_sources) else sources.filter { it.key in picks }.joinToString { it.label }
        AnimatedContent("$count · $from · ${stringResource(MergedSortLabels.getOrElse(sort.index) { MergedSortLabels.first() })}", transitionSpec = { fadeIn() togetherWith fadeOut() }) { line ->
            Text(
                line,
                style = TextStyle(fontSize = 12.5.sp, color = DesignColors.InkSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        MergedLibraryResults(
            hits,
            kind,
            loading,
            failed,
            grid,
            stale = refresh.showsNotice,
            refresh = refresh,
            icons = icons,
            onReload = { reloads++ },
        )
    }
}

internal const val SERVER_PAGE = 500

/** Where a server's [kind] list is saved in the screen cache. */
internal fun librarySaveKey(accountId: String, kind: SearchKind) = "library:$accountId:${kind.name}"
