package io.ymusic.ui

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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.spi.playlists.SmartField
import io.sonora.core.spi.playlists.SmartFieldKind
import io.sonora.core.spi.playlists.SmartOp
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.playlists.SmartRule
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSort
import io.sonora.core.spi.server.ServerSmartPlaylists
import io.sonora.ui.library.LibraryChip
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.smart_add_rule
import io.ymusic.ui.resources.smart_bool_no
import io.ymusic.ui.resources.smart_bool_yes
import io.ymusic.ui.resources.smart_days
import io.ymusic.ui.resources.smart_field_added
import io.ymusic.ui.resources.smart_field_listened
import io.ymusic.ui.resources.smart_field_played
import io.ymusic.ui.resources.smart_limit
import io.ymusic.ui.resources.smart_loading_sources
import io.ymusic.ui.resources.smart_match_all
import io.ymusic.ui.resources.smart_match_any
import io.ymusic.ui.resources.smart_matches
import io.ymusic.ui.resources.smart_minutes
import io.ymusic.ui.resources.smart_name
import io.ymusic.ui.resources.smart_nd_duration
import io.ymusic.ui.resources.smart_nd_loved
import io.ymusic.ui.resources.smart_nd_rating
import io.ymusic.ui.resources.smart_no_limit
import io.ymusic.ui.resources.smart_op_at_least
import io.ymusic.ui.resources.smart_op_at_most
import io.ymusic.ui.resources.smart_op_contains
import io.ymusic.ui.resources.smart_op_in_last
import io.ymusic.ui.resources.smart_op_is
import io.ymusic.ui.resources.smart_op_is_not
import io.ymusic.ui.resources.smart_op_not_contains
import io.ymusic.ui.resources.smart_op_not_in_last
import io.ymusic.ui.resources.smart_remove_rule
import io.ymusic.ui.resources.smart_save
import io.ymusic.ui.resources.smart_server_hint
import io.ymusic.ui.resources.smart_sort
import io.ymusic.ui.resources.smart_sort_added
import io.ymusic.ui.resources.smart_sort_album
import io.ymusic.ui.resources.smart_sort_artist
import io.ymusic.ui.resources.smart_sort_most_played
import io.ymusic.ui.resources.smart_sort_random
import io.ymusic.ui.resources.smart_sort_rating
import io.ymusic.ui.resources.smart_sort_recently_played
import io.ymusic.ui.resources.smart_sort_title
import io.ymusic.ui.resources.smart_sort_year
import io.ymusic.ui.resources.smart_sources
import io.ymusic.ui.resources.smart_title_edit
import io.ymusic.ui.resources.smart_title_new
import io.ymusic.ui.resources.smart_value
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_genre
import io.ymusic.ui.resources.tag_title
import io.ymusic.ui.resources.tag_year
import io.ymusic.ui.server.ServerSmartRulesForm
import io.ymusic.ui.server.SmartRules
import io.ymusic.ui.server.suggestions
import kmpcommon.log.Logger
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private val SMART_LIMITS = listOf(0, 25, 50, 100, 250)

internal val SmartField.label: StringResource
    get() = when (this) {
        SmartField.Title -> Res.string.tag_title
        SmartField.Artist -> Res.string.tag_artist
        SmartField.Album -> Res.string.tag_album
        SmartField.Genre -> Res.string.tag_genre
        SmartField.Year -> Res.string.tag_year
        SmartField.Added -> Res.string.smart_field_added
        SmartField.Played -> Res.string.smart_field_played
        SmartField.Listened -> Res.string.smart_field_listened
        SmartField.Duration -> Res.string.smart_nd_duration
        SmartField.Rating -> Res.string.smart_nd_rating
        SmartField.Loved -> Res.string.smart_nd_loved
    }

