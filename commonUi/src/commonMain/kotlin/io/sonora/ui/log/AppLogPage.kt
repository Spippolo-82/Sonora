package io.sonora.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.logstore.LogCounts
import io.ymusic.logstore.LogRecord
import io.ymusic.logstore.LogStore
import io.ymusic.ui.AppChip
import io.ymusic.ui.AppGraph
import io.ymusic.ui.AppTextField
import io.ymusic.ui.CenteredBox
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.errorText
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.rememberLogExport
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_log_empty
import io.ymusic.ui.resources.app_log_filter_all
import io.ymusic.ui.resources.app_log_filter_errors
import io.ymusic.ui.resources.app_log_filter_launch
import io.ymusic.ui.resources.app_log_filter_warnings
import io.ymusic.ui.resources.app_log_search
import io.ymusic.ui.resources.app_log_title
import io.ymusic.ui.resources.cd_back
import io.ymusic.ui.resources.cd_search
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

/** Opens the page that reads the app log; null where the shell keeps no log to read. */
internal val LocalAppLogOpener = compositionLocalOf<(() -> Unit)?> { null }

private enum class LogFilter(val label: StringResource) {
    All(Res.string.app_log_filter_all),
    Errors(Res.string.app_log_filter_errors),
    Warnings(Res.string.app_log_filter_warnings),
    ThisLaunch(Res.string.app_log_filter_launch),
}

/**
 * The app log to read before it is shared: its lines newest first, narrowed by level, by this launch
 * or by a search, and the same Share as the problem report at the foot.
 */
@Composable
internal fun AppLogPage(graph: AppGraph, store: LogStore, onBack: () -> Unit) {
    var filter by rememberSaveable { mutableStateOf(LogFilter.All) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var counts by remember { mutableStateOf<LogCounts?>(null) }
    var lines by remember { mutableStateOf<List<LogRecord>?>(null) }
    var complete by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    suspend fun load(before: Long): List<LogRecord>? = try {
        store.page(
            beforeSeq = before,
            limit = PAGE_LINES,
            level = when (filter) {
                LogFilter.Errors -> Logger.Level.ERROR
                LogFilter.Warnings -> Logger.Level.WARN
                else -> null
            },
            launch = store.launch.takeIf { filter == LogFilter.ThisLaunch },
            text = query.trim().takeIf { searching && it.isNotEmpty() },
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        graph.logger?.fork("app-log")?.captureUnlessEnvironmental(TechnicalException("E60096", "the app log could not be read", cause = e))
        failed = true
        null
    }

    LaunchedEffect(store) { counts = runCatchingCounts(store) }
    LaunchedEffect(filter, searching, query) {
        if (searching && query.isNotEmpty()) delay(TYPING_PAUSE_MS)
        failed = false
        val first = load(Long.MAX_VALUE) ?: return@LaunchedEffect
        lines = first
        complete = first.size < PAGE_LINES
        listState.scrollToItem(0)
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .filter { !complete && it >= (lines?.size ?: 0) - LOAD_AHEAD }
            .collect {
                val shown = lines ?: return@collect
                val more = load(shown.lastOrNull()?.seq ?: return@collect) ?: return@collect
                lines = shown + more
                complete = more.size < PAGE_LINES
            }
    }

    Surface(Modifier.fillMaxSize(), color = DesignColors.Surface) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Symbols.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.cd_back)) }
                Text(stringResource(Res.string.app_log_title), style = MaterialTheme.typography.titleLarge, color = DesignColors.Ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { searching = !searching }) { Icon(Symbols.Outlined.Search, stringResource(Res.string.cd_search)) }
            }
            if (searching) {
                AppTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = stringResource(Res.string.app_log_search),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.MarginCompact).padding(bottom = DesignSpacing.Space8),
                    autoFocus = true,
                )
            }
            if (!searching) LogLevelTile(graph)
            LazyRow(
                contentPadding = PaddingValues(horizontal = DesignSpacing.MarginCompact),
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
                modifier = Modifier.padding(bottom = DesignSpacing.Space8),
            ) {
                items(LogFilter.entries) { entry ->
                    val count = when (entry) {
                        LogFilter.Errors -> counts?.errors
                        LogFilter.Warnings -> counts?.warnings
                        else -> null
                    }
                    val label = stringResource(entry.label)
                    AppChip(if (count == null) label else "$label · $count", selected = entry == filter) { filter = entry }
                }
            }
            val shown = lines
            when {
                failed -> CenteredBox(Modifier.weight(1f).fillMaxWidth()) { LogMessage(errorText("E60096").resolve()) }
                shown == null -> CenteredBox(Modifier.weight(1f).fillMaxWidth()) { PageLoadingIndicator() }
                shown.isEmpty() -> CenteredBox(Modifier.weight(1f).fillMaxWidth()) { LogMessage(stringResource(Res.string.app_log_empty)) }
                else -> LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                    items(shown, key = { it.seq }) { LogLineRow(it) }
                }
            }
            rememberLogExport(graph)?.let { export ->
                Button(
                    onClick = export.run,
                    enabled = !export.busy,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.MarginCompact, vertical = DesignSpacing.Space8).heightIn(min = 56.dp),
                ) {
                    Icon(Symbols.Outlined.Share, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                    Text(stringResource(export.label))
                }
            }
        }
    }
}

@Composable
private fun LogMessage(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The log's size for a row that opens it; null when it cannot be read, which the page itself reports. */
internal suspend fun runCatchingCounts(store: LogStore): LogCounts? = try {
    store.counts()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    null
}

private const val PAGE_LINES = 200
private const val LOAD_AHEAD = 40
private const val TYPING_PAUSE_MS = 300L
