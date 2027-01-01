package io.ymusic.ui.server

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerPlaylist
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ChoiceRow
import io.ymusic.ui.DialogPrimaryButton
import io.ymusic.ui.PageLoadingIndicator
import io.ymusic.ui.SettingRow
import io.ymusic.ui.ToggleRow
import io.ymusic.ui.resolve
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.n_songs
import io.ymusic.ui.resources.smart_downloads
import io.ymusic.ui.resources.smart_downloads_favorites
import io.ymusic.ui.resources.smart_downloads_favorites_hint
import io.ymusic.ui.resources.smart_downloads_hint
import io.ymusic.ui.resources.smart_downloads_hint_playlists
import io.ymusic.ui.resources.smart_downloads_limit
import io.ymusic.ui.resources.smart_downloads_limit_gb
import io.ymusic.ui.resources.smart_downloads_no_limit
import io.ymusic.ui.resources.smart_downloads_no_playlists
import io.ymusic.ui.resources.smart_downloads_playlists
import io.ymusic.ui.resources.smart_downloads_playlists_count
import io.ymusic.ui.resources.smart_downloads_wifi
import io.ymusic.ui.resources.smart_downloads_wifi_hint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val LimitChoices = listOf("1", "2", "5", "10", "20", "0")

/** Smart downloads' switch and, while it is on, what it keeps and under which limits; only with a server added. */
@Composable
internal fun SmartDownloadRows(graph: AppGraph) {
    val account by remember(graph) { graph.servers.accountFlow() }.collectAsStateWithLifecycle(graph.servers.account())
    val current = account ?: return
    val scope = rememberCoroutineScope()
    val on by remember(graph) { graph.settings.flow(AppSettings.smartDownloads) }.collectAsStateWithLifecycle()
    val favorites = remember(graph, current) { graph.servers.create(current).listsFavoriteSongs }
    ToggleRow(graph, AppSettings.smartDownloads, Res.string.smart_downloads, if (favorites) Res.string.smart_downloads_hint else Res.string.smart_downloads_hint_playlists)
    if (!on) return
    if (favorites) ToggleRow(graph, AppSettings.smartDownloadsFavorites, Res.string.smart_downloads_favorites, Res.string.smart_downloads_favorites_hint)
    val chosen by remember(graph) { graph.settings.flow(AppSettings.smartDownloadsPlaylists) }.collectAsStateWithLifecycle()
    val count = remember(chosen, current) { SmartDownloads.chosenPlaylists(graph.settings, current).size }
    var picking by remember { mutableStateOf(false) }
    SettingRow(
        stringResource(Res.string.smart_downloads_playlists),
        if (count == 0) stringResource(Res.string.smart_downloads_no_playlists) else pluralStringResource(Res.plurals.smart_downloads_playlists_count, count, count),
    ) { picking = true }
    if (picking) PlaylistPicker(graph, current) { picking = false }
    val limit by remember(graph) { graph.settings.flow(AppSettings.smartDownloadsLimitGb) }.collectAsStateWithLifecycle()
    ChoiceRow(
        Res.string.smart_downloads_limit,
        LimitChoices.firstOrNull { it == limit } ?: AppSettings.smartDownloadsLimitGb.default,
        LimitChoices,
        { if (it == "0") stringResource(Res.string.smart_downloads_no_limit) else stringResource(Res.string.smart_downloads_limit_gb, it) },
    ) { scope.launch { graph.settings.put(AppSettings.smartDownloadsLimitGb, it) } }
    ToggleRow(graph, AppSettings.smartDownloadsWifiOnly, Res.string.smart_downloads_wifi, Res.string.smart_downloads_wifi_hint)
}

@Composable
private fun PlaylistPicker(graph: AppGraph, account: ServerAccount, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var playlists by remember { mutableStateOf<List<ServerPlaylist>?>(null) }
    var failure by remember { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(account) {
        try {
            playlists = graph.servers.create(account).playlists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("smart-downloads")?.log(kmpcommon.log.Logger.Level.WARN, "the server's playlists could not be listed", e)
            failure = e
        }
    }
    val stored by remember(graph) { graph.settings.flow(AppSettings.smartDownloadsPlaylists) }.collectAsStateWithLifecycle()
    val chosen = remember(stored) { stored.split(',').filter { it.isNotBlank() }.toSet() }
    fun toggle(id: String) {
        val key = account.id + "/" + id
        val next = if (key in chosen) chosen - key else chosen + key
        scope.launch { graph.settings.put(AppSettings.smartDownloadsPlaylists, next.joinToString(",")) }
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { DialogPrimaryButton(stringResource(Res.string.dialog_ok), onClick = onDismiss) },
        title = { Text(stringResource(Res.string.smart_downloads_playlists)) },
        text = {
            val list = playlists
            when {
                failure != null -> Text(errorText(failure!!).resolve())
                list == null -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                else -> Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { playlist ->
                        val checked = account.id + "/" + playlist.id in chosen
                        Row(
                            Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { toggle(playlist.id) }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked, onCheckedChange = { toggle(playlist.id) })
                            Column(Modifier.weight(1f)) {
                                Text(playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    pluralStringResource(Res.plurals.n_songs, playlist.songCount, playlist.songCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}
