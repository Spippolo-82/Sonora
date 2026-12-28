package io.sonora.ui.log

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.SheetChoiceRow
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.SegmentedList
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_log_level_full
import io.ymusic.ui.resources.app_log_level_full_hint
import io.ymusic.ui.resources.app_log_level_normal
import io.ymusic.ui.resources.app_log_level_normal_hint
import io.ymusic.ui.resources.app_log_level_note
import io.ymusic.ui.resources.app_log_level_problems
import io.ymusic.ui.resources.app_log_level_problems_hint
import io.ymusic.ui.resources.app_log_level_subtitle
import io.ymusic.ui.resources.app_log_level_title
import kmpcommon.log.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the app log records; [id] is the value of [AppSettings.logLevel]. */
private enum class LogDetail(val id: String, val least: Logger.Level, val label: StringResource, val hint: StringResource) {
    Full("full", Logger.Level.DEBUG, Res.string.app_log_level_full, Res.string.app_log_level_full_hint),
    Normal("normal", Logger.Level.INFO, Res.string.app_log_level_normal, Res.string.app_log_level_normal_hint),
    Problems("problems", Logger.Level.WARN, Res.string.app_log_level_problems, Res.string.app_log_level_problems_hint),
    ;

    companion object {
        fun of(id: String) = entries.firstOrNull { it.id == id } ?: Normal
    }
}

/** Keeps the app log at the level the user chose. */
internal fun AppGraph.bindLogLevel(scope: CoroutineScope) {
    val store = logStore ?: return
    scope.launch { settings.flow(AppSettings.logLevel).collect { store.setMinLevel(LogDetail.of(it).least) } }
}

/** The row that says what the log records and opens the choice. */
@Composable
internal fun LogLevelTile(graph: AppGraph) {
    val id by remember(graph) { graph.settings.flow(AppSettings.logLevel) }.collectAsStateWithLifecycle()
    var choosing by rememberSaveable { mutableStateOf(false) }
    val current = LogDetail.of(id)
    SegmentedList(Modifier.padding(horizontal = DesignSpacing.MarginCompact).padding(bottom = DesignSpacing.Space8)) {
        ListTile(
            stringResource(Res.string.app_log_level_title),
            supporting = stringResource(current.label),
            icon = Symbols.AutoMirrored.Outlined.List,
            trailing = { ListTileChevron() },
            onClick = { choosing = true },
        )
    }
    if (choosing) LogLevelSheet(graph, current) { choosing = false }
}

@Composable
private fun LogLevelSheet(graph: AppGraph, current: LogDetail, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    SonoraSheet(
        onDismiss = onDismiss,
        title = stringResource(Res.string.app_log_level_title),
        subtitle = stringResource(Res.string.app_log_level_subtitle),
        icon = rememberVectorPainter(Symbols.AutoMirrored.Outlined.List),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            LogDetail.entries.forEachIndexed { index, detail ->
                SheetChoiceRow(
                    stringResource(detail.label),
                    selected = detail == current,
                    index = index,
                    count = LogDetail.entries.size,
                    supporting = stringResource(detail.hint),
                ) { scope.launch { graph.settings.put(AppSettings.logLevel, detail.id) } }
            }
            Text(
                stringResource(Res.string.app_log_level_note),
                style = ListTileSupportingStyle,
                modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
            )
        }
    }
}
