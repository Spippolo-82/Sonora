package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.dialog_save
import io.ymusic.ui.resources.server_name
import io.ymusic.ui.resources.server_name_hint
import io.ymusic.ui.resources.shell_more
import io.ymusic.ui.resources.shell_tab_home
import io.ymusic.ui.resources.shell_tab_library
import io.ymusic.ui.resources.shell_tab_search
import io.ymusic.ui.resources.source_add_server
import io.ymusic.ui.resources.source_local
import io.ymusic.ui.resources.source_pick
import io.ymusic.ui.resources.source_podcasts
import io.ymusic.ui.resources.source_remove_server
import io.ymusic.ui.resources.source_rename_server
import io.ymusic.ui.resources.source_server
import io.ymusic.ui.resources.source_youtube
import io.ymusic.ui.resources.update_check
import io.ymusic.ui.server.ServerAccount
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Where Home, Library and Search draw from, picked in the app bar's title. [key] is persisted. */
enum class AppSource(val key: String, val label: StringResource, val icon: ImageVector) {
    YouTube("youtube", Res.string.source_youtube, Symbols.Outlined.OndemandVideo),
    Local("local", Res.string.source_local, Symbols.Outlined.PhoneAndroid),
    Server("server", Res.string.source_server, Symbols.Outlined.CloudQueue),
    Podcasts("podcasts", Res.string.source_podcasts, Symbols.Outlined.Podcasts),
    ;

    companion object {
        fun of(key: String): AppSource? = entries.firstOrNull { it.key == key }
    }
}

/** The source's pages; [More] is every other page, which the phone lists in its menu and the bar leaves out. */
enum class ShellTab(val label: StringResource, val icon: ImageVector) {
    Home(Res.string.shell_tab_home, Symbols.Outlined.Home),
    Library(Res.string.shell_tab_library, Symbols.Outlined.LibraryMusic),
    Search(Res.string.shell_tab_search, Symbols.Outlined.Search),
    More(Res.string.shell_more, Symbols.Outlined.MoreHoriz),
}

/** A server source's page; the server section shows the one its tab picked. */
enum class ServerPage { Home, Library, Search }

/** The podcasts source's page: the latest episodes, the subscriptions, or the directory search. */
enum class PodcastTab { Home, Library, Search }

/** The sections a source's Home and Library open. */
internal fun homeSection(source: AppSource, guest: Boolean): AppSection = when (source) {
    AppSource.YouTube -> AppSection.Discover
    AppSource.Local -> if (guest) AppSection.Library else AppSection.LocalHome
    AppSource.Server -> AppSection.Server
    AppSource.Podcasts -> AppSection.Podcasts
}

internal fun librarySection(source: AppSource): AppSection = when (source) {
    AppSource.YouTube -> AppSection.YtLibrary
    AppSource.Local -> AppSection.Library
    AppSource.Server -> AppSection.Server
    AppSource.Podcasts -> AppSection.Podcasts
}

/** The sections More lists: everything but the ones the sources' pages open. */
internal fun moreSections(listed: List<AppSection>): List<AppSection> =
    listed.filter { it != AppSection.Discover && it != AppSection.Library && it != AppSection.Server && it != AppSection.Podcasts && it != AppSection.More }

/** Material 3 Expressive's short navigation bar: a pill behind the selected icon, the label under it. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ShellBottomBar(
    selected: ShellTab?,
    onSelect: (ShellTab) -> Unit,
    third: AppSection?,
    thirdSelected: Boolean,
    onThird: (AppSection) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = ShortNavigationBarItemDefaults.colors(
        selectedIconColor = scheme.onPrimaryContainer,
        selectedTextColorTopIconPosition = DesignColors.Accent,
        unselectedIconColor = DesignColors.InkSecondary,
        unselectedTextColor = DesignColors.InkSecondary,
        selectedIndicatorColor = scheme.primaryContainer,
    )

    @Composable
    fun Item(icon: ImageVector, label: StringResource, isSelected: Boolean, onClick: () -> Unit) {
        ShortNavigationBarItem(
            selected = isSelected,
            onClick = onClick,
            icon = { Icon(icon, contentDescription = null) },
            label = { Text(stringResource(label), maxLines = 1, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
            colors = colors,
        )
    }
    ShortNavigationBar(containerColor = DesignColors.SurfaceDim, windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
        listOf(ShellTab.Home, ShellTab.Library).forEach { tab ->
            Item(tab.icon, tab.label, !thirdSelected && selected == tab) { onSelect(tab) }
        }
        if (third != null) Item(third.icon, third.label, thirdSelected) { onThird(third) }
    }
}

/** The bottom bar's third button: the stored page, else Play again, else the menu's first page. */
internal fun bottomBarSection(stored: String, sections: List<AppSection>): AppSection? =
    sections.firstOrNull { it.key == stored } ?: sections.firstOrNull { it == AppSection.PlayAgain } ?: sections.firstOrNull()