/** A yes/no field reads its operator as the answer: "Loved: yes". */
private fun SmartOp.label(kind: SmartFieldKind): StringResource = when (this) {
    SmartOp.Is -> if (kind == SmartFieldKind.Bool) Res.string.smart_bool_yes else Res.string.smart_op_is
    SmartOp.IsNot -> if (kind == SmartFieldKind.Bool) Res.string.smart_bool_no else Res.string.smart_op_is_not
    SmartOp.Contains -> Res.string.smart_op_contains
    SmartOp.NotContains -> Res.string.smart_op_not_contains
    SmartOp.AtLeast -> Res.string.smart_op_at_least
    SmartOp.AtMost -> Res.string.smart_op_at_most
    SmartOp.InLast -> Res.string.smart_op_in_last
    SmartOp.NotInLast -> Res.string.smart_op_not_in_last
}

private val SmartSort.label: StringResource
    get() = when (this) {
        SmartSort.Random -> Res.string.smart_sort_random
        SmartSort.Title -> Res.string.smart_sort_title
        SmartSort.Artist -> Res.string.smart_sort_artist
        SmartSort.Album -> Res.string.smart_sort_album
        SmartSort.Year -> Res.string.smart_sort_year
        SmartSort.Added -> Res.string.smart_sort_added
        SmartSort.MostPlayed -> Res.string.smart_sort_most_played
        SmartSort.RecentlyPlayed -> Res.string.smart_sort_recently_played
        SmartSort.Rating -> Res.string.smart_sort_rating
    }

