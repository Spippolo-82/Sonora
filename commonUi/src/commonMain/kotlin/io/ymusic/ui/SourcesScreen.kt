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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.core.design.LinkedServiceSlot
import io.sonora.core.design.collectSlots
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.sonora.ui.server.HomeWifiNotice
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileSupportingStyle
import io.sonora.ui.widgets.SonoraSheet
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
import io.ymusic.ui.resources.sources_local_hint_computer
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
    openAdd: Boolean = false,
    onAddOpened: () -> Unit = {},
    request: androidx.compose.runtime.MutableState<io.sonora.ui.settings.search.SettingsTarget?>? = null,
) {
    val scope = rememberCoroutineScope()
    var form by remember { mutableStateOf<ServerForm?>(null) }
    val asked = request?.value
    LaunchedEffect(asked) {
        when (asked) {
            is io.sonora.ui.settings.search.SettingsTarget.Server -> {
                form = servers.firstOrNull { it.id == asked.accountId }?.let { ServerForm.Edit(graph.servers.storedAccountById(it.id) ?: it) }
                request.value = null
            }
            is io.sonora.ui.settings.search.SettingsTarget.Sources -> {
                form = null
                request.value = null
            }
            else -> Unit
        }
    }
    var acting by remember { mutableStateOf<DrawerSource?>(null) }
    var adding by remember { mutableStateOf(false) }
    LaunchedEffect(openAdd) {
        if (openAdd) {
            adding = true
            onAddOpened()
        }
    }
    NestedBackHandler(enabled = form != null) { form = null }

    form?.let { shown ->
        ServerAccountForm(
            graph,
            editing = (shown as? ServerForm.Edit)?.account,
            onCancel = { form = null },
            newKind = (shown as? ServerForm.Add)?.kind,
        ) { account ->
            if (shown is ServerForm.Edit) {
                graph.servers.update(account)
            } else {
                graph.servers.save(account)
                graph.servers.account()?.let(onServerAdded)
            }
            form = null
        }
        return
    }

    if (adding) {
        AddSourceSheet(
            builtIns = sources.filter { source ->
                (AppSource.onYouTubeAccount(source.key) && youtube?.signedIn == false) ||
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
                if (AppSource.onYouTubeAccount(source.key) && youtube?.signedIn == false) youtube.onSignIn() else onOpen(source.key)
            },
            onDismiss = { adding = false },
        )
    }

    acting?.let { source ->
        SourceActionsSheet(
            graph = graph,
            source = source,
            server = servers.firstOrNull { serverSourceKey(it) == source.key },
            youtube = youtube.takeIf { AppSource.onYouTubeAccount(source.key) },
            onOpen = {
                acting = null
                onOpen(source.key)
            },
            onEdit = { account ->
                acting = null
                form = ServerForm.Edit(graph.servers.storedAccountById(account.id) ?: account)
            },
            onRemove = { account ->
                acting = null
                scope.launch { graph.servers.remove(account.id) }
            },
            onDismiss = { acting = null },
        )
    }

    val scrollState = rememberScrollState()
    TrackScroll { scrollState.canScrollBackward }
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(bottom = DesignSpacing.SettingsSectionGap + LocalMiniPlayerInset.current)) {
        HomeWifiNotice(graph.servers)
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
        val linked by graph.core.uiExtensions.collectSlots<LinkedServiceSlot>()
        if (linked.isNotEmpty()) {
            SettingsSection(Res.string.sources_linked) { linked.forEach { it.Content() } }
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
    AppSource.onYouTubeAccount(source.key) -> youtube?.let { yt ->
        val name = yt.account?.let { it.name ?: it.handle ?: it.email }
        when {
            !yt.signedIn -> stringResource(Res.string.sources_youtube_signed_out)
            name != null -> stringResource(Res.string.settings_youtube_signed_in, name)
            else -> null
        }
    }
    source.key == AppSource.Local.key -> stringResource(if (!desktopLayoutHole) Res.string.sources_local_hint else Res.string.sources_local_hint_computer)
    source.key == AppSource.Podcasts.key -> stringResource(Res.string.sources_podcasts_hint)
    else -> source.subtitle
}

@Composable
private fun SourceSettingsRow(badge: @Composable () -> Unit, title: String, subtitle: String?, active: Boolean, onClick: () -> Unit, onToggle: () -> Unit) {
    ListTile(title, supporting = subtitle, lead = badge, trailing = { CompactSwitch(active, label = title) { onToggle() } }, onClick = onClick)
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, tint: androidx.compose.ui.graphics.Color = DesignColors.Ink, onClick: () -> Unit) {
    ListTile(
        title,
        modifier = Modifier.semantics { role = Role.Button },
        lead = { Icon(icon, null, Modifier.padding(horizontal = 8.dp), tint = tint) },
        titleColor = tint,
        onClick = onClick,
    )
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
    var tested by remember { mutableStateOf<UiText?>(null) }
    var testFailed by remember { mutableStateOf(false) }
    var confirmingRemove by remember { mutableStateOf(false) }
    var confirmingSignOut by remember { mutableStateOf(false) }

    if (confirmingRemove && server != null) {
        AppAlertDialog(
            onDismissRequest = { confirmingRemove = false },
            title = { Text(stringResource(Res.string.sources_remove_title, source.title)) },
            text = { Text(stringResource(Res.string.sources_remove_body)) },
            dismissButton = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = { confirmingRemove = false }) },
            confirmButton = {
                DialogPrimaryButton(stringResource(Res.string.source_remove_server), onClick = {
                    confirmingRemove = false
                    onRemove(server)
                })
            },
        )
    }
    if (confirmingSignOut && youtube != null) {
        AppAlertDialog(
            onDismissRequest = { confirmingSignOut = false },
            title = { Text(stringResource(Res.string.settings_youtube_sign_out_title)) },
            text = { Text(stringResource(Res.string.settings_youtube_sign_out_body)) },
            dismissButton = { DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = { confirmingSignOut = false }) },
            confirmButton = {
                DialogPrimaryButton(stringResource(Res.string.account_sign_out), onClick = {
                    confirmingSignOut = false
                    onDismiss()
                    youtube.onSignOut()
                })
            },
        )
    }

    SonoraSheet(onDismiss = onDismiss) {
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
                        Text(it, style = ListTileSupportingStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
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
                            (graph.servers.create(server) as? FolderLibraryServer)?.rescan()
                        }
                    }
                    ActionRow(Symbols.Outlined.Refresh, stringResource(Res.string.sources_test)) {
                        if (testing) return@ActionRow
                        testing = true
                        tested = null
                        scope.launch {
                            try {
                                graph.servers.create(server).signIn()
                                tested = UiText.Resource(Res.string.sources_test_ok)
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
                        PageLoadingIndicator(Modifier.size(18.dp))
                    } else {
                        Icon(
                            if (testFailed) Symbols.Outlined.CloudOff else Symbols.Outlined.CheckCircle,
                            null,
                            tint = if (testFailed) MaterialTheme.colorScheme.error else DesignColors.Accent,
                        )
                    }
                    tested?.let { Text(it.resolve(), style = MaterialTheme.typography.bodyMedium) }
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
        state.failed != null -> stringResource(Res.string.folder_scan_failed, errorText(state.failed).resolve())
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
    SonoraSheet(onDismiss = onDismiss) {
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
                        val signIn = AppSource.onYouTubeAccount(source.key) && youtube?.signedIn == false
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
            if (hint != null) Text(hint, style = ListTileSupportingStyle)
        }
    }
}
