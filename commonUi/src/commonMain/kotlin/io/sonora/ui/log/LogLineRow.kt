package io.sonora.ui.log

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.ymusic.logstore.LogRecord
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.app_log_level_debug
import io.ymusic.ui.resources.app_log_level_error
import io.ymusic.ui.resources.app_log_level_info
import io.ymusic.ui.resources.app_log_level_warning
import kmpcommon.log.Logger
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** One log line: when, its level, where it came from, then the message, cut to a few lines until tapped. */
@Composable
internal fun LogLineRow(line: LogRecord) {
    var open by remember(line.seq) { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = DesignSpacing.MarginCompact, vertical = 6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(logTime(line.epochMs), style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, color = scheme.onSurfaceVariant)
            Text(
                stringResource(
                    when (line.level) {
                        Logger.Level.DEBUG -> Res.string.app_log_level_debug
                        Logger.Level.INFO -> Res.string.app_log_level_info
                        Logger.Level.WARN -> Res.string.app_log_level_warning
                        Logger.Level.ERROR -> Res.string.app_log_level_error
                    },
                ),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = when (line.level) {
                    Logger.Level.ERROR -> scheme.error
                    Logger.Level.WARN -> DesignColors.Accent
                    else -> scheme.onSurfaceVariant
                },
            )
            Text(
                line.trail,
                style = MaterialTheme.typography.labelSmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            line.message,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
            color = scheme.onSurface,
            maxLines = if (open) Int.MAX_VALUE else CLOSED_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/** `MM-dd HH:mm:ss` in the device's time zone: a log spans days. */
private fun logTime(epochMs: Long): String {
    val t = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    fun pad(n: Int) = n.toString().padStart(2, '0')
    return "${pad(t.month.number)}-${pad(t.day)} ${pad(t.hour)}:${pad(t.minute)}:${pad(t.second)}"
}

private const val CLOSED_LINES = 3