/**
 * The smart playlist editor, a bottom sheet: sources, name, rules (all or any), order and limit, with how many songs
 * match as the rules change. [sources] are the keys and names to pick from ([library] is the device's songs,
 * [loadSource] gives YouTube's or a server's; [evaluator] counts the matches); [initial] null makes a new one. The rules offered are those every picked
 * source can answer; a new one over a single server that keeps smart playlists itself ([native]) takes that server's
 * own rules and is saved there through [onSaveNative].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SmartPlaylistEditor(
    initial: SmartPlaylist?,
    library: List<MediaStoreItem>,
    stats: SmartStats,
    evaluator: SmartPlaylists,
    sources: List<SmartSourceOption>,
    loadSource: suspend (String) -> List<AppSmartSong>,
    onDismiss: () -> Unit,
    onSave: (SmartPlaylist) -> Unit,
    log: Logger? = null,
    native: (String) -> ServerSmartPlaylists? = { null },
    onSaveNative: (accountId: String, name: String, rules: SmartRules) -> Unit = { _, _, _ -> },
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    val rules = remember { mutableStateListOf<SmartRule>().apply { addAll(initial?.rules ?: listOf(SmartRule(SmartField.Artist, SmartOp.Contains, ""))) } }
    var matchAll by remember { mutableStateOf(initial?.matchAll ?: true) }
    var sort by remember { mutableStateOf(initial?.sort ?: SmartSort.Random) }
    var limit by remember { mutableStateOf(initial?.limit ?: 0) }
    var picked by remember { mutableStateOf(initial?.sources ?: setOf(sources.firstOrNull()?.key ?: SmartPlaylist.DEVICE)) }
    val nativeTarget = picked.singleOrNull()?.takeIf { initial == null }?.let { key -> native(key)?.let { key to it } }
    val fields = SmartField.commonTo(picked)
    LaunchedEffect(fields) {
        rules.removeAll { it.field !in fields }
        if (rules.isEmpty()) rules.add(SmartRule(SmartField.Artist, SmartOp.Contains, ""))
    }
    val sourceSongs = remember { mutableStateMapOf<String, List<AppSmartSong>>() }
    if (nativeTarget == null) picked.filter { it != SmartPlaylist.DEVICE && it !in sourceSongs }.forEach { id ->
        key(id) { LaunchedEffect(id) { sourceSongs[id] = loadSource(id) } }
    }
    val loading = picked.any { it != SmartPlaylist.DEVICE && it !in sourceSongs }
    val candidates = remember(picked, library, sourceSongs.toMap()) {
        buildList {
            if (SmartPlaylist.DEVICE in picked) library.forEach { add(AppSmartSong.Device(it)) }
            picked.forEach { id -> sourceSongs[id]?.let { addAll(it) } }
        }
    }
    val draft = SmartPlaylist(initial?.id ?: 0L, name.trim(), rules.toList(), matchAll, sort, limit, picked)
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val matching = remember(draft.rules, draft.matchAll, draft.limit, candidates, stats) {
        evaluator.pick(draft.copy(sort = SmartSort.Title), candidates, stats, now).size
    }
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
                stringResource(if (initial == null) Res.string.smart_title_new else Res.string.smart_title_edit),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            AppTextField(name, { name = it }, stringResource(Res.string.smart_name), Modifier.fillMaxWidth())
            if (sources.size > 1) {
                Text(stringResource(Res.string.smart_sources), color = DesignColors.InkSoft)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sources.forEach { (key, label, icon) ->
                        val on = key in picked
                        LibraryChip(label, selected = on, icon = icon.takeUnless { on }) {
                            picked = if (!on) picked + key else (picked - key).ifEmpty { picked }
                        }
                    }
                }
            }
            if (nativeTarget != null) {
                val (accountId, smart) = nativeTarget
                Text(stringResource(Res.string.smart_server_hint), color = DesignColors.InkSoft)
                key(accountId) {
                    ServerSmartRulesForm(SmartRules.NEW, { field -> smart.suggestions(field, log) }, nameOk = name.isNotBlank()) { edited ->
                        onSaveNative(accountId, name.trim(), edited)
                    }
                }
                return@Column
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LibraryChip(stringResource(Res.string.smart_match_all), selected = matchAll) { matchAll = true }
                LibraryChip(stringResource(Res.string.smart_match_any), selected = !matchAll) { matchAll = false }
            }
            val suggestions = remember(candidates) { librarySuggestions(candidates) }
            rules.forEachIndexed { index, rule ->
                RuleRow(
                    rule,
                    fields,
                    suggestions[rule.field].orEmpty(),
                    canRemove = rules.size > 1,
                    onChange = { rules[index] = it },
                    onRemove = { rules.removeAt(index) },
                )
            }
            TextButton(onClick = { rules.add(SmartRule(SmartField.Artist, SmartOp.Contains, "")) }) {
                Icon(Symbols.Default.Add, null)
                Text(stringResource(Res.string.smart_add_rule), Modifier.padding(start = 8.dp))
            }
            HorizontalDivider(color = DesignColors.Divider)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.smart_sort), color = DesignColors.InkSoft, modifier = Modifier.width(72.dp))
                SmartChoicePicker(stringResource(sort.label), SmartSort.entries.map { stringResource(it.label) to { sort = it } })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.smart_limit), color = DesignColors.InkSoft, modifier = Modifier.width(72.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SMART_LIMITS.forEach { n ->
                        LibraryChip(if (n == 0) stringResource(Res.string.smart_no_limit) else n.toString(), selected = limit == n) { limit = n }
                    }
                }
            }
            if (loading) {
                Text(stringResource(Res.string.smart_loading_sources), color = DesignColors.InkSoft)
            } else {
                Text(pluralStringResource(Res.plurals.smart_matches, matching, matching), color = DesignColors.InkSoft)
            }
            FormActions(
                confirmLabel = stringResource(Res.string.smart_save),
                onConfirm = { onSave(draft.copy(id = initial?.id ?: SmartPlaylist.newId())) },
                onCancel = onDismiss,
                enabled = draft.name.isNotEmpty() && draft.rules.isNotEmpty() && draft.rules.all { it.field in fields },
            )
        }
    }
}

@Composable
private fun RuleRow(
    rule: SmartRule,
    fields: List<SmartField>,
    suggestions: List<String>,
    canRemove: Boolean,
    onChange: (SmartRule) -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmartChoicePicker(
                stringResource(rule.field.label),
                fields.map { field ->
                    stringResource(field.label) to {
                        onChange(if (field.kind == rule.field.kind) rule.copy(field = field) else SmartRule(field, field.ops.first(), ""))
                    }
                },
            )
            SmartChoicePicker(
                stringResource(rule.op.label(rule.field.kind)),
                rule.field.ops.map { op -> stringResource(op.label(rule.field.kind)) to { onChange(rule.copy(op = op)) } },
            )
            Box(Modifier.weight(1f))
            if (canRemove) {
                IconButton(onClick = onRemove) { Icon(Symbols.Default.Close, stringResource(Res.string.smart_remove_rule), tint = DesignColors.InkSoft) }
            }
        }
        if (rule.field.kind == SmartFieldKind.Bool) return@Column
        val numeric = rule.field.kind != SmartFieldKind.Text
        if (!numeric) {
            SuggestingTextField(rule.value, { onChange(rule.copy(value = it)) }, stringResource(Res.string.smart_value), suggestions)
            return@Column
        }
        AppTextField(
            rule.value,
            { typed ->
                val digits = typed.filter(Char::isDigit)
                onChange(rule.copy(value = if (rule.field.kind == SmartFieldKind.Stars) digits.takeLast(1).filter { it in '0'..'5' } else digits))
            },
            stringResource(Res.string.smart_value),
            Modifier.fillMaxWidth(),
            suffix = when (rule.field.kind) {
                SmartFieldKind.Days -> stringResource(Res.string.smart_days)
                SmartFieldKind.Minutes -> stringResource(Res.string.smart_minutes)
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

/** A chip naming the current choice; a tap lists the others. */
@Composable
internal fun SmartChoicePicker(current: String, choices: List<Pair<String, () -> Unit>>) {
    var open by remember { mutableStateOf(false) }
    Box {
        LibraryChip("$current ▾", selected = false) { open = true }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { (label, pick) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    pick()
                    open = false
                })
            }
        }
    }
}