/** The app bar's title on a source's pages: the source's name, which opens the source picker. */
@Composable
internal fun SourceTitle(source: AppSource, server: ServerAccount?, servers: List<ServerAccount>, onClick: () -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.DropdownList, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            sourceTitle(source, server, servers),
            style = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Icon(Symbols.Default.KeyboardArrowDown, stringResource(Res.string.source_pick), tint = DesignColors.InkSecondary)
    }
}

/** What the source is called in the title and the rail: a server's own name or host, else the source's name. */
@Composable
internal fun sourceTitle(source: AppSource, server: ServerAccount?, servers: List<ServerAccount>): String =
    if (source == AppSource.Server && server != null) serverName(server, servers) else stringResource(source.label)

/** The name the user gave the server, else its host, with its port and path only where another server shares it. */
private fun serverName(server: ServerAccount, servers: List<ServerAccount>): String {
    if (server.name.isNotBlank()) return server.name
    val address = server.baseUrl.substringAfter("://").trimEnd('/')
    val host = address.substringBefore('/').substringBefore(':')
    return if (servers.count { it.baseUrl.substringAfter("://").substringBefore('/').substringBefore(':') == host } > 1) address else host
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourcePickerSheet(
    current: AppSource,
    servers: List<ServerAccount>,
    activeServer: ServerAccount?,
    showLocal: Boolean,
    onPick: (AppSource) -> Unit,
    onPickServer: (ServerAccount) -> Unit,
    onAddServer: () -> Unit,
    onRemoveServer: (ServerAccount) -> Unit,
    onRenameServer: (ServerAccount, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf<ServerAccount?>(null) }
    renaming?.let { server ->
        ServerNameDialog(server, onDismiss = { renaming = null }) { name ->
            renaming = null
            onRenameServer(server, name)
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DesignColors.Surface) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(Res.string.source_pick),
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SheetRow(AppSource.YouTube.icon, stringResource(AppSource.YouTube.label), null, current == AppSource.YouTube, { onPick(AppSource.YouTube) })
            if (showLocal) {
                SheetRow(AppSource.Local.icon, stringResource(AppSource.Local.label), null, current == AppSource.Local, { onPick(AppSource.Local) })
            }
            SheetRow(AppSource.Podcasts.icon, stringResource(AppSource.Podcasts.label), null, current == AppSource.Podcasts, { onPick(AppSource.Podcasts) })
            servers.forEach { server ->
                SheetRow(
                    icon = AppSource.Server.icon,
                    title = serverName(server, servers),
                    subtitle = listOfNotNull(
                        server.kind.label,
                        server.username,
                        server.baseUrl.substringAfter("://").trimEnd('/').takeIf { server.name.isNotBlank() },
                    ).joinToString(" · "),
                    selected = current == AppSource.Server && server.id == activeServer?.id,
                    onClick = { onPickServer(server) },
                    trailing = {
                        IconButton(onClick = { renaming = server }) {
                            Icon(Symbols.Outlined.Edit, stringResource(Res.string.source_rename_server), tint = DesignColors.InkSecondary)
                        }
                        IconButton(onClick = { onRemoveServer(server) }) {
                            Icon(Symbols.Outlined.DeleteOutline, stringResource(Res.string.source_remove_server), tint = DesignColors.InkSecondary)
                        }
                    },
                )
            }
            SheetRow(Symbols.Outlined.Add, stringResource(Res.string.source_add_server), null, selected = false, onClick = onAddServer)
        }
    }
}

/** Names a server; an empty name shows its address again. */
@Composable
private fun ServerNameDialog(server: ServerAccount, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(server.id) { mutableStateOf(server.name) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onSave(name.trim()) }) { Text(stringResource(Res.string.dialog_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_cancel)) } },
        title = { Text(stringResource(Res.string.source_rename_server)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.server_name)) },
                    placeholder = { Text(server.baseUrl.substringAfter("://").trimEnd('/')) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(Res.string.server_name_hint), style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary))
            }
        },
    )
}

@Composable
private fun SheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, tint = if (selected) DesignColors.Accent else DesignColors.Ink)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (selected) DesignColors.Accent else DesignColors.Ink),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(subtitle, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) Icon(Symbols.Default.Check, null, tint = DesignColors.Accent, modifier = Modifier.size(20.dp))
        trailing?.invoke() ?: Spacer(Modifier.width(12.dp))
    }
}

/** More: every page that isn't a source's, as a plain list. */
@Composable
internal fun MoreScreen(sections: List<AppSection>, onSelect: (AppSection) -> Unit, onCheckUpdate: (() -> Unit)?) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = DesignSpacing.Space16, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
    ) {
        sections.groupBy { it.group }.values.forEach { group ->
            SegmentedList {
                group.forEach { section ->
                    SheetRow(section.icon, stringResource(section.label), null, selected = false, onClick = { onSelect(section) })
                }
            }
        }
        if (onCheckUpdate != null) {
            SegmentedList {
                SheetRow(Symbols.Outlined.SystemUpdate, stringResource(Res.string.update_check), null, selected = false, onClick = onCheckUpdate)
            }
        }
        Spacer(Modifier.padding(bottom = LocalMiniPlayerInset.current))
    }
}
