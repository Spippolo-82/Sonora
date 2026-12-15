package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.sonora.ui.widgets.ListTile
import io.sonora.ui.widgets.ListTileChevron
import io.ymusic.download.AudioOption
import io.ymusic.download.AudioQuality
import io.ymusic.download.CaptionOption
import io.ymusic.download.DownloadFileNames
import io.ymusic.download.DownloadFormat
import io.ymusic.download.DownloadKind
import io.ymusic.download.Mp3Encoding
import io.ymusic.download.StillProcessingException
import io.ymusic.download.captionsAsLyrics
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.download_action
import io.ymusic.ui.resources.download_action_detail
import io.ymusic.ui.resources.download_audio_only
import io.ymusic.ui.resources.download_audio_track
import io.ymusic.ui.resources.download_caption_translated
import io.ymusic.ui.resources.download_captions
import io.ymusic.ui.resources.download_captions_as_lyrics
import io.ymusic.ui.resources.download_captions_off
import io.ymusic.ui.resources.download_container
import io.ymusic.ui.resources.download_default_track
import io.ymusic.ui.resources.download_edit_name
import io.ymusic.ui.resources.download_failed
import io.ymusic.ui.resources.download_file_name
import io.ymusic.ui.resources.download_forbidden_hint
import io.ymusic.ui.resources.download_format
import io.ymusic.ui.resources.download_kbps
import io.ymusic.ui.resources.download_less
import io.ymusic.ui.resources.download_live_unsupported
import io.ymusic.ui.resources.download_loading
import io.ymusic.ui.resources.download_location_not_set
import io.ymusic.ui.resources.download_m4a_detail
import io.ymusic.ui.resources.download_more_qualities
import io.ymusic.ui.resources.download_mp3_detail
import io.ymusic.ui.resources.download_name_empty
import io.ymusic.ui.resources.download_quality_best
import io.ymusic.ui.resources.download_quality_medium
import io.ymusic.ui.resources.download_quality_save
import io.ymusic.ui.resources.download_rename
import io.ymusic.ui.resources.download_save
import io.ymusic.ui.resources.download_save_quick
import io.ymusic.ui.resources.download_save_to
import io.ymusic.ui.resources.download_video
import io.ymusic.ui.resources.download_webm_detail
import io.ymusic.ui.resources.error_live_still_processing
import io.ymusic.ui.resources.playback_retry_later
import io.ymusic.ui.resources.playback_sign_in_required
import io.ymusic.ui.resources.playback_unavailable
import io.ymusic.ui.resources.retry
import io.ymusic.ui.resources.signin_button
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.Playability
import projectcommon.error.playabilityOf

/** The filled call-to-action: the accent, deepened so white text on it stays readable. */
internal val downloadPrimary: Color @Composable get() = lerp(DesignColors.Accent, Color.Black, 0.22f)

/** More qualities than this collapse behind a "+N more" tile. */
private const val QUALITY_COLLAPSE_OVER = 6

