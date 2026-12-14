package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LinkedServiceSlot
import io.sonora.core.design.collectSlots
import io.ymusic.dynamicengine.yt.YtAccountInfo
import io.ymusic.ui.backup.backupCipher
import io.ymusic.ui.files.FolderLibraries
import io.ymusic.ui.files.FolderLibraryServer
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.account_sign_out
import io.ymusic.ui.resources.account_switch
import io.ymusic.ui.resources.backup_section
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.folder_rescan
import io.ymusic.ui.resources.folder_scan_failed
import io.ymusic.ui.resources.folder_scan_running
import io.ymusic.ui.resources.folder_songs
import io.ymusic.ui.resources.folder_unlisted
import io.ymusic.ui.resources.folder_unread
import io.ymusic.ui.resources.settings_section_devices
import io.ymusic.ui.resources.settings_youtube_sign_in
import io.ymusic.ui.resources.settings_youtube_sign_out_body
import io.ymusic.ui.resources.settings_youtube_sign_out_title
import io.ymusic.ui.resources.settings_youtube_signed_in
import io.ymusic.ui.resources.source_add_builtin
import io.ymusic.ui.resources.source_add_servers
import io.ymusic.ui.resources.source_add_title
import io.ymusic.ui.resources.source_add_turn_on
import io.ymusic.ui.resources.source_remove_server
import io.ymusic.ui.resources.sources_edit
import io.ymusic.ui.resources.sources_linked
import io.ymusic.ui.resources.sources_local_hint
import io.ymusic.ui.resources.sources_music
import io.ymusic.ui.resources.sources_open
import io.ymusic.ui.resources.sources_podcasts_hint
import io.ymusic.ui.resources.sources_remove_body
import io.ymusic.ui.resources.sources_remove_title
import io.ymusic.ui.resources.sources_server_home
import io.ymusic.ui.resources.sources_test
import io.ymusic.ui.resources.sources_test_ok
import io.ymusic.ui.resources.sources_youtube_signed_out
import io.ymusic.ui.resources.sync_section
import io.ymusic.ui.server.MusicServer
import io.ymusic.ui.server.ServerAccount
import io.ymusic.ui.server.ServerAccountForm
import io.ymusic.ui.server.ServerKind
import io.ymusic.ui.server.ServerSettings
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The YouTube account as the sources page shows and changes it; null for a guest build, which has no account. */
internal class YouTubeAccountControls(
    val signedIn: Boolean,
    val account: YtAccountInfo?,
    val onSignIn: () -> Unit,
    val onSwitch: () -> Unit,
    val onSignOut: () -> Unit,
)

/** Every source with its switch and its account, the music servers' settings, and the services Sonora reports to. */
@Composable
internal fun SourcesScreen(
    graph: AppGraph,
    sources: List<DrawerSource>,
    servers: List<ServerAccount>,
    youtube: YouTubeAccountControls?,
    onToggle: (String) -> Unit,
    onOpen: (String) -> Unit,
    onServerAdded: (ServerAccount) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var form by remember { mutableStateOf<ServerForm?>(null) }
    var acting by remember { mutableStateOf<DrawerSource?>(null) }
    var adding by remember { mutableStateOf(false) }
    NestedBackHandler(enabled = form != null) { form = null }

    form?.let { shown ->
        ServerAccountForm(
            graph.settings,
            editing = (shown as? ServerForm.Edit)?.account,
            onCancel = { form = null },
            newKind = (shown as? ServerForm.Add)?.kind,
        ) { account ->
            if (shown is ServerForm.Edit) {
                ServerSettings.update(graph.settings, account)
            } else {
                ServerSettings.save(graph.settings, account)
                ServerSettings.account(graph.settings)?.let(onServerAdded)
            }
            form = null
        }
        return
    }

    if (adding) {
        AddSourceSheet(
            builtIns = sources.filter { source ->
                (source.key == AppSource.YouTube.key && youtube?.signedIn == false) ||
                    (!source.active && servers.none { serverSourceKey(it) == source.key })
            },
            youtube = youtube,
            onPick = { kind ->
                adding = false
                form = ServerForm.Add(kind)
            },
            onPickBuiltIn = { source ->
                adding = false
                if (!source.active) onToggle(source.key)
                if (source.key == AppSource.YouTube.key && youtube?.signedIn == false) youtube.onSignIn() else onOpen(source.key)
            },
            onDismiss = { adding = false },
        )
    }

    acting?.let { source ->
        SourceActionsSheet(
            graph = graph,
            source = source,
            server = servers.firstOrNull { serverSourceKey(it) == source.key },
            youtube = youtube.takeIf { source.key == AppSource.YouTube.key },
            onOpen = {
                acting = null
                onOpen(source.key)
            },
            onEdit = { account ->
                acting = null
                form = ServerForm.Edit(ServerSettings.storedAccountById(graph.settings, account.id) ?: account)
            },
            onRemove = { account ->
                acting = null
                scope.launch { ServerSettings.remove(graph.settings, account.id) }
            },
            onDismiss = { acting = null },
        )
    }

    val scrollState = rememberScrollState()
    TrackScroll { scrollState.canScrollBackward }
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = DesignSpacing.SettingsSectionGap + LocalMiniPlayerInset.current)) {
        SettingsSection(Res.string.sources_music) {
            sources.forEach { source ->
                val server = servers.firstOrNull { serverSourceKey(it) == source.key }
                SourceSettingsRow(
                    badge = { DrawerSourceBadge(source, server) },
                    title = source.title,
                    subtitle = sourceStatus(source, server, youtube),
                    active = source.active,
                    onClick = { acting = source },
                    onToggle = { onToggle(source.key) },
                )
            }
            ActionRow(Symbols.Outlined.Add, stringResource(Res.string.source_add_title)) { adding = true }
        }
        SettingsSection(Res.string.sources_linked) {
            val linked by graph.core.uiExtensions.collectSlots<LinkedServiceSlot>()
            linked.forEach { it.Content() }
        }
        SettingsSection(Res.string.sync_section) {
            SyncRows(graph)
        }
        val connect = graph.accountLink.collectAsState().value
        if (graph.api != null && graph.exportSessionCookies != null && graph.confirmDeviceOwner != null && graph.scanQrCode != null) {
            SettingsSection(Res.string.settings_section_devices) {
                LinkDevicesRow(graph, signedIn = youtube?.signedIn == true, onLogin = youtube?.onSignIn ?: {})
            }
        } else if (connect != null) {
            SettingsSection(Res.string.settings_section_devices) {
                SendAccountsRow(graph, connect, signedIn = youtube?.signedIn == true)
                ReceiveAccountsRow(graph, connect)
            }
        }
        if (backupCipher != null && (graph.createDocument != null || graph.openDocument != null)) {
            SettingsSection(Res.string.backup_section) {
                BackupRows(graph, signedIn = youtube?.signedIn == true)
            }
        }
    }
}

