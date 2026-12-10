package io.ymusic.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.a11y_collapsed
import io.ymusic.ui.resources.a11y_expanded
import io.ymusic.ui.resources.app_name
import io.ymusic.ui.resources.drawer_manage_servers
import io.ymusic.ui.resources.drawer_playlists
import io.ymusic.ui.resources.drawer_sources
import io.ymusic.ui.resources.settings_youtube_sign_in
import io.ymusic.ui.resources.source_add_server
import io.ymusic.ui.resources.update_check
import org.jetbrains.compose.resources.stringResource

/** One source in the menu: [key] is what [AppSettings.activeSources] stores (youtube, local, podcasts, server:<id>). */
internal data class DrawerSource(
    val key: String,
    val icon: ImageVector,
    val title: String,
    val subtitle: String?,
    val active: Boolean,
    val current: Boolean,
)

/** A playlist the menu lists, from whichever source holds it. */
internal class DrawerPlaylist(val key: String, val name: String, val icon: ImageVector, val sourceIcon: ImageVector, val onOpen: () -> Unit)

/** The parsed [AppSettings.activeSources]; empty means every source is on. */
internal fun activeSourceKeys(stored: String): Set<String> = stored.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

/** [all] with [key] switched; never switches the last source off. */
internal fun toggledSources(stored: String, all: List<String>, key: String): String {
    val on = activeSourceKeys(stored).filter { it in all }.ifEmpty { all }.toMutableSet()
    if (key in on) {
        if (on.size == 1) return stored
        on.remove(key)
    } else {
        on.add(key)
    }
    return if (on.containsAll(all)) "" else all.filter { it in on }.joinToString(",")
}

/**
 * The phone's menu, on Rufin's lines: the sources (a tap shows one, its box keeps it among the active ones), the
 * active sources' playlists, then every other page.
 */
@Composable
internal fun SourceDrawer(
    sources: List<DrawerSource>,
    onPick: (DrawerSource) -> Unit,
    onToggle: (DrawerSource) -> Unit,
    onManageServers: (() -> Unit)?,
    onAddServer: () -> Unit,
    onYouTubeSignIn: (() -> Unit)?,
    sourcesOpen: Boolean,
    onSourcesOpen: (Boolean) -> Unit,
    playlists: List<DrawerPlaylist>,
    sections: List<AppSection>,
    /** The blocks and pages in the order they show, by [drawerOrder]'s keys. */
    order: List<String>,
    section: AppSection,
    onSection: (AppSection) -> Unit,
    onCheckUpdate: (() -> Unit)?,
) {
    ModalDrawerSheet(
        drawerContainerColor = DesignColors.Surface,
        modifier = Modifier.width(320.dp).fillMaxHeight(),
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            Row(Modifier.padding(start = 24.dp, end = 16.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppLogo(28.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(Res.string.app_name), style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = DesignColors.Ink))
            }
            // A divider wherever a block starts after something, and where pages follow a block.
            var previousWasPage: Boolean? = null
            order.forEach { key ->
                when (key) {
                    DrawerSourcesKey -> {
                        if (previousWasPage != null) DrawerDivider()
                        DrawerSourcesBlock(sources, sourcesOpen, onSourcesOpen) {
                            sources.forEach { source -> SourceRow(source, { onPick(source) }, { onToggle(source) }) }
                            onYouTubeSignIn?.let { DrawerLinkRow(Symbols.Outlined.AccountCircle, stringResource(Res.string.settings_youtube_sign_in), it) }
                            DrawerLinkRow(Symbols.Outlined.Add, stringResource(Res.string.source_add_server), onAddServer)
                            onManageServers?.let { DrawerLinkRow(Symbols.Outlined.Edit, stringResource(Res.string.drawer_manage_servers), it) }
                        }
                        previousWasPage = false
                    }
                    DrawerPlaylistsKey -> if (playlists.isNotEmpty()) {
                        if (previousWasPage != null) DrawerDivider()
                        DrawerHeading(stringResource(Res.string.drawer_playlists))
                        playlists.forEach { playlist -> PlaylistRow(playlist) }
                        previousWasPage = false
                    }
                    else -> sections.firstOrNull { it.key == key }?.let { entry ->
                        if (previousWasPage == false) DrawerDivider()
                        DrawerItem(entry, active = entry == section) { onSection(entry) }
                        previousWasPage = true
                    }
                }
            }
            onCheckUpdate?.let { DrawerRow(Symbols.Outlined.SystemUpdate, stringResource(Res.string.update_check), false, null, 20.dp, it) }
            Spacer(Modifier.height(LocalMiniPlayerInset.current))
        }
    }
}

