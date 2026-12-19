package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.sonora.ui.log.runCatchingCounts
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.ymusic.logstore.LogCounts
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.report_problem_log_hint
import io.ymusic.ui.resources.report_problem_log_lines
import io.ymusic.ui.resources.report_problem_log_saved
import io.ymusic.ui.resources.report_problem_open
import io.ymusic.ui.resources.report_problem_read_log
import io.ymusic.ui.resources.report_problem_save_log
import io.ymusic.ui.resources.report_problem_share_log
import io.ymusic.ui.resources.report_problem_text
import io.ymusic.ui.resources.section_report_problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * A new GitHub issue with the app version, the device and the language filled in, under room for the
 * user's own words; no logs, no ids. English keys whatever the UI language, so every report reads the same.
 */
internal fun reportProblemUrl(graph: AppGraph, issueUrl: String): String {
    val app = listOfNotNull(
        "Sonora" + (graph.appVersionName?.let { name -> " $name" + (graph.appVersionCode?.let { " ($it)" } ?: "") } ?: ""),
        graph.platformInfo,
    ).joinToString(" · ")
    val info = "```\nApp: $app\nLanguage: ${Locale.current.toLanguageTag()}\n```"
    return "$issueUrl${if ('?' in issueUrl) '&' else '?'}body=${percentEncode("\n\n---\n$info")}"
}

/** The log's way out of the app: [run] shares it, or saves it where there is no share sheet; [busy] while it does. */
internal class LogExport(val label: StringResource, val busy: Boolean, val run: () -> Unit)

/** Null where the shell can neither share nor save the log. */
@Composable
internal fun rememberLogExport(graph: AppGraph): LogExport? {
    val share = graph.shareLog
    val save = graph.saveLog
    if (share == null && save == null) return null
    val savedText = stringResource(Res.string.report_problem_log_saved)
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var busy by remember { mutableStateOf(false) }
    return LogExport(if (share != null) Res.string.report_problem_share_log else Res.string.report_problem_save_log, busy) {
        busy = true
        scope.launch {
            try {
                if (share != null) share() else if (save?.invoke() == true) snackbar(savedText)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                graph.logger?.fork("report-problem")?.captureUnlessEnvironmental(TechnicalException("E60074", "the app log could not be exported", cause = e))
                snackbar(errorText("E60074").load())
            } finally {
                busy = false
            }
        }
    }
}

/**
 * Before the report opens: the app log can be read ([onReadLog]) and shared first (the share sheet, to attach it
 * to the report or send it), since a GitHub link cannot carry a file.
 */
@Composable
internal fun ReportProblemDialog(graph: AppGraph, onOpenReport: () -> Unit, onReadLog: (() -> Unit)?, onDismiss: () -> Unit) {
    val export = rememberLogExport(graph) ?: return
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.section_report_problem)) },
        text = {
            Column {
                Text(stringResource(Res.string.report_problem_text))
                Text(
                    stringResource(Res.string.report_problem_log_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                val store = graph.logStore
                if (onReadLog != null && store != null) {
                    val counts by produceState<LogCounts?>(null, store) { value = runCatchingCounts(store) }
                    SegmentedList(Modifier.fillMaxWidth().padding(top = 16.dp)) {
                        ListTile(
                            stringResource(Res.string.report_problem_read_log),
                            supporting = counts?.let { logSize(it) },
                            trailing = { ListTileChevron() },
                            onClick = {
                                onReadLog()
                                onDismiss()
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Row {
                DialogPrimaryButton(stringResource(export.label), enabled = !export.busy, onClick = export.run)
                DialogPrimaryButton(stringResource(Res.string.report_problem_open), onClick = {
                    onOpenReport()
                    onDismiss()
                })
            }
        },
        dismissButton = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss) },
    )
}

/** "1284 lines from the last 3 days": how much the log holds, counted from its oldest line. */
@OptIn(ExperimentalTime::class)
@Composable
private fun logSize(counts: LogCounts): String {
    val oldest = counts.oldestMs ?: return pluralStringResource(Res.plurals.report_problem_log_lines, 1, counts.lines.toString(), 1)
    val days = ((Clock.System.now().toEpochMilliseconds() - oldest) / DAY_MS).toInt().coerceAtLeast(0) + 1
    return pluralStringResource(Res.plurals.report_problem_log_lines, days, counts.lines.toString(), days)
}

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** Every byte but RFC 3986 unreserved — `+` stays encoded, which form decoders would read as a space. */
internal fun percentEncode(value: String): String = buildString {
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
