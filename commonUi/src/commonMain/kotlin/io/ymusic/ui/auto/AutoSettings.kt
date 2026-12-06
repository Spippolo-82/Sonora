package io.ymusic.ui.auto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.AppAlertDialog
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_move_down
import io.ymusic.ui.resources.cd_move_up
import io.ymusic.ui.resources.dialog_ok
import io.ymusic.ui.resources.settings_auto_home
import io.ymusic.ui.resources.settings_auto_tabs
import io.ymusic.ui.resources.settings_auto_tabs_hint
import io.ymusic.ui.resources.settings_auto_voice
import io.ymusic.ui.resources.settings_auto_voice_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The Android Auto settings: which tabs and Home shelves the car shows, and where voice requests look. */
@Composable
internal fun AutoSettingsRows(graph: AppGraph) {
    val settings = graph.settings
    val version by remember(settings) { AutoConfig.changes(settings) }.collectAsStateWithLifecycle(null)
    val tabs = remember(version) { AutoConfig.tabs(settings) }
    val home = remember(version) { AutoConfig.homeSections(settings) }
    val voice = remember(version) { AutoConfig.voiceSources(settings) }
    OrderedChoiceRow(settings, Res.string.settings_auto_tabs, Res.string.settings_auto_tabs_hint, tabs, AutoConfig::putTabs)
    OrderedChoiceRow(settings, Res.string.settings_auto_home, null, home, AutoConfig::putHomeSections)
    OrderedChoiceRow(settings, Res.string.settings_auto_voice, Res.string.settings_auto_voice_hint, voice, AutoConfig::putVoiceSources)
}

/** A row naming the choices that are on, in order; tapping it opens the list to switch and reorder them. */
@Composable
private fun <T : AutoChoice> OrderedChoiceRow(
    settings: SettingsStore,
    title: StringResource,
    hint: StringResource?,
    list: List<Toggled<T>>,
    put: suspend (SettingsStore, List<Toggled<T>>) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    val summary = list.filter { it.on }.map { stringResource(it.item.label) }.joinToString(", ")
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
    ) {
        Text(stringResource(title), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
        Text(
            summary,
            style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
            modifier = Modifier.padding(top = DesignSpacing.Space2),
        )
    }
    if (!open) return
    val save = { next: List<Toggled<T>> -> scope.launch { put(settings, next) } }
    AppAlertDialog(
        onDismissRequest = { open = false },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(Res.string.dialog_ok)) } },
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                hint?.let { Text(stringResource(it), modifier = Modifier.padding(bottom = 8.dp)) }
                list.forEachIndexed { index, entry ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = entry.on, role = Role.Checkbox) { on ->
                                save(list.toMutableList().also { it[index] = entry.copy(on = on) })
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Checkbox(checked = entry.on, onCheckedChange = null)
                        Text(stringResource(entry.item.label), modifier = Modifier.weight(1f), color = DesignColors.Ink)
                        IconButton(onClick = { save(list.moved(index, index - 1)) }, enabled = index > 0) {
                            Icon(Icons.Default.ArrowUpward, stringResource(Res.string.cd_move_up))
                        }
                        IconButton(onClick = { save(list.moved(index, index + 1)) }, enabled = index < list.lastIndex) {
                            Icon(Icons.Default.ArrowDownward, stringResource(Res.string.cd_move_down))
                        }
                    }
                }
            }
        },
    )
}

private fun <T> List<T>.moved(from: Int, to: Int): List<T> = toMutableList().also { it.add(to, it.removeAt(from)) }
