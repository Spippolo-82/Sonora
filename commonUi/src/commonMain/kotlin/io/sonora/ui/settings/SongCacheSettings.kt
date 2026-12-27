package io.sonora.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.settingsHighlight
import io.sonora.core.spi.StreamCacheFeature
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.ListTileTitleStyle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.IntSetting
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.SettingsSection
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.download_size_gb
import io.ymusic.ui.resources.download_size_mb
import io.ymusic.ui.resources.settings_player_cache_off
import io.ymusic.ui.resources.song_cache_hint
import io.ymusic.ui.resources.song_cache_section
import io.ymusic.ui.resources.song_cache_server
import io.ymusic.ui.resources.song_cache_summary
import io.ymusic.ui.resources.song_cache_youtube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToLong

private val SizesMb = listOf(0, 128, 256, 512, 1_024, 2_048, 5_120, 10_240)

/** Settings › Storage: how much the songs played from servers and from YouTube may take. [revision] moves when a cache changed size, [change] runs what does it. */
@Composable
internal fun SongCacheSettings(graph: AppGraph, streams: StreamCacheFeature?, revision: Int, change: (suspend () -> Unit) -> Unit) {
    val youtube = graph.playerCache
    if (streams == null && youtube == null) return
    SettingsSection(Res.string.song_cache_section) {
        streams?.let { cache ->
            CacheLimitRow(graph, Res.string.song_cache_server, AppSettings.streamCacheMaxMb, cache.savedBytes, revision, cache::usedBytes, cache::setLimit, change)
        }
        youtube?.let { cache ->
            val saved = remember(cache) { cache.stats?.hitBytes ?: MutableStateFlow(0L) }
            CacheLimitRow(graph, Res.string.song_cache_youtube, AppSettings.playerCacheMaxMb, saved, revision, cache.blobs::totalSize, cache.blobs::setMaxSize, change)
        }
        Text(
            stringResource(Res.string.song_cache_hint),
            style = ListTileSupportingStyle,
            modifier = Modifier.padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        )
    }
}

@Composable
private fun CacheLimitRow(
    graph: AppGraph,
    title: StringResource,
    limit: IntSetting,
    savedBytes: StateFlow<Long>,
    revision: Int,
    usedBytes: () -> Long,
    setLimit: (Long) -> Unit,
    change: (suspend () -> Unit) -> Unit,
) {
    val limitMb by remember(graph, limit) { graph.settings.flow(limit) }.collectAsStateWithLifecycle()
    val saved by savedBytes.collectAsStateWithLifecycle()
    var used by remember { mutableLongStateOf(0L) }
    LaunchedEffect(saved, revision) { used = withContext(Dispatchers.IO) { usedBytes() } }
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .settingsHighlight(stringResource(title))
            .clickable { open = true }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = ListTileTitleStyle)
            Text(
                stringResource(Res.string.song_cache_summary, cacheSizeLabel(used), cacheSizeLabel(saved)),
                style = ListTileSupportingStyle,
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
        }
        Box {
            Text(limitLabel(limitMb), style = ListTileSupportingStyle)
            AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                SizesMb.forEach { mb ->
                    DropdownMenuItem(
                        text = { Text(limitLabel(mb)) },
                        onClick = {
                            open = false
                            change {
                                graph.settings.put(limit, mb)
                                withContext(Dispatchers.IO) { setLimit(mb * 1024L * 1024L) }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun limitLabel(mb: Int): String =
    if (mb > 0) cacheSizeLabel(mb * 1024L * 1024L) else stringResource(Res.string.settings_player_cache_off)

/** Binary units, like the size choices: "2 GB", "1.4 GB", "512 MB". */
@Composable
internal fun cacheSizeLabel(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    if (mb < 1024) return stringResource(Res.string.download_size_mb, mb.roundToLong().toString())
    val tenths = (mb / 1024 * 10).roundToLong()
    val gb = if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
    return stringResource(Res.string.download_size_gb, gb)
}