/** Design A: the download options as a bottom sheet (touch platforms). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DownloadSheet(
    state: DownloadOptionsState,
    locationName: String?,
    onPickLocation: () -> Unit,
    onRetry: () -> Unit,
    onSignIn: (() -> Unit)?,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    var renaming by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DesignColors.Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = DesignSpacing.Space24),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
        ) {
            SheetHeader(state, onRename = { renaming = true })
            val options = state.options
            when {
                state.isLive -> LiveNotDownloadable()
                options == null && state.errorCode != null -> Box(Modifier.padding(horizontal = DesignSpacing.Space24)) { ProbeFailed(state.errorCode!!, onRetry, onSignIn) }
                options == null -> ProbeLoading()
                else -> {
                    if (state.hasVideo) {
                        ConnectedChoice(
                            listOf(true, false),
                            state.audioOnly,
                            { stringResource(if (it) Res.string.download_audio_only else Res.string.download_video) },
                            Modifier.padding(horizontal = DesignSpacing.Space24),
                        ) { state.audioOnly = it }
                    }
                    if (state.hasVideo && !state.audioOnly) VideoQualities(state) else AudioQualities(state)
                    SegmentedList(Modifier.padding(horizontal = DesignSpacing.Space16)) {
                        if (state.format.kind == DownloadKind.VIDEO) {
                            DropdownTile(Symbols.Outlined.InsertDriveFile, stringResource(Res.string.download_container), state.format.displayName(), containerChoices(state))
                        } else {
                            DropdownTile(
                                Symbols.Outlined.InsertDriveFile,
                                stringResource(Res.string.download_format),
                                listOfNotNull(state.audioFormat.displayName(), options.audio.firstOrNull { it.format == state.audioFormat }?.detail()?.ifEmpty { null }).joinToString(" · "),
                                options.audio.map { option -> Choice(option.format.displayName(), option.format == state.audioFormat) { state.audioFormat = option.format } },
                            )
                        }
                        DropdownTile(Symbols.Outlined.RecordVoiceOver, stringResource(Res.string.download_audio_track), audioTrackLabel(state), audioTrackChoices(state))
                        if (options.captions.isNotEmpty() && state.captionsSupported) {
                            DropdownTile(Symbols.Outlined.Subtitles, stringResource(Res.string.download_captions), captionSummary(state), captionChoices(state))
                        }
                        ListTile(
                            stringResource(Res.string.download_save_to),
                            supporting = locationName ?: stringResource(Res.string.download_location_not_set),
                            icon = Symbols.Outlined.Folder,
                            trailing = { ListTileChevron() },
                            onClick = onPickLocation,
                        )
                        ListTile(
                            stringResource(Res.string.download_save_quick),
                            icon = Symbols.Default.Tune,
                            trailing = { CompactSwitch(state.saveAsQuick) { state.saveAsQuick = it } },
                        ) { state.saveAsQuick = !state.saveAsQuick }
                    }
                }
            }
            DownloadButton(state, onDownload)
        }
    }
    if (renaming) RenameDialog(state, onDone = { renaming = false })
}

@Composable
private fun SheetHeader(state: DownloadOptionsState, onRename: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = DesignSpacing.Space24, end = DesignSpacing.Space8, top = DesignSpacing.Space8),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            ThumbImage(state.video.thumbs, RoundedCornerShape(12.dp)) {
                ThumbPlaceholder(Symbols.Outlined.MusicNote, 24.dp)
            }
            Badges(state.badgeItem, Modifier.align(Alignment.BottomEnd).padding(DesignSpacing.Space4), textSize = 10, iconSize = 12.dp)
        }
        Text(
            buildAnnotatedString {
                append(state.fileName)
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Normal)) { append(state.extension) }
            },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRename, modifier = Modifier.a11yActionLabel(stringResource(Res.string.download_edit_name))) {
            Icon(Symbols.Outlined.Edit, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProbeLoading() {
    Row(
        Modifier.fillMaxWidth().padding(vertical = DesignSpacing.Space24),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PageLoadingIndicator()
        Text(stringResource(Res.string.download_loading), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun LiveNotDownloadable() {
    Text(
        stringResource(Res.string.download_live_unsupported),
        Modifier.fillMaxWidth().padding(vertical = DesignSpacing.Space24),
        style = TextStyle(fontSize = 14.sp, color = DesignColors.InkSecondary, textAlign = TextAlign.Center),
    )
}

@Composable
internal fun ProbeFailed(code: String, onRetry: () -> Unit, onSignIn: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = DesignSpacing.Space16),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        val playability = playabilityOf(code)
        val message = when (playability) {
            Playability.SignInRequired -> stringResource(Res.string.playback_sign_in_required)
            Playability.Unavailable -> stringResource(Res.string.playback_unavailable)
            Playability.RetryLater -> stringResource(Res.string.playback_retry_later)
            null -> if (code == StillProcessingException.CODE) {
                stringResource(Res.string.error_live_still_processing)
            } else {
                stringResource(Res.string.download_failed, code)
            }
        }
        Text(message, style = TextStyle(fontSize = 14.sp, color = DesignColors.InkSecondary))
        when {
            playability == Playability.SignInRequired && onSignIn != null ->
                TextButton(onClick = onSignIn) { Text(stringResource(Res.string.signin_button), color = DesignColors.Accent) }
            // YouTube's verdict, not a fault: a re-probe gets the same answer.
            playability == Playability.Unavailable -> Unit
            else -> TextButton(onClick = onRetry) { Text(stringResource(Res.string.retry), color = DesignColors.Accent) }
        }
    }
}

/** The audio qualities as a centered connected group; MP3 names its bitrate. */
@Composable
private fun AudioQualities(state: DownloadOptionsState) {
    val qualities = state.audioOption?.qualities.orEmpty()
    val selected = state.selectedAudioQuality ?: return
    if (!state.showsAudioQuality || qualities.size < 2) return
    Box(Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24), contentAlignment = Alignment.Center) {
        ConnectedChoice(
            qualities,
            selected,
            { it.quality.label(state.audioFormat) },
            Modifier.widthIn(max = 360.dp),
        ) { state.audioQuality = it.quality }
    }
}