/** The values each text field takes in [library], to pick from in a rule. */
private fun librarySuggestions(library: List<SmartSong>): Map<SmartField, List<String>> {
    fun values(of: (SmartSong) -> String?) =
        library.mapNotNull { of(it)?.trim()?.takeIf(String::isNotEmpty) }.distinctBy { it.lowercase() }.sortedBy { it.lowercase() }
    return mapOf(
        SmartField.Artist to values { it.artist },
        SmartField.Album to values { it.album },
        SmartField.Genre to values { it.genre },
    )
}

/**
 * A text field that also lists [suggestions] matching what is typed: pick one or keep typing any value.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SuggestingTextField(value: String, onValueChange: (String) -> Unit, label: String, suggestions: List<String>) {
    var expanded by remember { mutableStateOf(false) }
    val shown = remember(value, suggestions) {
        val typed = value.trim()
        val matching = if (typed.isEmpty()) suggestions else suggestions.filter { it.contains(typed, ignoreCase = true) && !it.equals(typed, ignoreCase = true) }
        matching.take(MAX_SUGGESTIONS)
    }
    val open = expanded && shown.isNotEmpty()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { expanded = it }) {
        AppTextField(
            value,
            {
                onValueChange(it)
                expanded = true
            },
            label,
            Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryEditable),
            trailingIcon = if (suggestions.isEmpty()) {
                null
            } else {
                { ExposedDropdownMenuDefaults.TrailingIcon(open, Modifier.menuAnchor(ExposedDropdownMenuAnchorType.SecondaryEditable)) }
            },
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { expanded = false }) {
            shown.forEach { suggestion ->
                DropdownMenuItem(
                    text = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onValueChange(suggestion)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}

private const val MAX_SUGGESTIONS = 60

/** A source the editor offers: its [key] in [SmartPlaylist.sources], name and icon. */
internal data class SmartSourceOption(val key: String, val label: String, val icon: ImageVector)
