package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.settings_swipe_left
import io.ymusic.ui.resources.settings_swipe_right
import io.ymusic.ui.resources.swipe_favorite
import io.ymusic.ui.resources.swipe_none
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What a swipe on a song row can do; [key] is its stored name. */
enum class SwipeAction(val key: String, internal val label: StringResource) {
    None("none", Res.string.swipe_none),
    PlayNext("play_next", Res.string.queue_next),
    AddToQueue("add_to_queue", Res.string.queue_last),
    Favorite("favorite", Res.string.swipe_favorite),
    AddToPlaylist("add_to_playlist", Res.string.menu_add_to_playlist),
    Download("download", Res.string.cd_download),
    Radio("radio", Res.string.menu_start_radio),
    Share("share", Res.string.cd_share),
    ;

    internal val icon: ImageVector get() = when (this) {
        None -> Symbols.Default.Close
        PlayNext -> Symbols.AutoMirrored.Filled.PlaylistPlay
        AddToQueue -> Symbols.AutoMirrored.Outlined.QueueMusic
        Favorite -> Symbols.Filled.Favorite
        AddToPlaylist -> Symbols.AutoMirrored.Outlined.PlaylistAdd
        Download -> Symbols.Default.Download
        Radio -> Symbols.Outlined.Radio
        Share -> Symbols.Outlined.Share
    }

    companion object {
        internal fun of(key: String) = entries.firstOrNull { it.key == key } ?: None
    }
}

/** The actions the settings give a swipe toward the end ([right]) and toward the start ([left]). */
internal data class SwipeSetting(val right: SwipeAction, val left: SwipeAction)

internal val LocalSwipeSetting = compositionLocalOf { SwipeSetting(SwipeAction.None, SwipeAction.None) }

/**
 * A song row that runs the set swipe actions, where [actions] offers them: the row slides to show what it will do
 * and springs back once it has.
 */
@Composable
internal fun SwipeActionsRow(actions: Map<SwipeAction, () -> Unit>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val setting = LocalSwipeSetting.current
    val right = actions[setting.right]
    val left = actions[setting.left]
    if (right == null && left == null) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState()
    val onRight by rememberUpdatedState(right)
    val onLeft by rememberUpdatedState(left)
    LaunchedEffect(state.currentValue) {
        when (state.currentValue) {
            SwipeToDismissBoxValue.StartToEnd -> onRight?.invoke()
            SwipeToDismissBoxValue.EndToStart -> onLeft?.invoke()
            SwipeToDismissBoxValue.Settled -> return@LaunchedEffect
        }
        state.reset()
    }
    SwipeToDismissBox(
        state,
        modifier = modifier,
        enableDismissFromStartToEnd = right != null,
        enableDismissFromEndToStart = left != null,
        backgroundContent = {
            val toEnd = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            val action = when (state.dismissDirection) {
                SwipeToDismissBoxValue.StartToEnd -> setting.right
                SwipeToDismissBoxValue.EndToStart -> setting.left
                SwipeToDismissBoxValue.Settled -> null
            } ?: return@SwipeToDismissBox
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer).padding(horizontal = 24.dp),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(action.icon, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(stringResource(action.label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        },
    ) {
        // Opaque, so the action under the row shows only where the row has slid away.
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

/** The settings' choice of each swipe's action. */
@Composable
internal fun SwipeSettingsRows(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val right by remember(graph) { graph.settings.flow(AppSettings.swipeRight) }.collectAsStateWithLifecycle()
    val left by remember(graph) { graph.settings.flow(AppSettings.swipeLeft) }.collectAsStateWithLifecycle()
    ChoiceRow(Res.string.settings_swipe_right, SwipeAction.of(right), SwipeAction.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.swipeRight, it.key) }
    }
    ChoiceRow(Res.string.settings_swipe_left, SwipeAction.of(left), SwipeAction.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.swipeLeft, it.key) }
    }
}
