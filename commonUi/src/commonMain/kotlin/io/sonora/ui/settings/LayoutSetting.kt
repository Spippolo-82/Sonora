package io.sonora.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.settingsHighlight
import io.sonora.ui.content.LAYOUT_BY_CONTENT
import io.sonora.ui.content.LAYOUT_CLASSIC
import io.sonora.ui.widgets.ListTileTitleStyle
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.AppGraph
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.settings_layout
import io.ymusic.ui.resources.settings_layout_beta
import io.ymusic.ui.resources.settings_layout_classic
import io.ymusic.ui.resources.settings_layout_hint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Classic Home and Library, or the ones split by kind of content. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun LayoutRow(graph: AppGraph) {
    val scope = rememberCoroutineScope()
    val layout by remember(graph) { graph.settings.flow(AppSettings.uiLayout) }.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxWidth().settingsHighlight(stringResource(Res.string.settings_layout))
            .padding(horizontal = DesignSpacing.SettingsRowHorizontal, vertical = DesignSpacing.SettingsRowVertical),
    ) {
        Text(stringResource(Res.string.settings_layout), style = ListTileTitleStyle)
        Text(
            stringResource(Res.string.settings_layout_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = DesignSpacing.Space2),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            listOf(LAYOUT_CLASSIC to Res.string.settings_layout_classic, LAYOUT_BY_CONTENT to Res.string.settings_layout_beta)
                .forEachIndexed { index, (value, label) ->
                    ToggleButton(
                        checked = (layout == LAYOUT_BY_CONTENT) == (value == LAYOUT_BY_CONTENT),
                        onCheckedChange = { scope.launch { graph.settings.put(AppSettings.uiLayout, value) } },
                        shapes = if (index == 0) ButtonGroupDefaults.connectedLeadingButtonShapes() else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                        modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                    ) {
                        Text(stringResource(label), maxLines = 1)
                    }
                }
        }
    }
}
