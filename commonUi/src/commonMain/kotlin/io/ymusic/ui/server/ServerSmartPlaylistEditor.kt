package io.ymusic.ui.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.server.ServerSmartPlaylists
import io.sonora.ui.library.LibraryChip
import io.ymusic.ui.AppTextField
import io.ymusic.ui.DesignColors
import io.ymusic.ui.SmartChoicePicker
import io.ymusic.ui.SuggestingTextField
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.smart_add_rule
import io.ymusic.ui.resources.smart_date_hint
import io.ymusic.ui.resources.smart_days
import io.ymusic.ui.resources.smart_limit
import io.ymusic.ui.resources.smart_match_all
import io.ymusic.ui.resources.smart_match_any
import io.ymusic.ui.resources.smart_name
import io.ymusic.ui.resources.smart_no_limit
import io.ymusic.ui.resources.smart_remove_rule
import io.ymusic.ui.resources.smart_save
import io.ymusic.ui.resources.smart_server_hint
import io.ymusic.ui.resources.smart_sort
import io.ymusic.ui.resources.smart_title_edit
import io.ymusic.ui.resources.smart_title_new
import io.ymusic.ui.resources.smart_value
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource

private val LIMITS = listOf(0, 25, 50, 100, 250)

/** The editor of a server smart playlist, a bottom sheet: name, tests (all or any), order and limit. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ServerSmartPlaylistEditor(
    initialName: String?,
    initial: SmartRules,
    /** The values to suggest for a text field; empty, never a throw, when they can't be read. */
    values: suspend (key: String) -> List<String>,
    onDismiss: () -> Unit,
    onSave: (name: String, rules: SmartRules) -> Unit,
) {
    var name by remember { mutableStateOf(initialName.orEmpty()) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(
            Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (initialName == null) Res.string.smart_title_new else Res.string.smart_title_edit),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(stringResource(Res.string.smart_server_hint), color = DesignColors.InkSoft)
            AppTextField(name, { name = it }, stringResource(Res.string.smart_name), Modifier.fillMaxWidth())
            ServerSmartRulesForm(initial, values, nameOk = name.isNotBlank()) { rules -> onSave(name.trim(), rules) }
        }
    }
}

/** The tests, order, limit and save button of a server smart playlist, under a name the caller shows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ServerSmartRulesForm(
    initial: SmartRules,
    values: suspend (key: String) -> List<String>,
    nameOk: Boolean,
    onSave: (SmartRules) -> Unit,
) {
    val rules = remember { mutableStateListOf<SmartRuleDraft>().apply { addAll(initial.rules) } }
    var matchAll by remember { mutableStateOf(initial.matchAll) }
    var sort by remember { mutableStateOf(initial.sort) }
    var descending by remember { mutableStateOf(initial.descending) }
    var limit by remember { mutableStateOf(initial.limit) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryChip(stringResource(Res.string.smart_match_all), selected = matchAll) { matchAll = true }
        LibraryChip(stringResource(Res.string.smart_match_any), selected = !matchAll) { matchAll = false }
    }
    val suggestions = remember { mutableStateMapOf<String, List<String>>() }
    val keys = rules.filter { it.field.kind == SmartRuleKind.Text }.map { it.field.key }.toSet()
    LaunchedEffect(keys) {
        (keys - suggestions.keys).forEach { key ->
            suggestions[key] = emptyList()
            suggestions[key] = values(key)
        }
    }
    rules.forEachIndexed { index, rule ->
        RuleRow(
            rule,
            suggestions[rule.field.key].orEmpty(),
            canRemove = rules.size > 1,
            onChange = { rules[index] = it },
            onRemove = { rules.removeAt(index) },
        )
    }
    TextButton(onClick = { rules.add(SmartRuleDraft(SmartRuleField.Artist, SmartRuleOp.Contains, "")) }) {
        Icon(Symbols.Default.Add, null)
        Text(stringResource(Res.string.smart_add_rule), Modifier.padding(start = 8.dp))
    }
    HorizontalDivider(color = DesignColors.Divider)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.smart_sort), color = DesignColors.InkSoft, modifier = Modifier.width(72.dp))
        SmartChoicePicker(
            stringResource(sort.label),
            SmartRuleSort.entries.map { option ->
                stringResource(option.label) to {
                    sort = option
                    descending = option.descending
                }
            },
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.smart_limit), color = DesignColors.InkSoft, modifier = Modifier.width(72.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (LIMITS + limit).distinct().sorted().forEach { n ->
                LibraryChip(if (n == 0) stringResource(Res.string.smart_no_limit) else n.toString(), selected = limit == n) { limit = n }
            }
        }
    }
    Button(
        onClick = { onSave(SmartRules(matchAll, rules.toList(), sort, descending, limit)) },
        enabled = nameOk && rules.isNotEmpty() && rules.all { it.complete },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(Res.string.smart_save)) }
}

@Composable
private fun RuleRow(rule: SmartRuleDraft, suggestions: List<String>, canRemove: Boolean, onChange: (SmartRuleDraft) -> Unit, onRemove: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmartChoicePicker(
                stringResource(rule.field.label),
                SmartRuleField.entries.map { field ->
                    stringResource(field.label) to {
                        onChange(if (field.kind == rule.field.kind) rule.copy(field = field) else SmartRuleDraft(field, field.ops.first(), ""))
                    }
                },
            )
            SmartChoicePicker(
                stringResource(rule.op.label(rule.field.kind)),
                rule.field.ops.map { op ->
                    stringResource(op.label(rule.field.kind)) to {
                        onChange(rule.copy(op = op, value = if (op.takesDate != rule.op.takesDate) "" else rule.value))
                    }
                },
            )
            Box(Modifier.weight(1f))
            if (canRemove) {
                IconButton(onClick = onRemove) { Icon(Symbols.Default.Close, stringResource(Res.string.smart_remove_rule), tint = DesignColors.InkSoft) }
            }
        }
        if (rule.field.kind == SmartRuleKind.Bool) return@Column
        if (rule.field.kind == SmartRuleKind.Text) {
            SuggestingTextField(rule.value, { onChange(rule.copy(value = it)) }, stringResource(Res.string.smart_value), suggestions)
            return@Column
        }
        val numeric = rule.field.kind == SmartRuleKind.Number || (rule.field.kind == SmartRuleKind.Date && !rule.op.takesDate)
        AppTextField(
            rule.value,
            { typed ->
                val value = when {
                    numeric -> typed.filter { it in '0'..'9' || it == '.' }
                    rule.op.takesDate -> typed.filter { it in '0'..'9' || it == '.' }.take(10)
                    else -> typed
                }
                onChange(rule.copy(value = value))
            },
            if (rule.op.takesDate) stringResource(Res.string.smart_date_hint) else stringResource(Res.string.smart_value),
            Modifier.fillMaxWidth(),
            suffix = if (rule.field.kind == SmartRuleKind.Date && !rule.op.takesDate) stringResource(Res.string.smart_days) else null,
            keyboardOptions = if (numeric || rule.op.takesDate) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        )
    }
}

/** The values the server holds for text field [key], to suggest in a rule; empty when they can't be read, as the value can still be typed. */
internal suspend fun ServerSmartPlaylists.suggestions(key: String, log: Logger?): List<String> = try {
    values(key)
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    log?.fork("smart-values", mapOf("field" to key))?.log(Logger.Level.WARN, "smart playlist values failed to load", e)
    emptyList()
}
