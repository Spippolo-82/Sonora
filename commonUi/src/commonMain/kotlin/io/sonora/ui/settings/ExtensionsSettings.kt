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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ExtensionSwitchSlot
import io.sonora.core.design.collectSlots
import io.ymusic.ui.AppGraph
import io.ymusic.ui.CompactSwitch
import io.ymusic.ui.DesignColors
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.SettingsSection
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.settings_page_extensions
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Whether any feature offers a switch, so the Extensions page has something to show. */
@Composable
internal fun hasExtensionSwitches(graph: AppGraph): Boolean =
    graph.core.uiExtensions.collectSlots<ExtensionSwitchSlot>().value.isNotEmpty()

/** The Extensions page: a switch per feature that offers one, each turning that feature on or off. */
@Composable
internal fun ExtensionsSettings(graph: AppGraph) {
    val switches by graph.core.uiExtensions.collectSlots<ExtensionSwitchSlot>()
    SettingsSection(Res.string.settings_page_extensions) {
        switches.sortedBy { it.order }.forEach { ExtensionSwitchRow(it) }
    }
}

@Composable
private fun ExtensionSwitchRow(slot: ExtensionSwitchSlot) {
    val scope = rememberCoroutineScope()
    val enabled by slot.enabled.collectAsStateWithLifecycle()
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = enabled, role = Role.Switch) { scope.launch { slot.setEnabled(it) } }
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        slot.icon?.let { Icon(it, null, tint = DesignColors.Accent) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(slot.title), style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = DesignColors.Ink))
            Text(
                stringResource(slot.summary),
                style = TextStyle(fontSize = 12.sp, color = DesignColors.InkSecondary),
                modifier = Modifier.padding(top = DesignSpacing.Space2),
            )
        }
        CompactSwitch(enabled)
    }
}
