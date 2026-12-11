package io.ymusic.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.unit.dp
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.report_problem_log_hint
import io.ymusic.ui.resources.report_problem_log_saved
import io.ymusic.ui.resources.report_problem_open
import io.ymusic.ui.resources.report_problem_save_log
import io.ymusic.ui.resources.report_problem_share_log
import io.ymusic.ui.resources.report_problem_text
import io.ymusic.ui.resources.section_report_problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental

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

/**
 * Before the report opens: the app log can be shared first (the share sheet, to attach it to the report or send it),
 * since a GitHub link cannot carry a file.
 */
@Composable
internal fun ReportProblemDialog(graph: AppGraph, onOpenReport: () -> Unit, onDismiss: () -> Unit) {
    val share = graph.shareLog
    val save = graph.saveLog
    if (share == null && save == null) return
    val savedText = stringResource(Res.string.report_problem_log_saved)
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    var sharing by remember { mutableStateOf(false) }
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
            }
        },
        confirmButton = {
            Row {
                TextButton(
                    enabled = !sharing,
                    onClick = {
                        sharing = true
                        scope.launch {
                            try {
                                if (share != null) share() else if (save?.invoke() == true) snackbar(savedText)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                graph.logger?.fork("report-problem")?.captureUnlessEnvironmental(TechnicalException("E60074", "the app log could not be exported", cause = e))
                                snackbar(errorText("E60074").load())
                            } finally {
                                sharing = false
                            }
                        }
                    },
                ) { Text(stringResource(if (share != null) Res.string.report_problem_share_log else Res.string.report_problem_save_log)) }
                TextButton(onClick = {
                    onOpenReport()
                    onDismiss()
                }) { Text(stringResource(Res.string.report_problem_open)) }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
    )
}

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