/** The video's heights as chips with their sizes; past [QUALITY_COLLAPSE_OVER] the rest wait behind a "more" chip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoQualities(state: DownloadOptionsState) {
    val video = state.options?.video.orEmpty()
    var expanded by remember { mutableStateOf(false) }
    val collapsible = video.size > QUALITY_COLLAPSE_OVER
    val shown = if (collapsible && !expanded) video.take(QUALITY_COLLAPSE_OVER - 1) else video
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24),
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        shown.forEach { option ->
            val bytes = if (state.format == DownloadFormat.VIDEO_WEBM) option.webmBytes ?: 0 else option.mp4Bytes
            AppChip("${option.label()} · ${formatDownloadSize(bytes)}", selected = option.height == state.height) { state.height = option.height }
        }
        if (collapsible) {
            if (expanded) {
                AppChip(stringResource(Res.string.download_less), selected = false, icon = Symbols.Default.KeyboardArrowUp) { expanded = false }
            } else {
                AppChip(stringResource(Res.string.download_more_qualities, video.size - shown.size), selected = false, icon = Symbols.Default.KeyboardArrowDown) { expanded = true }
            }
        }
    }
}

internal fun DownloadFormat.displayName(): String = when (this) {
    DownloadFormat.AUDIO_WEBM -> "Opus"
    DownloadFormat.VIDEO_WEBM -> "WebM"
    DownloadFormat.M4A -> "M4A"
    DownloadFormat.MP3 -> "MP3"
    DownloadFormat.VIDEO_MP4 -> "MP4"
    DownloadFormat.SERVER_FILE -> "Server"
}

@Composable
internal fun AudioOption.detail(): String = when (format) {
    DownloadFormat.AUDIO_WEBM -> stringResource(Res.string.download_webm_detail)
    DownloadFormat.M4A -> stringResource(Res.string.download_m4a_detail)
    DownloadFormat.MP3 -> stringResource(Res.string.download_mp3_detail)
    DownloadFormat.VIDEO_WEBM, DownloadFormat.VIDEO_MP4, DownloadFormat.SERVER_FILE -> ""
}

/** A tile whose value opens a dropdown of [choices], anchored under the tile. */
@Composable
private fun DropdownTile(icon: ImageVector, title: String, value: String, choices: List<Choice>) {
    var open by remember { mutableStateOf(false) }
    Box {
        ListTile(title, supporting = value, icon = icon, trailing = { Icon(Symbols.Default.KeyboardArrowDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }) {
            if (choices.size > 1) open = true
        }
        AppDropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = DesignColors.Surface) {
            ChoiceMenuItems(choices) { open = false }
        }
    }
}

