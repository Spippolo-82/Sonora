package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.widgets.ArrangeDetails
import io.sonora.ui.widgets.ArrangeOptionLine
import io.sonora.ui.widgets.ArrangeSheet
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ConnectedChoice
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.arrangeToggled
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.player_action_in_menu
import io.ymusic.ui.resources.player_action_in_row
import io.ymusic.ui.resources.player_action_youtube_video
import io.ymusic.ui.resources.settings_player_actions
import io.ymusic.ui.resources.settings_player_actions_hint
import io.ymusic.ui.stored
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The buttons the user arranges: the queue always closes the row, so it is not among them. */
private val Arrangeable = PlayerAction.entries.filter { it != PlayerAction.Queue }

/** Customization's "Action buttons": each one's order, whether it shows, and whether it sits in the row or in ⋯. */
@Composable
internal fun PlayerActionsSheet(graph: AppGraph, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val stored by remember(graph) { graph.settings.flow(AppSettings.playerActions) }.collectAsStateWithLifecycle()
    val menuStored by remember(graph) { graph.settings.flow(AppSettings.playerActionsInMenu) }.collectAsStateWithLifecycle()
    val list = remember(stored) { arrangeToggled(stored, Arrangeable) { it.key } }
    val menu = remember(menuStored) { inMenu(menuStored) }
    var expanded by remember { mutableStateOf<PlayerAction?>(null) }
    val rowLabel = stringResource(Res.string.player_action_in_row)
    val menuLabel = stringResource(Res.string.player_action_in_menu)
    fun place(action: PlayerAction, toMenu: Boolean) {
        val next = if (toMenu) menu + action else menu - action
        scope.launch { graph.settings.put(AppSettings.playerActionsInMenu, next.joinToString(",") { it.key }) }
    }
    ArrangeSheet(
        title = stringResource(Res.string.settings_player_actions),
        entries = list,
        key = { it.item.key },
        shown = { it.on },
        withShown = { entry, on -> entry.copy(on = on) },
        onChange = { next -> scope.launch { graph.settings.put(AppSettings.playerActions, next.stored { it.key }) } },
        onDismiss = onDismiss,
        hint = stringResource(Res.string.settings_player_actions_hint),
        onReset = {
            scope.launch {
                graph.settings.put(AppSettings.playerActions, AppSettings.playerActions.default)
                graph.settings.put(AppSettings.playerActionsInMenu, AppSettings.playerActionsInMenu.default)
            }
        },
        icon = { it.item.painter },
        subline = { entry ->
            val action = entry.item
            Column {
                if (action == PlayerAction.Quality) {
                    Text(
                        stringResource(Res.string.player_action_youtube_video),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (entry.on && action != PlayerAction.Devices) {
                    ArrangeOptionLine(if (action in menu) menuLabel else rowLabel, expanded == action) {
                        expanded = if (expanded == action) null else action
                    }
                }
            }
        },
        details = { entry ->
            val action = entry.item
            if (entry.on && expanded == action && action != PlayerAction.Devices) {
                ArrangeDetails {
                    ConnectedChoice(
                        listOf(false, true),
                        action in menu,
                        { if (it) menuLabel else rowLabel },
                        Modifier.fillMaxWidth(),
                        PaddingValues(horizontal = 8.dp),
                    ) { place(action, it) }
                }
            }
        },
    ) { entry -> stringResource(entry.item.label) }
}
