package io.sonora.ui.nowplaying

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.ui.widgets.SheetChoiceRow
import io.sonora.ui.widgets.SonoraSheet
import io.ymusic.player.VideoQualityOption
import io.ymusic.player.VideoQualityState
import io.ymusic.ui.AppDropdownMenu
import io.ymusic.ui.DesignSpacing
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.a11yActionLabel
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.audio_only
import io.ymusic.ui.resources.download_quality
import io.ymusic.ui.resources.video_quality_auto
import io.ymusic.ui.sheetMenus
import org.jetbrains.compose.resources.stringResource

internal fun Modifier.menuChoice(selected: Boolean) = semantics {
    this.selected = selected
    role = Role.RadioButton
}

internal fun selectedCheck(selected: Boolean): (@Composable () -> Unit)? = if (selected) {
    { Icon(Symbols.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
} else {
    null
}

@Composable
internal fun MoreMenuDivider() {
    HorizontalDivider(Modifier.padding(vertical = DesignSpacing.Space4), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun QualityChip(
    label: String,
    options: List<Pair<String, String>>,
    selectedId: String? = null,
    ink: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    outline: Color = MaterialTheme.colorScheme.outlineVariant,
    scale: Float = 1f,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    HoldVideoOverlay(open)
    val qualityDescription = stringResource(Res.string.download_quality)
    val style = MaterialTheme.typography.labelSmall
    Box {
        Text(
            label,
            style = style.copy(fontSize = style.fontSize * scale, fontWeight = FontWeight.Bold, color = ink),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, outline, RoundedCornerShape(10.dp))
                .clickable { open = true }
                .a11yActionLabel("$qualityDescription, $label")
                .clearAndSetSemantics { role = Role.DropdownList }
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
        QualityMenu(open, options, selectedId, onSelect = { onSelect(it); open = false }, onDismiss = { open = false })
    }
}

/** The current quality's label, the choices, and the preferred one; null while the item offers no choice. */
internal class QualityChoices(val label: String, val options: List<Pair<String, String>>, val selectedId: String?)

@Composable
internal fun qualityChoices(player: io.ymusic.player.Player): QualityChoices? {
    val quality by player.videoQuality.collectAsStateWithLifecycle()
    val audioOnlyLabel = stringResource(Res.string.audio_only)
    val autoQualityLabel = stringResource(Res.string.video_quality_auto)
    fun qualityLabel(option: VideoQualityOption): String = when (option.quality) {
        VideoQualityState.AUDIO_ONLY -> audioOnlyLabel
        VideoQualityState.AUTO -> autoQualityLabel
        else -> option.label
    }
    if (quality.options.isEmpty()) return null
    val label = quality.options.firstOrNull { it.quality == quality.actualQuality }?.let(::qualityLabel)
        ?: when (quality.actualQuality) {
            VideoQualityState.AUTO -> autoQualityLabel
            VideoQualityState.AUDIO_ONLY -> audioOnlyLabel
            else -> quality.actualQuality
        }
    return QualityChoices(label, quality.options.map { it.quality to qualityLabel(it) }, quality.preferredQuality)
}

@Composable
internal fun QualityMenu(
    expanded: Boolean,
    options: List<Pair<String, String>>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) = ChoiceMenu(expanded, stringResource(Res.string.download_quality), options, selectedId, onSelect, onDismiss)

/** One choice among [options]: a sheet of [SheetChoiceRow]s on touch screens, an anchored menu with a pointer. */
@Composable
internal fun ChoiceMenu(
    expanded: Boolean,
    title: String,
    options: List<Pair<String, String>>,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (sheetMenus) {
        if (!expanded) return
        SonoraSheet(onDismiss = onDismiss, title = title) {
            Column(Modifier.verticalScroll(rememberScrollState())) { ChoiceRows(options, selectedId, onSelect) }
        }
        return
    }
    AppDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        options.forEach { (id, text) ->
            val selected = id == selectedId
            DropdownMenuItem(
                text = {
                    Text(
                        text,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                trailingIcon = selectedCheck(selected),
                onClick = { onSelect(id) },
                modifier = Modifier.menuChoice(selected),
            )
        }
    }
}

/** [options] as the grouped radio rows of a sheet. */
@Composable
internal fun ChoiceRows(options: List<Pair<String, String>>, selectedId: String?, onSelect: (String) -> Unit) {
    options.forEachIndexed { index, (id, text) ->
        SheetChoiceRow(text, selected = id == selectedId, index = index, count = options.size) { onSelect(id) }
    }
}
