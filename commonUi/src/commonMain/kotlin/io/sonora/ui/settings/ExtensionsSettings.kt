package io.sonora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ExtensionOption
import io.sonora.core.design.ExtensionSlot
import io.sonora.core.design.collectSlots
import io.ymusic.ui.AppGraph
import io.ymusic.ui.ChoiceRow
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.SettingsSection
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.settings_extension_on
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Whether any feature offers a group, so the Extensions page has something to show. */
@Composable
internal fun hasExtensionSwitches(graph: AppGraph): Boolean =
    graph.core.uiExtensions.collectSlots<ExtensionSlot>().value.isNotEmpty()

/** The Extensions page: a section per feature, its main switch first, then its own entries while it is on. */
@Composable
internal fun ExtensionsSettings(graph: AppGraph) {
    val extensions by graph.core.uiExtensions.collectSlots<ExtensionSlot>()
    extensions.sortedBy { it.order }.forEach { extension ->
        SettingsSection(extension.title) { ExtensionGroup(extension) }
    }
}

@Composable
private fun ExtensionGroup(extension: ExtensionSlot) {
    val scope = rememberCoroutineScope()
    val enabled by extension.enabled.collectAsStateWithLifecycle()
    SwitchRow(extension.icon, Res.string.settings_extension_on, extension.summary, enabled) { scope.launch { extension.setEnabled(it) } }
    if (!enabled) return
    extension.options.forEach { option ->
        when (option) {
            is ExtensionOption.Switch -> {
                val checked by option.checked.collectAsStateWithLifecycle()
                SwitchRow(null, option.title, option.summary, checked) { scope.launch { option.onChange(it) } }
            }
            is ExtensionOption.Choice -> {
                val selected by option.selected.collectAsStateWithLifecycle()
                val current = option.choices.firstOrNull { it.first == selected } ?: option.choices.first()
                ChoiceRow(option.title, current, option.choices, { stringResource(it.second) }) { choice ->
                    scope.launch { option.onSelect(choice.first) }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector?, title: StringResource, summary: StringResource?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, null, tint = DesignColors.Accent) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
            summary?.let {
                Text(
                    stringResource(it),
                    style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                    modifier = Modifier.padding(top = DesignSpacing.Space2),
                )
            }
        }
        CompactSwitch(checked)
    }
}