/** "English", "English · as lyrics" (MP3, Opus), or "Off". */
@Composable
internal fun captionSummary(state: DownloadOptionsState): String {
    val name = state.options?.captions?.firstOrNull { it.key == state.caption }?.displayName()
        ?: return stringResource(Res.string.download_captions_off)
    return if (state.format.captionsAsLyrics) stringResource(Res.string.download_captions_as_lyrics, name) else name
}

/** One pickable entry of an options dropdown. */
/** MP3 names its bitrate; a stream's bitrate is whatever YouTube offers, so it names the tier. */
@Composable
internal fun AudioQuality.label(format: DownloadFormat): String = when {
    format == DownloadFormat.MP3 -> stringResource(Res.string.download_kbps, Mp3Encoding.of(this).kbps)
    this == AudioQuality.SAVE -> stringResource(Res.string.download_quality_save)
    this == AudioQuality.MEDIUM -> stringResource(Res.string.download_quality_medium)
    else -> stringResource(Res.string.download_quality_best)
}

@Composable
internal fun audioQualityLabel(state: DownloadOptionsState): String =
    state.selectedAudioQuality?.let { "${it.quality.label(state.audioFormat)} · ${formatDownloadSize(it.bytes)}" }.orEmpty()

@Composable
internal fun audioQualityChoices(state: DownloadOptionsState): List<Choice> {
    val selected = state.selectedAudioQuality?.quality
    return state.audioOption?.qualities.orEmpty().map { option ->
        Choice("${option.quality.label(state.audioFormat)} · ${formatDownloadSize(option.bytes)}", option.quality == selected) { state.audioQuality = option.quality }
    }
}

internal class Choice(val label: String, val selected: Boolean, val pick: () -> Unit)

/** The chosen audio track's name — "Default" when the video has a single track. */
@Composable
internal fun audioTrackLabel(state: DownloadOptionsState): String =
    state.options?.audioTracks?.firstOrNull { it.id == state.audioTrackId }?.name
        ?: stringResource(Res.string.download_default_track)

@Composable
internal fun audioTrackChoices(state: DownloadOptionsState): List<Choice> {
    val tracks = state.options?.audioTracks.orEmpty()
    if (tracks.isEmpty()) return listOf(Choice(stringResource(Res.string.download_default_track), selected = true) {})
    return tracks.map { track -> Choice(track.name, track.id == state.audioTrackId) { state.audioTrackId = track.id } }
}

internal fun containerChoices(state: DownloadOptionsState): List<Choice> =
    state.containers.map { container ->
        Choice(container.displayName(), state.format == container) { state.container = container }
    }

/** Off, the selected track, the tracks in the recent caption languages (the video's own, uploaded before
 *  auto-generated, else its auto-translation), then the rest. Picking a track records its language, as Now
 *  Playing does. */
@Composable
internal fun captionChoices(state: DownloadOptionsState): List<Choice> {
    val recent = rememberRecentCaptionLanguages(state.settings)
    val scope = rememberCoroutineScope()
    val tracks = state.options?.captions.orEmpty()
    val selected = tracks.firstOrNull { it.key == state.caption }
    val own = tracks.filter { !it.isTranslated }.sortedBy { it.isAsr }
    val translated = tracks.filter { it.isTranslated }
    val recentTracks = recent.mapNotNull { code ->
        own.inRecentCaptionLanguages(listOf(code)) { it.languageCode }.firstOrNull()
            ?: translated.inRecentCaptionLanguages(listOf(code)) { it.languageCode }.firstOrNull()
    }
    val ordered = (listOfNotNull(selected) + recentTracks + tracks).distinct()
    return listOf(Choice(stringResource(Res.string.download_captions_off), state.caption == null) { state.caption = null }) +
        ordered.map { track ->
            Choice(track.displayName(), track.key == state.caption) {
                state.caption = track.key
                scope.launch { state.settings.recordRecentCaptionLanguage(track.languageCode) }
            }
        }
}

