@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.sonora.feature.podcast

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.SonoraTheme
import io.sonora.core.spi.Podcast
import io.sonora.feature.podcast.resources.Res
import io.sonora.feature.podcast.resources.nd_back
import io.sonora.feature.podcast.resources.podcast_add_feed
import io.sonora.feature.podcast.resources.podcast_no_results
import io.sonora.feature.podcast.resources.podcast_search
import io.sonora.feature.podcast.resources.podcast_search_hint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The directory search, started on [initial] when it is a term: a term lists matching podcasts, a feed address subscribes to it. */
@Composable
internal fun PodcastSearch(ui: PodcastUi, initial: String, onOpen: (Podcast) -> Unit, onBack: (() -> Unit)?) {
    val scope = rememberCoroutineScope()
    val widgets = SonoraTheme.widgets
    var query by remember { mutableStateOf(initial) }
    var results by remember { mutableStateOf<List<Podcast>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val isUrl = query.trim().startsWith("http://") || query.trim().startsWith("https://")

    fun submit() {
        val term = query.trim()
        if (term.isEmpty() || busy) return
        busy = true
        error = null
        scope.launch {
            try {
                if (isUrl) {
                    val feed = PodcastDirectory.fetch(term)
                    ui.service.store.subscribe(feed.podcast)
                    query = ""
                    results = null
                    onOpen(feed.podcast)
                } else {
                    results = PodcastDirectory.search(term)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = loadError(ui, widgets, e, "E95001", "podcast search or feed failed")
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { if (!isUrl) submit() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp + SonoraTheme.pages.miniPlayerInset()),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.offset(x = (-12).dp)) {
                        Icon(BackIcon, stringResource(Res.string.nd_back))
                    }
                }
                SonoraTheme.pages.SearchField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(Res.string.podcast_search_hint),
                    autoFocus = results == null && query.isEmpty(),
                    onSearch = ::submit,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(enabled = query.isNotBlank() && !busy, onClick = ::submit) {
                        Text(stringResource(if (isUrl) Res.string.podcast_add_feed else Res.string.podcast_search))
                    }
                    if (busy) LoadingIndicator(Modifier.size(20.dp))
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
            }
        }
        val found = results
        if (found != null) {
            if (found.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Hint(stringResource(Res.string.podcast_no_results), inset = false) }
            }
            items(found, key = { "r" + it.feedUrl }) { podcast -> PodcastTile(podcast, podcastMenu(ui, podcast)) { onOpen(podcast) } }
            item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(8.dp)) }
        }
    }
}
