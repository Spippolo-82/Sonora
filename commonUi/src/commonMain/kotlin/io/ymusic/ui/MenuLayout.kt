package io.ymusic.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.StringSetting
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.auto.Toggled
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.drawer_playlists
import io.ymusic.ui.resources.drawer_sources
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_play_single
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.settings_menu_drawer
import io.ymusic.ui.resources.settings_menu_drawer_hint
import io.ymusic.ui.resources.settings_menu_song
import io.ymusic.ui.resources.settings_menu_song_hint
import io.ymusic.ui.resources.settings_menu_video
import io.ymusic.ui.resources.settings_menu_video_hint
import io.ymusic.ui.resources.settings_quick_download
import io.ymusic.ui.resources.settings_share
import io.ymusic.ui.resources.settings_share_hint
import io.ymusic.ui.resources.sound_reset
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The song actions the song menu lets the user hide and order. */
internal val SongMenuActions = listOf(
    SwipeAction.PlayNext,
    SwipeAction.AddToQueue,
    SwipeAction.AddToPlaylist,
    SwipeAction.Download,
    SwipeAction.Radio,
    SwipeAction.Share,
)

/** The entries of a YouTube video's menu the user can hide and order. */
enum class VideoMenuAction(val key: String, internal val label: StringResource, internal val icon: ImageVector) {
    PlaySingle("play_single", Res.string.menu_play_single, Symbols.Default.PlayArrow),
    Radio("radio", Res.string.menu_start_radio, Symbols.Outlined.Radio),
    PlayNext("play_next", Res.string.queue_next, Symbols.AutoMirrored.Filled.PlaylistPlay),
    AddToQueue("add_to_queue", Res.string.queue_last, Symbols.AutoMirrored.Outlined.QueueMusic),
    AddToPlaylist("add_to_playlist", Res.string.menu_add_to_playlist, Symbols.AutoMirrored.Outlined.PlaylistAdd),
    Download("download", Res.string.cd_download, Symbols.Default.Download),
    Share("share", Res.string.cd_share, Symbols.Outlined.Share),
    QuickDownload("quick_download", Res.string.settings_quick_download, Symbols.Outlined.FileDownload),
}

/** The side menu's blocks that are not a page. */
internal const val DrawerSourcesKey = "sources"
internal const val DrawerPlaylistsKey = "playlists"

/** Entries that always show: without them the menu, or the way back to these settings, would be gone. */
private val DrawerLocked = setOf(DrawerSourcesKey, AppSection.Settings.key)

/** [all] as [stored] arranges them: its keys in order, `-` before a hidden one; one it does not name joins at the end, shown. */
internal fun <T> arrangeToggled(stored: String, all: List<T>, key: (T) -> String): List<Toggled<T>> {
    val listed = stored.split(',').filter { it.isNotBlank() }.mapNotNull { token ->
        all.firstOrNull { key(it) == token.removePrefix("-") }?.let { Toggled<T>(it, !token.startsWith('-')) }
    }.distinctBy { it.item }
    return listed + all.filter { item -> listed.none { it.item == item } }.map { Toggled<T>(it, true) }
}

internal fun <T> List<Toggled<T>>.stored(key: (T) -> String) = joinToString(",") { (if (it.on) "" else "-") + key(it.item) }

/** The side menu's entries, in the user's order, hidden ones left out: [DrawerSourcesKey], [DrawerPlaylistsKey] and each page's key. */
internal fun drawerOrder(stored: String, sections: List<AppSection>): List<String> =
    arrangeToggled(stored, listOf(DrawerSourcesKey, DrawerPlaylistsKey) + sections.map { it.key }) { it }
        .filter { it.on || it.item in DrawerLocked }
        .map { it.item }

/** [sections] in the user's order, hidden ones left out. */
internal fun arrangedSections(stored: String, sections: List<AppSection>): List<AppSection> =
    drawerOrder(stored, sections).mapNotNull { key -> sections.firstOrNull { it.key == key } }

/** The song menu's common actions as the user set them. */
internal val LocalSongMenu = staticCompositionLocalOf { SongMenuActions.map { Toggled(it, true) } }

/** A YouTube video menu's entries as the user set them. */
internal val LocalVideoMenu = staticCompositionLocalOf { VideoMenuAction.entries.map { Toggled(it, true) } }

/**
 * The entries as the menu shows them: hidden common actions left out, the others in the user's order across the
 * places they take; every other entry keeps its place.
 */
@Composable
internal fun ItemActions.arranged(): List<Pair<String, () -> Unit>> = when {
    videoKinds.isNotEmpty() -> entries.arrangedBy(videoKinds, LocalVideoMenu.current)
    kinds.isNotEmpty() -> entries.arrangedBy(kinds, LocalSongMenu.current)
    else -> entries
}