private sealed interface ServerForm {
    data class Add(val kind: ServerKind) : ServerForm
    data class Edit(val account: ServerAccount) : ServerForm
}

@Composable
private fun sourceStatus(source: DrawerSource, server: ServerAccount?, youtube: YouTubeAccountControls?): String? = when {
    server != null -> listOfNotNull(
        server.kind.label,
        server.username.takeIf { it.isNotEmpty() },
        server.baseUrl.substringAfter("://").trimEnd('/'),
        stringResource(Res.string.sources_server_home).takeIf { server.mainUrl.isNotBlank() },
        if (server.kind == ServerKind.WebDav) folderScanStatus(server.id) else null,
    ).joinToString(" · ")
    source.key == AppSource.YouTube.key -> youtube?.let { yt ->
        val name = yt.account?.let { it.name ?: it.handle ?: it.email }
        when {
            !yt.signedIn -> stringResource(Res.string.sources_youtube_signed_out)
            name != null -> stringResource(Res.string.settings_youtube_signed_in, name)
            else -> null
        }
    }
    source.key == AppSource.Local.key -> stringResource(Res.string.sources_local_hint)
    source.key == AppSource.Podcasts.key -> stringResource(Res.string.sources_podcasts_hint)
    else -> source.subtitle
}

@Composable
private fun SourceSettingsRow(badge: @Composable () -> Unit, title: String, subtitle: String?, active: Boolean, onClick: () -> Unit, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = DesignSpacing.SettingsRowHorizontal, end = 8.dp, top = DesignSpacing.SettingsRowVertical, bottom = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badge()
        Column(Modifier.weight(1f)) {
            Text(title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = DesignSpacing.Space2),
                )
            }
        }
        CompactSwitch(active, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, tint: androidx.compose.ui.graphics.Color = DesignColors.Ink, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint)
        Text(title, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SourceActionsSheet(
    graph: AppGraph,
    source: DrawerSource,
    server: ServerAccount?,
    youtube: YouTubeAccountControls?,
    onOpen: () -> Unit,
    onEdit: (ServerAccount) -> Unit,
    onRemove: (ServerAccount) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var tested by remember { mutableStateOf<StringResource?>(null) }
    var testFailed by remember { mutableStateOf(false) }
    var confirmingRemove by remember { mutableStateOf(false) }
    var confirmingSignOut by remember { mutableStateOf(false) }

    if (confirmingRemove && server != null) {
        AppAlertDialog(
            onDismissRequest = { confirmingRemove = false },
            title = { Text(stringResource(Res.string.sources_remove_title, source.title)) },
            text = { Text(stringResource(Res.string.sources_remove_body)) },
            dismissButton = { TextButton(onClick = { confirmingRemove = false }) { Text(stringResource(Res.string.dialog_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    confirmingRemove = false
                    onRemove(server)
                }) { Text(stringResource(Res.string.source_remove_server)) }
            },
        )
    }
    if (confirmingSignOut && youtube != null) {
        AppAlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            title = { Text(stringResource(Res.string.settings_youtube_sign_out_title)) },
            text = { Text(stringResource(Res.string.settings_youtube_sign_out_body)) },
            dismissButton = { TextButton(onClick = { confirmingSignOut = false }) { Text(stringResource(Res.string.dialog_cancel)) } },
            confirmButton = {
                TextButton(onClick = {
                    confirmingSignOut = false
                    onDismiss()
                    youtube.onSignOut()
                }) { Text(stringResource(Res.string.account_sign_out)) }
            },
        )
    }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DesignColors.Surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DrawerSourceBadge(source, server, size = 48.dp)
                Column(Modifier.weight(1f)) {
                    Text(source.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    sourceStatus(source, server, youtube)?.let {
                        Text(it, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            SegmentedList(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsCardInset)) {
                ActionRow(Symbols.AutoMirrored.Outlined.OpenInNew, stringResource(Res.string.sources_open), onClick = onOpen)
                if (youtube != null) {
                    if (youtube.signedIn) {
                        ActionRow(Symbols.Outlined.Person, stringResource(Res.string.account_switch)) {
                            onDismiss()
                            youtube.onSwitch()
                        }
                        ActionRow(Symbols.AutoMirrored.Filled.ExitToApp, stringResource(Res.string.account_sign_out)) { confirmingSignOut = true }
                    } else {
                        ActionRow(Symbols.Outlined.AccountCircle, stringResource(Res.string.settings_youtube_sign_in)) {
                            onDismiss()
                            youtube.onSignIn()
                        }
                    }
                }
                if (server != null) {
                    ActionRow(Symbols.Outlined.Edit, stringResource(Res.string.sources_edit)) { onEdit(server) }
                    if (server.kind == ServerKind.WebDav) {
                        ActionRow(Symbols.Outlined.Folder, stringResource(Res.string.folder_rescan)) {
                            (MusicServer.create(server, graph.settings) as? FolderLibraryServer)?.rescan()
                        }
                    }
                    ActionRow(Symbols.Outlined.Refresh, stringResource(Res.string.sources_test)) {
                        if (testing) return@ActionRow
                        testing = true
                        tested = null
                        scope.launch {
                            try {
                                MusicServer.create(server, graph.settings).signIn()
                                tested = Res.string.sources_test_ok
                                testFailed = false
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                tested = errorText(e)
                                testFailed = true
                            } finally {
                                testing = false
                            }
                        }
                    }
                    ActionRow(Symbols.Outlined.DeleteOutline, stringResource(Res.string.source_remove_server), tint = MaterialTheme.colorScheme.error) {
                        confirmingRemove = true
                    }
                }
            }
            if (testing || tested != null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (testing) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            if (testFailed) Symbols.Outlined.CloudOff else Symbols.Outlined.CheckCircle,
                            null,
                            tint = if (testFailed) MaterialTheme.colorScheme.error else DesignColors.Accent,
                        )
                    }
                    tested?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
}

@Composable
private fun folderScanStatus(accountId: String): String? {
    val state = FolderLibraries.states.collectAsState().value[accountId] ?: return null
    return when {
        state.running -> stringResource(Res.string.folder_scan_running, state.found, state.read)
        state.failed != null -> stringResource(Res.string.folder_scan_failed, stringResource(errorText(state.failed)))
        state.tracks != null -> listOfNotNull(
            pluralStringResource(Res.plurals.folder_songs, state.tracks, state.tracks),
            pluralStringResource(Res.plurals.folder_unlisted, state.unlisted, state.unlisted).takeIf { state.unlisted > 0 },
            pluralStringResource(Res.plurals.folder_unread, state.unread, state.unread).takeIf { state.unread > 0 },
        ).joinToString(" · ")
        else -> null
    }
}

/** Every kind of source that can be added, each with its logo: the music servers, then Sonora's own sources that are off or signed out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSourceSheet(
    builtIns: List<DrawerSource>,
    youtube: YouTubeAccountControls?,
    onPick: (ServerKind) -> Unit,
    onPickBuiltIn: (DrawerSource) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DesignColors.Surface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(Res.string.source_add_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            AddSourceHeading(Res.string.source_add_servers)
            SegmentedList(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsCardInset)) {
                ServerKind.entries.forEach { kind ->
                    AddSourceRow({ SourceBadge(kind.brand, kind.icon, BadgeFamily.Server) }, kind.label, null) { onPick(kind) }
                }
            }
            if (builtIns.isNotEmpty()) {
                AddSourceHeading(Res.string.source_add_builtin)
                SegmentedList(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.SettingsCardInset)) {
                    builtIns.forEach { source ->
                        val signIn = source.key == AppSource.YouTube.key && youtube?.signedIn == false
                        val hint = stringResource(if (signIn) Res.string.settings_youtube_sign_in else Res.string.source_add_turn_on)
                        AddSourceRow({ DrawerSourceBadge(source, null) }, source.title, hint) { onPickBuiltIn(source) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddSourceHeading(text: StringResource) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge.copy(color = DesignColors.Accent),
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun AddSourceRow(badge: @Composable () -> Unit, title: String, hint: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badge()
        Column {
            Text(title, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
            if (hint != null) Text(hint, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary))
        }
    }
}
