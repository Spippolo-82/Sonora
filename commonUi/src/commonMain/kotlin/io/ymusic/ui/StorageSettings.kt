package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.StreamCacheFeature
import io.sonora.ui.settings.SongCacheSettings
import io.sonora.ui.settings.cacheSizeLabel
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.ListTileTitleStyle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.storage_app_parts
import io.ymusic.ui.resources.storage_clear
import io.ymusic.ui.resources.storage_clear_all
import io.ymusic.ui.resources.storage_downloads
import io.ymusic.ui.resources.storage_files
import io.ymusic.ui.resources.storage_hint_downloads
import io.ymusic.ui.resources.storage_history
import io.ymusic.ui.resources.storage_images
import io.ymusic.ui.resources.storage_library
import io.ymusic.ui.resources.storage_logs
import io.ymusic.ui.resources.storage_other
import io.ymusic.ui.resources.storage_player_cache
import io.ymusic.ui.resources.storage_size_kb
import io.ymusic.ui.resources.storage_stream_cache
import io.ymusic.ui.resources.storage_title
import io.ymusic.ui.resources.storage_total
import io.ymusic.ui.resources.storage_updates
import io.ymusic.ui.resources.storage_web_cache
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.errorCode

/** Settings › Storage: the limits of the song caches, what the app's own files take by kind, and the caches that can be emptied. */
@Composable
internal fun StorageSettings(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val log = remember(graph) { graph.logger?.fork("storage") }
    val showSnackbar = LocalSnackbar.current
    var usage by remember { mutableStateOf<List<StorageUsage>?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var clearing by remember { mutableStateOf(false) }
    LaunchedEffect(revision) { usage = graph.measureStorage?.invoke() }
    val streams by remember(graph) { graph.core.features.observe<StreamCacheFeature>() }.collectAsStateWithLifecycle(null)

    val cleaners = remember(graph, streams) {
        buildMap<StorageCategory, suspend () -> Unit> {
            graph.playerCache?.let { cache ->
                put(StorageCategory.PlayerCache) {
                    withContext(Dispatchers.IO) {
                        val limitMb = graph.settings.flow(AppSettings.playerCacheMaxMb).value
                        cache.blobs.setMaxSize(0)
                        cache.blobs.setMaxSize(limitMb * 1024L * 1024L)
                    }
                }
            }
            streams?.let { cache -> put(StorageCategory.StreamCache) { withContext(Dispatchers.IO) { cache.clear() } } }
            graph.clearImageCaches?.let { put(StorageCategory.Images, it) }
        }
    }

    fun change(work: suspend () -> Unit) {
        if (clearing) return
        clearing = true
        scope.launch {
            try {
                work()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "changing a cache failed", e)
                showSnackbar(errorText(e.errorCode() ?: "E98001").load())
            } finally {
                clearing = false
                revision++
            }
        }
    }

    fun clear(categories: Collection<StorageCategory>) = change { categories.forEach { cleaners[it]?.invoke() } }

    SongCacheSettings(graph, streams, revision, ::change)
    if (graph.measureStorage == null) return
    val shown = usage
    val inset = Modifier.padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical)
    SettingsSection(Res.string.storage_title) {
        if (shown == null) {
            Row(inset, verticalAlignment = Alignment.CenterVertically) { PageLoadingIndicator() }
            return@SettingsSection
        }
        Column(inset) {
            Text(
                stringResource(Res.string.storage_total, cacheSizeLabel(shown.sumOf { it.bytes })),
                style = ListTileTitleStyle,
            )
            Text(
                stringResource(Res.string.storage_hint_downloads),
                style = ListTileSupportingStyle,
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
        }
        shown.sortedByDescending { it.bytes }.forEach { item ->
            val clean = cleaners[item.category]
            Row(
                Modifier.fillMaxWidth().padding(start = DesignSpacing.SettingsRowHorizontal, end = DesignSpacing.Space8, top = DesignSpacing.Space8, bottom = DesignSpacing.Space8),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(item.category.label()),
                        style = ListTileTitleStyle,
                    )
                    Text(
                        pluralStringResource(Res.plurals.storage_files, item.files, item.files),
                        style = ListTileSupportingStyle,
                        modifier = Modifier.padding(top = DesignSpacing.Space2),
                    )
                }
                Text(storageSizeLabel(item.bytes), style = ListTileSupportingStyle)
                if (clean != null) {
                    ActionIcon(
                        Symbols.Outlined.DeleteOutline,
                        stringResource(Res.string.storage_clear, stringResource(item.category.label())),
                        enabled = !clearing && item.bytes > 0,
                        onClick = { clear(listOf(item.category)) },
                    )
                } else {
                    Spacer(Modifier.width(40.dp))
                }
            }
        }
        if (cleaners.isNotEmpty()) {
            Column(inset.padding(top = DesignSpacing.Space8)) {
                AccentButton(
                    stringResource(Res.string.storage_clear_all),
                    enabled = !clearing && shown.any { it.category in cleaners && it.bytes > 0 },
                ) { clear(cleaners.keys) }
            }
        }
    }
}

@Composable
private fun storageSizeLabel(bytes: Long): String =
    if (bytes < 1024L * 1024L) stringResource(Res.string.storage_size_kb, ((bytes + 1023) / 1024).toString()) else cacheSizeLabel(bytes)

private fun StorageCategory.label(): StringResource = when (this) {
    StorageCategory.PlayerCache -> Res.string.storage_player_cache
    StorageCategory.StreamCache -> Res.string.storage_stream_cache
    StorageCategory.Images -> Res.string.storage_images
    StorageCategory.WebCache -> Res.string.storage_web_cache
    StorageCategory.Library -> Res.string.storage_library
    StorageCategory.History -> Res.string.storage_history
    StorageCategory.Downloads -> Res.string.storage_downloads
    StorageCategory.Logs -> Res.string.storage_logs
    StorageCategory.AppParts -> Res.string.storage_app_parts
    StorageCategory.Updates -> Res.string.storage_updates
    StorageCategory.Other -> Res.string.storage_other
}
