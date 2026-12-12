package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.sync_12h
import io.ymusic.ui.resources.sync_6h
import io.ymusic.ui.resources.sync_daily
import io.ymusic.ui.resources.sync_last_days
import io.ymusic.ui.resources.sync_last_hours
import io.ymusic.ui.resources.sync_last_minutes
import io.ymusic.ui.resources.sync_last_never
import io.ymusic.ui.resources.sync_last_now
import io.ymusic.ui.resources.sync_mode
import io.ymusic.ui.resources.sync_mode_interval
import io.ymusic.ui.resources.sync_mode_interval_hint
import io.ymusic.ui.resources.sync_mode_manual
import io.ymusic.ui.resources.sync_mode_manual_hint
import io.ymusic.ui.resources.sync_mode_open
import io.ymusic.ui.resources.sync_mode_open_hint
import io.ymusic.ui.resources.sync_now
import io.ymusic.ui.resources.sync_now_hint
import io.ymusic.ui.resources.sync_running
import io.ymusic.ui.resources.sync_weekly
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

/** Sources and accounts › Sync: a "Sync now" row with when it last ran, and when pages fetch fresh content. */
@Composable
internal fun SyncRows(graph: AppGraph) {
    val running by graph.sync.running.collectAsState()
    val last by remember(graph) { graph.settings.flow(AppSettings.syncLast) }.collectAsState()
    val interval by remember(graph) { graph.settings.flow(AppSettings.syncInterval) }.collectAsState()
    val modeKey by remember(graph) { graph.settings.flow(AppSettings.syncMode) }.collectAsState()
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = Clock.System.now().toEpochMilliseconds()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !running, role = Role.Button) { graph.sync.syncNow() }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.sync_now), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
            Text(
                if (running) stringResource(Res.string.sync_running) else lastSyncText(last.toLongOrNull(), now),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
            Text(
                stringResource(Res.string.sync_now_hint),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkMuted),
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
        }
        if (running) {
            PageLoadingIndicator(Modifier.size(28.dp))
        } else {
            Icon(Symbols.Outlined.Refresh, contentDescription = null, tint = DesignColors.Ink)
        }
    }
    val mode = SyncMode.of(modeKey)
    Column(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical)) {
        Text(stringResource(Res.string.sync_mode), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
        ChipRow {
            SyncMode.entries.forEach { option ->
                AppChip(label = stringResource(option.label()), selected = option == mode) {
                    scope.launch { graph.settings.put(AppSettings.syncMode, option.key) }
                }
            }
        }
        if (mode == SyncMode.Interval) {
            ChipRow {
                val current = SyncInterval.of(interval)
                SyncInterval.entries.forEach { option ->
                    AppChip(label = stringResource(option.label()), selected = option == current) {
                        scope.launch { graph.settings.put(AppSettings.syncInterval, option.key) }
                    }
                }
            }
        }
        Text(
            stringResource(mode.hint()),
            style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
            modifier = Modifier.padding(top = DesignSpacing.Space8),
        )
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        Modifier.padding(top = DesignSpacing.Space8),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) { content() }
}

private fun SyncMode.label() = when (this) {
    SyncMode.OnOpen -> Res.string.sync_mode_open
    SyncMode.Interval -> Res.string.sync_mode_interval
    SyncMode.Manual -> Res.string.sync_mode_manual
}

private fun SyncMode.hint() = when (this) {
    SyncMode.OnOpen -> Res.string.sync_mode_open_hint
    SyncMode.Interval -> Res.string.sync_mode_interval_hint
    SyncMode.Manual -> Res.string.sync_mode_manual_hint
}

private fun SyncInterval.label() = when (this) {
    SyncInterval.SixHours -> Res.string.sync_6h
    SyncInterval.TwelveHours -> Res.string.sync_12h
    SyncInterval.Daily -> Res.string.sync_daily
    SyncInterval.Weekly -> Res.string.sync_weekly
}

@Composable
private fun lastSyncText(lastMs: Long?, nowMs: Long): String {
    if (lastMs == null) return stringResource(Res.string.sync_last_never)
    val minutes = ((nowMs - lastMs) / 60_000).coerceAtLeast(0).toInt()
    return when {
        minutes < 1 -> stringResource(Res.string.sync_last_now)
        minutes < 60 -> pluralStringResource(Res.plurals.sync_last_minutes, minutes, minutes)
        minutes < 24 * 60 -> pluralStringResource(Res.plurals.sync_last_hours, minutes / 60, minutes / 60)
        else -> pluralStringResource(Res.plurals.sync_last_days, minutes / (24 * 60), minutes / (24 * 60))
    }
}
