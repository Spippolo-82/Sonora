package io.sonora.ui.content

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.StringSetting
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppSource
import io.ymusic.ui.LibrarySource
import io.ymusic.ui.LocalScrollHost
import io.ymusic.ui.SearchKind
import io.ymusic.ui.chromeControlFill
import io.ymusic.ui.chromeTone
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.content_music
import io.ymusic.ui.resources.content_video
import io.ymusic.ui.resources.source_podcasts
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** [AppSettings.uiLayout] value of the Home and Library split by [ContentType]. */
internal const val LAYOUT_BY_CONTENT = "beta"

internal const val LAYOUT_CLASSIC = "classic"

/**
 * A kind of content the Home and the Library show one at a time. A new kind (audiobooks) is an entry here, the
 * sources that hold it in [forType] and its Home.
 */
internal enum class ContentType(val key: String, val label: StringResource, val icon: ImageVector) {
    Music("music", Res.string.content_music, Symbols.Outlined.MusicNote),
    Video("video", Res.string.content_video, SearchKind.Videos.icon),
    Podcasts("podcasts", Res.string.source_podcasts, AppSource.Podcasts.icon),
}

private val MusicKinds = setOf(SearchKind.Playlists, SearchKind.Albums, SearchKind.Artists, SearchKind.Songs)

/** What this source holds of [type], null when nothing: YouTube's lists and any source's list of videos are Video. */
internal fun LibrarySource.forType(type: ContentType): LibrarySource? {
    val youtube = key == AppSource.YouTube.key
    val podcasts = key == AppSource.Podcasts.key
    val kept = when (type) {
        ContentType.Music -> if (podcasts) emptySet() else kinds intersect MusicKinds
        ContentType.Video -> emptySet()
        ContentType.Podcasts -> if (podcasts) kinds else emptySet()
    }
    val lists = when (type) {
        ContentType.Music -> if (youtube || podcasts) emptyList() else extras.filter { it.shape != SearchKind.Videos }
        ContentType.Video -> if (youtube) extras else extras.filter { it.shape == SearchKind.Videos }
        ContentType.Podcasts -> if (podcasts) extras else emptyList()
    }
    if (kept.isEmpty() && lists.isEmpty()) return null
    return LibrarySource(key, icon, label, kept, actions, lists, favorites, withMarked, markedKinds.takeIf { type == ContentType.Music }.orEmpty(), edits, load)
}

/**
 * [content] for the type picked among [types], under the bar that picks it; the pick is kept in [setting]. With one
 * type there is no bar, with none [content] gets null. [inBar] when the app bar shows the picker itself, as a wide
 * window does with [ContentTypeBarInline].
 */
@Composable
internal fun ContentTypePages(
    settings: SettingsStore,
    setting: StringSetting,
    types: List<ContentType>,
    inBar: Boolean = false,
    content: @Composable (ContentType?) -> Unit,
) {
    if (types.size < 2) {
        content(types.singleOrNull())
        return
    }
    val stored by remember(settings, setting) { settings.flow(setting) }.collectAsStateWithLifecycle()
    val picked = types.firstOrNull { it.key == stored } ?: types.first()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        if (!inBar) ContentTypeBar(types, picked) { scope.launch { settings.put(setting, it.key) } }
        key(picked) { content(picked) }
    }
}

/** The picker of [ContentTypePages] at its buttons' own width, for the app bar of a wide window. */
@Composable
internal fun ContentTypeBarInline(settings: SettingsStore, setting: StringSetting, types: List<ContentType>) {
    val stored by remember(settings, setting) { settings.flow(setting) }.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    ContentTypeButtons(types, types.firstOrNull { it.key == stored } ?: types.first(), Modifier.width(132.dp)) { scope.launch { settings.put(setting, it.key) } }
}

@Composable
internal fun ContentTypeBar(types: List<ContentType>, picked: ContentType, onPick: (ContentType) -> Unit) {
    val host = LocalScrollHost.current
    // One layer with the app bar above it: the page's tint at its top, the lifted tone once scrolled.
    val tone = if (host == null) Color.Unspecified else chromeTone(host.scrolled, host.tint)
    Box(Modifier.fillMaxWidth().background(tone).padding(horizontal = 16.dp, vertical = 4.dp)) {
        ContentTypeButtons(types, picked, null, onPick)
    }
}

/** The connected buttons: each [button] wide, or sharing the row's width without one. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContentTypeButtons(types: List<ContentType>, picked: ContentType, button: Modifier?, onPick: (ContentType) -> Unit) {
    val fill = chromeControlFill()
    Row(
        if (button == null) Modifier.fillMaxWidth() else Modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        types.forEachIndexed { index, type ->
            ToggleButton(
                checked = type == picked,
                onCheckedChange = { onPick(type) },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    types.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = (button ?: Modifier.weight(1f)).semantics { role = Role.RadioButton },
                colors = ToggleButtonDefaults.colors(containerColor = fill),
            ) {
                Icon(type.icon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(type.label), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