@Composable
internal fun DrawerHeading(text: String) {
    Text(
        text,
        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DesignColors.Accent),
        modifier = Modifier.padding(start = 28.dp, end = 24.dp, top = 12.dp, bottom = 6.dp).semantics { heading() },
    )
}

/** The sources' heading, which folds [content] away; folded, it names the source shown. */
@Composable
internal fun DrawerSourcesBlock(sources: List<DrawerSource>, open: Boolean, onOpen: (Boolean) -> Unit, content: @Composable () -> Unit) {
    val rotation by animateFloatAsState(if (open) 180f else 0f)
    val state = stringResource(if (open) Res.string.a11y_expanded else Res.string.a11y_collapsed)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(CircleShape)
            .clickable(role = Role.Button) { onOpen(!open) }
            .semantics {
                heading()
                stateDescription = state
            }
            .heightIn(min = 40.dp).padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.drawer_sources),
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = DesignColors.Accent),
        )
        val current = sources.firstOrNull { it.current }
        Text(
            if (!open && current != null) current.title else "",
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = DesignColors.InkSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(Symbols.Default.ExpandMore, null, Modifier.size(20.dp).rotate(rotation), tint = DesignColors.InkSecondary)
    }
    AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        Column { content() }
    }
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(color = DesignColors.Divider, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
}

@Composable
internal fun SourceRow(source: DrawerSource, onPick: () -> Unit, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (source.current) scheme.onPrimaryContainer else DesignColors.Ink
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp)
            .clip(CircleShape)
            .background(if (source.current) scheme.primaryContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onPick)
            .semantics { selected = source.current }
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(source.icon, null, Modifier.size(DrawerIconSize), tint = if (source.active) ink else DesignColors.InkFaint)
        Column(Modifier.weight(1f)) {
            Text(
                source.title,
                style = TextStyle(
                    fontSize = 14.5.sp,
                    fontWeight = if (source.current) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (source.active) ink else DesignColors.InkSecondary,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            source.subtitle?.let {
                Text(it, style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        CompactSwitch(source.active) { onToggle() }
    }
}

@Composable
internal fun DrawerLinkRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, Modifier.size(DrawerIconSize), tint = DesignColors.InkSecondary)
        Text(label, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = DesignColors.InkSecondary))
    }
}

@Composable
private fun PlaylistRow(playlist: DrawerPlaylist) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(CircleShape).clickable(role = Role.Button, onClick = playlist.onOpen)
            .heightIn(min = 48.dp).padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).background(DesignColors.Placeholder),
            contentAlignment = Alignment.Center,
        ) {
            Icon(playlist.icon, null, Modifier.size(18.dp), tint = DesignColors.InkSecondary)
        }
        Text(
            playlist.name,
            style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = DesignColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(playlist.sourceIcon, null, Modifier.size(16.dp), tint = DesignColors.InkFaint)
    }
}

internal fun serverSourceKey(account: io.ymusic.ui.server.ServerAccount): String = "server:${account.id}"

/** The playlists of the active server and of this device, reloaded whenever [reloadKey] changes (the menu opening). */
@Composable
internal fun rememberDrawerPlaylists(
    graph: AppGraph,
    coordinator: PlaybackCoordinator,
    server: io.ymusic.ui.server.ServerAccount?,
    local: Boolean,
    reloadKey: Any?,
    onOpenServer: () -> Unit,
    onOpenLocal: (Long, String) -> Unit,
): List<DrawerPlaylist> {
    val store = graph.mediaStore.takeIf { local }
    val serverLists by produceState(emptyList<io.ymusic.ui.server.ServerPlaylist>(), server, reloadKey) {
        val account = server ?: return@produceState
        value = try {
            io.ymusic.ui.server.MusicServer.create(account, graph.settings).playlists()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            graph.logger?.fork("drawer-playlists")?.log(kmpcommon.log.Logger.Level.WARN, "the server's playlists failed to load", e)
            emptyList()
        }
    }
    val localLists by produceState(emptyList<io.ymusic.mediastore.model.Playlist>(), store, reloadKey) {
        value = store?.playlists().orEmpty()
    }
    return buildList {
        serverLists.forEach { playlist ->
            add(
                DrawerPlaylist(
                    "s:${playlist.id}",
                    playlist.name,
                    if (playlist.smart) Symbols.Default.AutoAwesome else Symbols.AutoMirrored.Outlined.QueueMusic,
                    AppSource.Server.icon,
                ) {
                    coordinator.serverReveal.value = ServerReveal.Playlist(playlist)
                    onOpenServer()
                },
            )
        }
        localLists.forEach { playlist ->
            add(
                DrawerPlaylist("l:${playlist.id}", playlist.name, Symbols.AutoMirrored.Outlined.QueueMusic, AppSource.Local.icon) {
                    onOpenLocal(playlist.id, playlist.name)
                },
            )
        }
    }
}
