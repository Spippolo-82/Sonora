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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.marks.MarkedItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_download
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.favorite_add
import io.ymusic.ui.resources.favorite_remove
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_start_radio
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.remove_from_queue
import io.ymusic.ui.resources.settings_swipe_left
import io.ymusic.ui.resources.settings_swipe_right
import io.ymusic.ui.resources.swipe_favorite
import io.ymusic.ui.resources.swipe_none
import io.ymusic.ui.server.errorText
import kotlinx.coroutines.flow.first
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

    /** Only a play queue's row offers it. */
    RemoveFromQueue("remove_from_queue", Res.string.remove_from_queue),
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
        RemoveFromQueue -> Symbols.Outlined.Delete
    }

    companion object {
        internal fun of(key: String) = entries.firstOrNull { it.key == key } ?: None
    }
}

/** The actions the settings give a swipe toward the end ([right]) and toward the start ([left]). */
internal data class SwipeSetting(val right: SwipeAction, val left: SwipeAction)

internal val LocalSwipeSetting = compositionLocalOf { SwipeSetting(SwipeAction.None, SwipeAction.None) }

/** The swipes of a play queue's rows. */
internal val LocalQueueSwipeSetting = compositionLocalOf { SwipeSetting(SwipeAction.RemoveFromQueue, SwipeAction.None) }

/**
 * A song row that runs the set swipe actions, where [actions] offers them: the row slides to show what it will do
 * and springs back once it has. [setting] names each swipe's action; [enabled] false holds the row still.
 */
@Composable
internal fun SwipeActionsRow(
    actions: Map<SwipeAction, () -> Unit>,
    modifier: Modifier = Modifier,
    setting: SwipeSetting = LocalSwipeSetting.current,
    enabled: Boolean = true,
    /** The song the Favorite swipe is about, for the swipe to say whether it gives the heart or takes it. */
    song: MarkedItem? = null,
    content: @Composable () -> Unit,
) {
    val right = actions[setting.right]
    val left = actions[setting.left]
    if (right == null && left == null) {
        Box(modifier) { content() }
        return
    }
    val state = rememberSwipeToDismissBoxState()
    val onRight by rememberUpdatedState(right)
    val onLeft by rememberUpdatedState(left)
    LaunchedEffect(state.settledValue) {
        when (state.settledValue) {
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
        gesturesEnabled = enabled,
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
                    Text(swipeLabel(action, song), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
        },
    ) {
        // Opaque, so the action under the row shows only where the row has slid away.
        Box(Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
    }
}

/** What the swipe under way will do; a heart's is read once, so it still says it while the row slides back. */
@Composable
private fun swipeLabel(action: SwipeAction, song: MarkedItem?): String {
    val graph = LocalPlayback.current?.graph
    if (action != SwipeAction.Favorite || song == null || graph == null) return stringResource(action.label)
    val liked by produceState<Boolean?>(null) {
        value = graph.marks.listed().first().of(song.copy(uri = graph.tracks.originOf(song.uri))).liked
    }
    return liked?.let { stringResource(if (it) Res.string.favorite_remove else Res.string.favorite_add) }.orEmpty()
}

/** [SwipeActionsRow] with the swipes [actions] has, and the heart of what they are about among them; null for none. */
@Composable
internal fun SwipeActionsRow(actions: ItemActions?, modifier: Modifier = Modifier, setting: SwipeSetting = LocalSwipeSetting.current, enabled: Boolean = true, content: @Composable () -> Unit) {
    val playback = LocalPlayback.current
    val snackbar = LocalSnackbar.current
    val mark = actions?.mark
    val swipe = actions?.swipe.orEmpty()
    val swipes = if (playback == null || mark == null || SwipeAction.Favorite in swipe) {
        swipe
    } else {
        swipe + (SwipeAction.Favorite to { playback.toggleLiked(mark) { snackbar(errorText(it).load()) } })
    }
    SwipeActionsRow(swipes, modifier, setting, enabled, mark?.let { MarkedItem(it, actions.liked) }, content)
}

/** The settings' choice of each swipe's action. */
@Composable
internal fun SwipeSettingsRows(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val right by remember(graph) { graph.settings.flow(AppSettings.swipeRight) }.collectAsStateWithLifecycle()
    val left by remember(graph) { graph.settings.flow(AppSettings.swipeLeft) }.collectAsStateWithLifecycle()
    val songChoices = SwipeAction.entries - SwipeAction.RemoveFromQueue
    ChoiceRow(Res.string.settings_swipe_right, SwipeAction.of(right), songChoices, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.swipeRight, it.key) }
    }
    ChoiceRow(Res.string.settings_swipe_left, SwipeAction.of(left), songChoices, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.swipeLeft, it.key) }
    }
}

/** The settings' choice of each swipe's action on a play queue's row. */
@Composable
internal fun QueueSwipeSettingsRows(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val right by remember(graph) { graph.settings.flow(AppSettings.queueSwipeRight) }.collectAsStateWithLifecycle()
    val left by remember(graph) { graph.settings.flow(AppSettings.queueSwipeLeft) }.collectAsStateWithLifecycle()
    ChoiceRow(Res.string.settings_swipe_right, SwipeAction.of(right), SwipeAction.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.queueSwipeRight, it.key) }
    }
    ChoiceRow(Res.string.settings_swipe_left, SwipeAction.of(left), SwipeAction.entries, { stringResource(it.label) }) {
        scope.launch { graph.settings.put(AppSettings.queueSwipeLeft, it.key) }
    }
}