/** The track's name, marked when it is one of YouTube's auto-translations. */
@Composable
internal fun CaptionOption.displayName(): String =
    if (isTranslated) stringResource(Res.string.download_caption_translated, name) else name

/** The menu items for [choices], the selected one checked. */
@Composable
internal fun ChoiceMenuItems(choices: List<Choice>, close: () -> Unit) {
    choices.forEach { choice ->
        DropdownMenuItem(
            text = { Text(choice.label, color = DesignColors.Ink) },
            trailingIcon = if (choice.selected) {
                { Icon(Symbols.Default.Check, null, Modifier.size(18.dp), tint = DesignColors.Accent) }
            } else {
                null
            },
            onClick = {
                choice.pick()
                close()
            },
        )
    }
}

@Composable
internal fun SaveAsQuickCheckbox(state: DownloadOptionsState) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .toggleable(value = state.saveAsQuick, role = Role.Checkbox) { state.saveAsQuick = it },
        horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = state.saveAsQuick, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = DesignColors.Accent))
        Text(stringResource(Res.string.download_save_quick), style = TextStyle(fontSize = 14.sp, color = DesignColors.Ink))
    }
}

@Composable
private fun DownloadButton(state: DownloadOptionsState, onDownload: () -> Unit) {
    val bytes = state.selectedBytes
    val what = if (state.format.kind == io.ymusic.download.DownloadKind.VIDEO) state.selectedVideo?.label() else state.format.displayName()
    Button(
        onClick = onDownload,
        enabled = state.options != null && !state.isLive,
        modifier = Modifier.fillMaxWidth().padding(horizontal = DesignSpacing.Space24).heightIn(min = 56.dp),
    ) {
        Icon(Symbols.Default.Download, null, Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.size(ButtonDefaults.IconSpacing))
        Text(
            if (bytes != null && what != null) {
                stringResource(Res.string.download_action_detail, what, formatDownloadSize(bytes))
            } else {
                stringResource(Res.string.download_action)
            },
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** The file-name editor: a dialog of its own so the long name gets the full width to edit in. */
@Composable
internal fun RenameDialog(state: DownloadOptionsState, onDone: () -> Unit) {
    FileNameDialog(state.fileName, state.extension, onDismiss = onDone) { stem ->
        state.fileName = stem
        onDone()
    }
}

/** Edits a file's stem ([extension] is shown, not editable) under the download file-name policy; [onSave]
 *  gets the finalized stem. [error] shows under the field; [busy] locks the dialog while a save runs. */
@Composable
internal fun FileNameDialog(
    initial: String,
    extension: String,
    error: String? = null,
    busy: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var stripped by remember { mutableStateOf(false) }
    val blank = DownloadFileNames.finalize(draft).isEmpty()
    val canSave = !blank && !busy
    val dismiss = { if (!busy) onDismiss() }
    val save = { if (canSave) onSave(DownloadFileNames.finalize(draft)) }
    ElevatedBarDialog(
        title = stringResource(Res.string.download_rename),
        onDismiss = dismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), enabled = !busy, onClick = dismiss)
            TextButton(enabled = canSave, onClick = save) {
                Text(stringResource(Res.string.download_save), color = if (canSave) DesignColors.Accent else DesignColors.InkFaint)
            }
        },
    ) {
        AppTextField(
            value = draft,
            onValueChange = { raw ->
                val clean = DownloadFileNames.stripForbidden(raw)
                stripped = clean != raw
                draft = clean
            },
            label = stringResource(Res.string.download_file_name),
            autoFocus = true,
            isError = blank || stripped || error != null,
            supportingText = when {
                error != null -> error
                blank -> stringResource(Res.string.download_name_empty)
                else -> stringResource(Res.string.download_forbidden_hint, DownloadFileNames.FORBIDDEN_DISPLAY)
            },
            suffix = extension,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
