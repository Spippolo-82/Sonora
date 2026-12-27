package io.sonora.feature.tags

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.sonora.core.design.SonoraTheme
import io.sonora.feature.tags.resources.Res
import io.sonora.feature.tags.resources.tag_back
import io.sonora.feature.tags.resources.tag_retry
import io.sonora.feature.tags.resources.tag_search
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * An online search the user can reword: [bySong] looks the song up by its fields while the text is still
 * the one they gave ([initial]), [byText] looks for the words typed since.
 */
internal class OnlineSearch<T : Any>(
    private val initial: String,
    private val scope: CoroutineScope,
    private val bySong: suspend () -> T,
    private val byText: suspend (String) -> T,
    private val describe: suspend (Exception) -> String,
) {
    var text by mutableStateOf(initial)
    var found by mutableStateOf<T?>(null)
        private set
    var searching by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    private var job: Job? = null

    init {
        search()
    }

    fun search() {
        val asked = text.trim()
        if (asked.isEmpty()) return
        job?.cancel()
        searching = true
        error = null
        found = null
        job = scope.launch {
            try {
                found = if (asked == initial.trim()) bySong() else byText(asked)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = describe(e)
            }
            searching = false
        }
    }

    fun close() {
        job?.cancel()
    }
}

/** The page of an online search: what it changes, the search field, then [results] or why there are none. */
@Composable
internal fun <T : Any> OnlineSearchDialog(
    search: OnlineSearch<T>,
    title: String,
    hint: String,
    fieldLabel: String,
    busy: Boolean,
    onBack: () -> Unit,
    primary: (@Composable () -> Unit)? = null,
    results: @Composable (T) -> Unit,
) {
    val widgets = SonoraTheme.widgets
    val pages = SonoraTheme.pages
    val scroll = rememberScrollState()
    widgets.BarDialog(
        title = title,
        onDismiss = { if (!busy) onBack() },
        canScrollBackward = scroll.canScrollBackward,
        canScrollForward = scroll.canScrollForward,
        buttons = {
            widgets.SecondaryButton(stringResource(Res.string.tag_back), enabled = !busy, onClick = onBack)
            primary?.invoke()
        },
    ) {
        Column(Modifier.verticalScroll(scroll).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                hint,
                Modifier.padding(horizontal = 24.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                pages.SearchField(search.text, { search.text = it }, fieldLabel, autoFocus = false, onSearch = search::search, modifier = Modifier.weight(1f))
                pages.ActionIcon(SearchIcon, stringResource(Res.string.tag_search), MaterialTheme.colorScheme.onSurfaceVariant, 24.dp, 48.dp, search::search)
            }
            if (search.searching) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { widgets.LoadingIndicator(Modifier) }
            }
            search.error?.let { why ->
                Column(Modifier.padding(horizontal = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    FilledTonalButton(onClick = search::search) { Text(stringResource(Res.string.tag_retry)) }
                }
            }
            search.found?.let { results(it) }
        }
    }
}