private fun <T> List<Pair<String, () -> Unit>>.arrangedBy(kinds: Map<String, T>, layout: List<Toggled<T>>): List<Pair<String, () -> Unit>> {
    val rank = layout.withIndex().associate { it.value.item to it.index }
    val hidden = layout.filter { !it.on }.map { it.item }.toSet()
    val kept = filter { kinds[it.first] !in hidden }
    val known = kept.filter { it.first in kinds }.sortedBy { rank[kinds[it.first]] ?: Int.MAX_VALUE }
    var next = 0
    return kept.map { if (it.first in kinds) known[next++] else it }
}

/** The settings rows that open the song menu's and the side menu's editors. */
@Composable
internal fun MenuSettingsRows(graph: AppGraph, sections: List<AppSection>) {
    var editing by remember { mutableStateOf<StringSetting?>(null) }
    SettingsLinkRow(Res.string.settings_menu_song, Res.string.settings_menu_song_hint) { editing = AppSettings.songMenu }
    SettingsLinkRow(Res.string.settings_menu_video, Res.string.settings_menu_video_hint) { editing = AppSettings.videoMenu }
    SettingsLinkRow(Res.string.settings_menu_drawer, Res.string.settings_menu_drawer_hint) { editing = AppSettings.drawerLayout }
    if (remember(graph) { graph.core.features.get<io.sonora.core.spi.ShareFeature>() } != null) {
        ToggleRow(graph, AppSettings.shareEnabled, Res.string.settings_share, Res.string.settings_share_hint)
    }
    when (editing) {
        AppSettings.songMenu -> MenuLayoutDialog(
            graph,
            AppSettings.songMenu,
            Res.string.settings_menu_song,
            SongMenuActions,
            key = { it.key },
            locked = { false },
            icon = { rememberVectorPainter(it.icon) },
            label = { stringResource(it.label) },
        ) { editing = null }
        AppSettings.videoMenu -> MenuLayoutDialog(
            graph,
            AppSettings.videoMenu,
            Res.string.settings_menu_video,
            VideoMenuAction.entries,
            key = { it.key },
            locked = { false },
            icon = { rememberVectorPainter(it.icon) },
            label = { stringResource(it.label) },
        ) { editing = null }
        AppSettings.drawerLayout -> MenuLayoutDialog(
            graph,
            AppSettings.drawerLayout,
            Res.string.settings_menu_drawer,
            listOf(DrawerSourcesKey, DrawerPlaylistsKey) + sections.map { it.key },
            key = { it },
            locked = { it in DrawerLocked },
            icon = { key -> rememberVectorPainter(drawerIcon(key, sections)) },
            label = { key -> drawerLabel(key, sections) },
        ) { editing = null }
        else -> Unit
    }
}

private fun drawerIcon(key: String, sections: List<AppSection>): ImageVector = when (key) {
    DrawerSourcesKey -> Symbols.Outlined.CloudQueue
    DrawerPlaylistsKey -> Symbols.AutoMirrored.Outlined.QueueMusic
    else -> sections.first { it.key == key }.icon
}

@Composable
private fun drawerLabel(key: String, sections: List<AppSection>): String = stringResource(
    when (key) {
        DrawerSourcesKey -> Res.string.drawer_sources
        DrawerPlaylistsKey -> Res.string.drawer_playlists
        else -> sections.first { it.key == key }.label
    },
)

@Composable
internal fun <T> MenuLayoutDialog(
    graph: AppGraph,
    setting: StringSetting,
    title: StringResource,
    all: List<T>,
    key: (T) -> String,
    locked: (T) -> Boolean,
    icon: @Composable (T) -> Painter,
    label: @Composable (T) -> String,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(setting) }.collectAsStateWithLifecycle()
    val list = remember(stored, all) { arrangeToggled(stored, all, key) }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.dialog_ok)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { graph.settings.put(setting, setting.default) } }) { Text(stringResource(Res.string.sound_reset)) }
        },
        title = { Text(stringResource(title)) },
        text = {
            ReorderableChecklist(
                entries = list,
                key = { key(it.item) },
                shown = { it.on || locked(it.item) },
                withShown = { entry, on -> entry.copy(on = on) },
                onChange = { next -> scope.launch { graph.settings.put(setting, next.stored(key)) } },
                locked = { locked(it.item) },
            ) { entry ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon(entry.item), null, Modifier.size(20.dp), tint = DesignColors.InkSecondary)
                    Spacer(Modifier.width(12.dp))
                    Text(label(entry.item), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        },
    )
}

/** A settings row: its title over [hint]; a tap runs [onClick]. */
@Composable
internal fun SettingsLinkRow(title: StringResource, hint: StringResource, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
    ) {
        Text(stringResource(title), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
        Text(
            stringResource(hint),
            style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
            modifier = Modifier.padding(top = DesignSpacing.Space2),
        )
    }
}
