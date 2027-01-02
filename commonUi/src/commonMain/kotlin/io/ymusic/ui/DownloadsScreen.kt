package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.MediaRow
import io.sonora.core.design.MediaRowLead
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.TabPill
import io.sonora.core.marks.MarkedItem
import io.sonora.core.model.MediaUri
import io.sonora.ui.downloads.inText
import io.sonora.ui.downloads.rememberNowMs
import io.sonora.ui.nowplaying.rememberPlayableActions
import io.sonora.ui.widgets.ShelfNotice
import io.ymusic.download.DownloadFolderAccessException
import io.ymusic.download.DownloadFormat
import io.ymusic.download.DownloadService
import io.ymusic.download.DownloadState
import io.ymusic.download.DownloadTask
import io.ymusic.download.DownloadTasksAggregator
import io.ymusic.download.youtubeVideoId
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.mediastore.BetterMediaStore
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.cd_share
import io.ymusic.ui.resources.dialog_cancel
import io.ymusic.ui.resources.download_other_format
import io.ymusic.ui.resources.download_size_kb
import io.ymusic.ui.resources.download_size_mb
import io.ymusic.ui.resources.downloads_action_pause
import io.ymusic.ui.resources.downloads_action_resume
import io.ymusic.ui.resources.downloads_action_reveal_library
import io.ymusic.ui.resources.downloads_action_select
import io.ymusic.ui.resources.downloads_cancel_selected
import io.ymusic.ui.resources.downloads_cancel_selected_keep
import io.ymusic.ui.resources.downloads_cancel_selected_message
import io.ymusic.ui.resources.downloads_cancel_selected_title
import io.ymusic.ui.resources.downloads_completed_date
import io.ymusic.ui.resources.downloads_empty_all
import io.ymusic.ui.resources.downloads_empty_completed
import io.ymusic.ui.resources.downloads_empty_error
import io.ymusic.ui.resources.downloads_empty_paused
import io.ymusic.ui.resources.downloads_empty_running
import io.ymusic.ui.resources.downloads_empty_waiting
import io.ymusic.ui.resources.downloads_error_folder_access
import io.ymusic.ui.resources.downloads_error_offline
import io.ymusic.ui.resources.downloads_failed
import io.ymusic.ui.resources.downloads_filter_all
import io.ymusic.ui.resources.downloads_filter_completed
import io.ymusic.ui.resources.downloads_filter_error
import io.ymusic.ui.resources.downloads_filter_paused
import io.ymusic.ui.resources.downloads_filter_running
import io.ymusic.ui.resources.downloads_filter_waiting
import io.ymusic.ui.resources.downloads_none_message
import io.ymusic.ui.resources.downloads_none_title
import io.ymusic.ui.resources.downloads_now
import io.ymusic.ui.resources.downloads_on_mobile_data
import io.ymusic.ui.resources.downloads_pause_all
import io.ymusic.ui.resources.downloads_remove_selected_message
import io.ymusic.ui.resources.downloads_remove_selected_title
import io.ymusic.ui.resources.downloads_resume_all
import io.ymusic.ui.resources.downloads_retry_next
import io.ymusic.ui.resources.downloads_retrying
import io.ymusic.ui.resources.downloads_state_canceled
import io.ymusic.ui.resources.downloads_state_downloading
import io.ymusic.ui.resources.downloads_state_preparing
import io.ymusic.ui.resources.downloads_state_processing
import io.ymusic.ui.resources.downloads_state_queued
import io.ymusic.ui.resources.downloads_state_retry
import io.ymusic.ui.resources.downloads_state_waiting_wifi
import io.ymusic.ui.resources.downloads_unavailable
import io.ymusic.ui.resources.downloads_waiting_wifi
import io.ymusic.ui.resources.menu_add_to_playlist
import io.ymusic.ui.resources.menu_play
import io.ymusic.ui.resources.menu_remove
import io.ymusic.ui.resources.menu_remove_folder
import io.ymusic.ui.resources.menu_remove_from_disk
import io.ymusic.ui.resources.menu_rename
import io.ymusic.ui.resources.month_abbr
import io.ymusic.ui.resources.playback_retry_later
import io.ymusic.ui.resources.playback_sign_in_required
import io.ymusic.ui.resources.playback_unavailable
import io.ymusic.ui.resources.queue_last
import io.ymusic.ui.resources.queue_next
import io.ymusic.ui.resources.retry
import io.ymusic.ui.strings.StringResource
import io.ymusic.ui.strings.pluralStringResource
import io.ymusic.ui.strings.stringArrayResource
import io.ymusic.ui.strings.stringResource
import kmpcommon.log.Logger
import kmpcommon.uri.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import projectcommon.error.NETWORK_CODE
import projectcommon.error.Playability
import projectcommon.error.errorCode
import projectcommon.error.playabilityOf
import projectcommon.log.captureUnlessEnvironmental
import kotlin.time.Duration.Companion.seconds

/**
 * The Download Manager: status filter pills over one list of [MediaRow]s, with a Pause-all / Resume-all FAB
 * bottom-right. Each row: art, title, the state and sizes as its subtitle, the progress bar under it, a round Retry on
 * failures and a per-state overflow menu.
 */
@Composable
fun DownloadsScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val service = graph.downloads
    if (service == null) {
        CenteredBox { Text(stringResource(Res.string.downloads_unavailable)) }
        return
    }
    // Own the aggregator for as long as this screen is composed: it seeds once and folds change events,
    // and is dropped (its DB subscription cancelled) when the user leaves.
    var reloads by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    val aggregator = remember(service, reloads) { DownloadTasksAggregator(service::snapshot, service.changes) }
    val tasks by remember(aggregator) {
        aggregator.tasks.catch { e ->
            graph.logger?.fork("downloads")?.captureUnlessEnvironmental(e, "download list failed to load")
            loadError = e.errorCode() ?: "E70081"
        }
    }.collectAsStateWithLifecycle(emptyList())
    loadError?.let { code ->
        ErrorState(code) {
            loadError = null
            reloads++
        }
        return
    }

    val visible = remember(tasks) { tasks.filter { it.state != DownloadState.CANCELED } }
    if (visible.isEmpty()) {
        EmptyState(
            message = stringResource(Res.string.downloads_none_message),
            title = stringResource(Res.string.downloads_none_title),
            icon = Symbols.Outlined.FileDownload,
            onReload = null,
        )
        return
    }

    var filter by rememberSaveable { mutableStateOf(DownloadFilter.ALL) }
    // Added order only, never state: a task changing state must keep its slot.
    val shown = remember(visible, filter) { visible.sortedByDescending { it.createdAt }.filter { filter.matches(it.state) } }
    val currentShown by rememberUpdatedState(shown)
    val running = visible.any { it.state.isActive }
    val paused = visible.any { it.state == DownloadState.PAUSED }
    val wifiOnly = graph.wifiOnlyDownloads
    val waitingForWifi by remember(wifiOnly) { wifiOnly?.waiting ?: MutableStateFlow(0) }.collectAsStateWithLifecycle()
    val recovery = graph.downloadRecovery
    val retries by remember(recovery) { recovery?.retries ?: MutableStateFlow(emptyMap()) }.collectAsStateWithLifecycle()
    val nowMs = rememberNowMs(ticking = retries.isNotEmpty())

    // Report scroll into the shell's ScrollHost so the shared app bar lifts on scroll, like Library/Discover.
    val listState = rememberLazyListState()
    TrackScroll { listState.canScrollBackward }

    val navigate = LocalNavigateToSection.current
    val folderReveal = LocalLibraryFolderReveal.current
    val downloadLauncher = LocalDownloadLauncher.current
    val store = graph.mediaStore
    val scope = rememberCoroutineScope()
    val signIn = LocalSignInResolver.current
    val snackbar = LocalSnackbar.current
    val scans = LocalScanController.current
    var retryBlock by remember { mutableStateOf<RetryBlock?>(null) }
    var renaming by remember { mutableStateOf<DownloadTask?>(null) }
    renaming?.let { task ->
        graph.fileRenaming?.let { renamer -> RenameDownloadDialog(graph, renamer, service, task, onDismiss = { renaming = null }) }
    }
    retryBlock?.let { block ->
        val dismiss = { retryBlock = null }
        when (block.verdict) {
            Playability.SignInRequired -> DownloadSignInDialog(
                onSignIn = { signIn?.signIn { service.retry(block.taskId) } },
                onDismiss = dismiss,
            )
            Playability.Unavailable -> DownloadUnavailableDialog(onRemove = { service.remove(block.taskId) }, onDismiss = dismiss)
            Playability.RetryLater -> Unit
        }
    }
    val canPickFolder = graph.libraryFolderPicker != null
    val retry: (DownloadTask) -> Unit = { task ->
        when (val route = retryRoute(task, canPickFolder, signIn)) {
            RetryRoute.Direct -> service.retry(task.id)
            RetryRoute.RepickFolder -> scope.launch { if (pickDownloadFolder(graph, snackbar, scans)) service.retry(task.id) }
            is RetryRoute.Prompt -> retryBlock = RetryBlock(task.id, route.verdict)
        }
    }

    val multiSelection = rememberMultiSelection<String>()
    val visibleIds = remember(visible) { visible.mapTo(HashSet()) { it.id } }
    val shownIds = remember(shown) { shown.map { it.id } }
    LaunchedEffect(visibleIds) { multiSelection.retain(visibleIds) }
    LaunchedEffect(shownIds) { multiSelection.forgetSelectAll() }
    val selected = multiSelection.selected
    val selection = remember(selected, visibleIds) { selected intersect visibleIds }
    val selecting = selection.isNotEmpty()
    val endSelection = { multiSelection.end() }
    val keyboardMode = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    MultiSelectionEffects(multiSelection, shownIds) { index ->
        // The filter pills are the list's first item.
        val listIndex = index + 1
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == listIndex }) listState.scrollToItem(listIndex)
    }
    val selectedTasks = remember(visible, selection) { visible.filter { it.id in selection } }
    val deletableItems = rememberDeletableItems(graph, selectedTasks)
    var confirming by remember { mutableStateOf<SelectionConfirm?>(null) }
    confirming?.let { pending ->
        val dismiss = { confirming = null }
        val finish = { gone: Set<String> ->
            confirming = null
            multiSelection.endRemoving(gone)
        }
        when (pending) {
            is SelectionConfirm.Remove -> RemoveSelectedDialog(pending.taskIds.size, onDismiss = dismiss) {
                pending.taskIds.forEach(service::remove)
                finish(pending.taskIds.toSet())
            }
            is SelectionConfirm.Cancel -> CancelSelectedDialog(pending.taskIds.size, onDismiss = dismiss) {
                // Re-read the states: a task that finished or failed while the dialog was up keeps its result.
                val cancelable = visible.filter { it.id in pending.taskIds && it.state.isCancelable }.map { it.id }
                cancelable.forEach(service::cancel)
                finish(cancelable.toSet())
            }
            is SelectionConfirm.Delete -> DeleteSelectedFilesDialog(
                graph,
                pending.targets,
                fallbackCode = "E70082",
                log = { taskId -> graph.logger?.fork("downloads", mapOf("taskId" to taskId)) },
                afterDelete = service::remove,
                onDismiss = dismiss,
                onDone = { finish(pending.targets.keys) },
            )
        }
    }
    ReplaceAppBar(enabled = selecting) {
        val pausable = selectedTasks.filter { it.state.isActive }
        val resumable = selectedTasks.filter { it.state == DownloadState.PAUSED }
        val retryable = selectedTasks.filter {
            it.state == DownloadState.FAILED && retryRoute(it, canPickFolder, signIn) == RetryRoute.Direct
        }
        val cancelable = selectedTasks.filter { it.state.isCancelable }
        DownloadSelectionBar(
            count = selection.size,
            allSelected = multiSelection.allSelected(shownIds),
            onClose = endSelection,
            onToggleSelectAll = { multiSelection.toggleAll(shownIds) },
            onPause = if (pausable.isEmpty()) {
                null
            } else {
                {
                    pausable.forEach { service.pause(it.id) }
                    endSelection()
                }
            },
            onResume = if (resumable.isEmpty() && retryable.isEmpty()) {
                null
            } else {
                {
                    resumable.forEach { service.resume(it.id) }
                    retryable.forEach { service.retry(it.id) }
                    endSelection()
                }
            },
            onCancel = if (cancelable.isEmpty()) null else ({ confirming = SelectionConfirm.Cancel(cancelable.map { it.id }) }),
            onRemove = { confirming = SelectionConfirm.Remove(selectedTasks.map { it.id }) },
            onDelete = if (deletableItems.isEmpty()) null else ({ confirming = SelectionConfirm.Delete(deletableItems) }),
            marks = remember(selectedTasks) { selectedTasks.mapNotNull { graph.markUriOf(it) }.distinct().map(::MarkedItem) },
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().itemList(),
            contentPadding = PaddingValues(
                top = DesignSpacing.Space8,
                bottom = FabClearance + LocalMiniPlayerInset.current, // so the last row isn't hidden behind the FAB
            ),
        ) {
            item(key = "filters") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = DesignSpacing.MarginCompact),
                    horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
                    modifier = Modifier.padding(bottom = DesignSpacing.Space8),
                ) {
                    items(DownloadFilter.entries.filter { it == DownloadFilter.ALL || it == filter || visible.any { task -> it.matches(task.state) } }) { entry ->
                        val label = stringResource(entry.label)
                        TabPill(
                            if (entry == DownloadFilter.ALL) label else "$label ${visible.count { entry.matches(it.state) }}",
                            selected = entry == filter,
                        ) {
                            filter = entry
                            multiSelection.forgetSelectAll()
                        }
                    }
                }
            }
            if (waitingForWifi > 0 && wifiOnly != null) {
                item(key = "wifi") {
                    Box(
                        Modifier.padding(horizontal = DesignSpacing.MarginCompact).padding(bottom = DesignSpacing.Space8)
                            .clip(RoundedCornerShape(DesignSpacing.SettingsCardCorner)).background(DesignColors.SettingsCard),
                    ) {
                        ShelfNotice(
                            icon = Symbols.Outlined.Wifi,
                            title = pluralStringResource(Res.plurals.downloads_waiting_wifi, waitingForWifi, waitingForWifi),
                            detail = stringResource(Res.string.downloads_on_mobile_data),
                            action = stringResource(Res.string.downloads_now),
                            onClick = wifiOnly::downloadNow,
                        )
                    }
                }
            }
            if (retries.isNotEmpty() && recovery != null) {
                item(key = "retries") {
                    Box(
                        Modifier.padding(horizontal = DesignSpacing.MarginCompact).padding(bottom = DesignSpacing.Space8)
                            .clip(RoundedCornerShape(DesignSpacing.SettingsCardCorner)).background(DesignColors.SettingsCard),
                    ) {
                        ShelfNotice(
                            icon = Symbols.Outlined.CloudOff,
                            title = pluralStringResource(Res.plurals.downloads_retrying, retries.size, retries.size),
                            detail = stringResource(Res.string.downloads_retry_next, inText(retries.values.min(), nowMs)),
                            action = stringResource(Res.string.retry),
                            onClick = recovery::retryNow,
                        )
                    }
                }
            }
            items(shown, key = { task -> task.id }) { task ->
                DownloadRow(
                    task, service,
                    mark = remember(task.id, task.fileUri) { graph.markUriOf(task) },
                    waitingForWifi = waitingForWifi > 0,
                    retryIn = retries[task.id]?.let { inText(it, nowMs) },
                    modifier = Modifier.animateItem(),
                    selecting = selecting,
                    selected = task.id in selection,
                    onToggleSelected = { multiSelection.toggle(task.id) },
                    onStartSelection = { multiSelection.startKeepingFocus(task.id, keyboardMode) },
                    requestFocus = multiSelection.focusTarget == task.id,
                    onFocusRequested = multiSelection::focusHandled,
                    onRetry = { retry(task) },
                    onPlay = { scope.launch { coordinator.playDownloads(currentShown, task.id) } },
                    onRevealLibrary = if (store != null) ({
                        scope.launch {
                            // Resolve the folder from the file itself, not the current download-location
                            // setting (which may have changed since): the item's registered bucket, else
                            // the file's parent folder as a Library bucket, else the download location.
                            val uri = task.fileUri
                            folderReveal?.value = libraryItemOf(store, task)?.bucketId
                                ?: uri?.parentFolderUri()?.let { store.findBucketByUri(Uri.parse(it)) }?.id
                                ?: graph.settings.downloadLocationFolder()?.let { store.findBucketByUri(Uri.parse(it)) }?.id
                            navigate(AppSection.Library)
                        }
                        Unit
                    }) else null,
                    onRevealFolder = graph.revealInFolder?.let { hook -> { task.fileUri?.let { uri -> scope.launch { hook(uri) } }; Unit } },
                    fileActions = completedFileActions(graph, task, service, onRename = { renaming = task }),
                    onOtherFormat = downloadLauncher?.let { launcher -> { launcher.launch(task.toFeedItem()) } },
                )
            }
        }

        if (shown.isEmpty()) {
            CenteredBox(Modifier.fillMaxSize()) {
                Text(
                    stringResource(filter.empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if ((running || paused) && !selecting) {
            ExtendedFloatingActionButton(
                onClick = { if (running) service.pauseAll() else service.resumeAll() },
                text = { Text(stringResource(if (running) Res.string.downloads_pause_all else Res.string.downloads_resume_all)) },
                icon = { Icon(if (running) Symbols.Filled.Pause else Symbols.Filled.PlayArrow, null) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = LocalMiniPlayerInset.current).padding(DesignSpacing.Space16)
                    .focusRing(FloatingActionButtonDefaults.extendedFabShape),
            )
        }
    }
}

/** A Retry that a playability [verdict] answers before any re-run: its resolve dialog is up. */
private class RetryBlock(val taskId: String, val verdict: Playability)

/** How a failed task's Retry runs: straight to [DownloadService.retry], or behind what its failure needs first. */
private sealed interface RetryRoute {
    data object Direct : RetryRoute
    data object RepickFolder : RetryRoute
    class Prompt(val verdict: Playability) : RetryRoute
}

private fun retryRoute(task: DownloadTask, canPickFolder: Boolean, signIn: SignInResolver?): RetryRoute {
    val playability = playabilityOf(task.errorCode)
    return when {
        // The folder lost its write grant: only a fresh pick restores it, so Retry re-picks first.
        task.errorCode == DownloadFolderAccessException.CODE && canPickFolder -> RetryRoute.RepickFolder
        // Signed out only: once signed in, the stored verdict may predate the sign-in, so it re-runs.
        playability == Playability.SignInRequired && signIn != null && !signIn.signedIn -> RetryRoute.Prompt(playability)
        playability == Playability.Unavailable -> RetryRoute.Prompt(playability)
        else -> RetryRoute.Direct
    }
}

/** A selection action waiting on its confirm dialog, over the tasks it was opened for. */
private sealed interface SelectionConfirm {
    class Remove(val taskIds: List<String>) : SelectionConfirm
    class Cancel(val taskIds: List<String>) : SelectionConfirm
    class Delete(val targets: Map<String, MediaStoreItem>) : SelectionConfirm
}

/** The selection mode's app bar: close · "N selected" · select all · pause · resume · cancel · ⋮ (the hearts and stars of [marks], remove, delete). */
@Composable
private fun DownloadSelectionBar(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onPause: (() -> Unit)?,
    onResume: (() -> Unit)?,
    onCancel: (() -> Unit)?,
    onRemove: () -> Unit,
    onDelete: (() -> Unit)?,
    marks: List<MarkedItem>,
) {
    val removeLabel = stringResource(Res.string.menu_remove_folder)
    val deleteLabel = stringResource(Res.string.menu_remove_from_disk)
    SelectionBar(count, allSelected, onClose, onToggleSelectAll) {
        onPause?.let { ActionIcon(Symbols.Filled.Pause, stringResource(Res.string.downloads_action_pause), onClick = it) }
        onResume?.let { ActionIcon(Symbols.Filled.PlayArrow, stringResource(Res.string.downloads_action_resume), onClick = it) }
        onCancel?.let { ActionIcon(Symbols.Filled.Cancel, stringResource(Res.string.downloads_cancel_selected), onClick = it) }
        MoreMenu(ItemActions(listOfNotNull(MenuEntry(removeLabel, MenuIcons.Remove, onRemove), onDelete?.let { MenuEntry(deleteLabel, MenuIcons.Delete, it) }), marks = marks), inFocusableItem = false)
    }
}

/** The Library rows of the selected completed downloads, by task id: the ones Delete from storage can delete. */
@Composable
private fun rememberDeletableItems(graph: AppGraph, selectedTasks: List<DownloadTask>): Map<String, MediaStoreItem> {
    val store = graph.mediaStore
    val canDelete = LocalSongActions.current?.canDelete == true
    val candidates = selectedTasks.mapNotNull { task ->
        task.fileUri?.takeIf { task.state == DownloadState.COMPLETED }?.let { task.id to it }
    }
    val deletable by produceState(emptyMap<String, MediaStoreItem>(), store, canDelete, candidates) {
        if (store == null || !canDelete || candidates.isEmpty()) {
            value = emptyMap()
            return@produceState
        }
        store.itemsChanges().onStart { emit(Unit) }.conflate().collect {
            value = buildMap {
                for ((taskId, fileUri) in candidates) {
                    try {
                        store.findItemByUri(Uri.parse(fileUri))?.let { put(taskId, it) }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (failure: Throwable) {
                        graph.logger?.fork("downloads", mapOf("taskId" to taskId))
                            ?.log(Logger.Level.WARN, "library lookup failed", failure)
                    }
                }
            }
        }
    }
    return deletable
}

@Composable
private fun RemoveSelectedDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ElevatedBarDialog(
        title = pluralStringResource(Res.plurals.downloads_remove_selected_title, count, count),
        onDismiss = onDismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.dialog_cancel), onClick = onDismiss)
            DialogPrimaryButton(stringResource(Res.string.menu_remove), onClick = onConfirm)
        },
    ) {
        Text(
            stringResource(Res.string.downloads_remove_selected_message),
            style = MaterialTheme.typography.bodyMedium,
            color = DesignColors.Ink,
            modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
        )
    }
}

@Composable
private fun CancelSelectedDialog(count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    ElevatedBarDialog(
        title = pluralStringResource(Res.plurals.downloads_cancel_selected_title, count, count),
        onDismiss = onDismiss,
        canScrollBackward = false,
        canScrollForward = false,
        buttons = {
            DialogSecondaryButton(stringResource(Res.string.downloads_cancel_selected_keep), onClick = onDismiss)
            DialogPrimaryButton(stringResource(Res.string.downloads_cancel_selected), onClick = onConfirm)
        },
    ) {
        Text(
            stringResource(Res.string.downloads_cancel_selected_message),
            style = MaterialTheme.typography.bodyMedium,
            color = DesignColors.Ink,
            modifier = Modifier.padding(horizontal = DesignSpacing.Space24, vertical = DesignSpacing.Space16),
        )
    }
}

/** The states a card's ⋮ offers Cancel in. */
private val DownloadState.isCancelable: Boolean get() = isActive || this == DownloadState.PAUSED

/** The filter chips, in display order. CANCELED matches none (it's filtered out of the screen). */
private enum class DownloadFilter(val label: StringResource, val empty: StringResource) {
    ALL(Res.string.downloads_filter_all, Res.string.downloads_empty_all),
    RUNNING(Res.string.downloads_filter_running, Res.string.downloads_empty_running),
    WAITING(Res.string.downloads_filter_waiting, Res.string.downloads_empty_waiting),
    PAUSED(Res.string.downloads_filter_paused, Res.string.downloads_empty_paused),
    COMPLETED(Res.string.downloads_filter_completed, Res.string.downloads_empty_completed),
    ERROR(Res.string.downloads_filter_error, Res.string.downloads_empty_error),
    ;

    fun matches(state: DownloadState): Boolean = when (this) {
        ALL -> state != DownloadState.CANCELED
        RUNNING -> state == DownloadState.PREPARING || state == DownloadState.DOWNLOADING || state == DownloadState.PROCESSING
        WAITING -> state == DownloadState.QUEUED
        PAUSED -> state == DownloadState.PAUSED
        COMPLETED -> state == DownloadState.COMPLETED
        ERROR -> state == DownloadState.FAILED
    }
}

/** One download as a [MediaRow]: the state and sizes as its subtitle (the error, on failures), the progress bar
 *  under it, a round Retry on failures and the per-state ⋮. A completed one plays on tap. */
@Composable
private fun DownloadRow(
    task: DownloadTask,
    service: DownloadService,
    mark: MediaUri?,
    waitingForWifi: Boolean,
    retryIn: String?,
    modifier: Modifier,
    selecting: Boolean,
    selected: Boolean,
    onToggleSelected: () -> Unit,
    onStartSelection: () -> Unit,
    requestFocus: Boolean,
    onFocusRequested: () -> Unit,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onRevealLibrary: (() -> Unit)?,
    onRevealFolder: (() -> Unit)?,
    fileActions: CompletedFileActions,
    onOtherFormat: (() -> Unit)?,
) {
    val failed = task.state == DownloadState.FAILED
    val marks = rememberCoverMark(mark)
    val actions = actionsFor(task, service, mark, downloadSwipes(task, fileActions), onRetry, onPlay, onRevealLibrary, onRevealFolder, fileActions, onOtherFormat, onStartSelection)
    val shape = RoundedCornerShape(RowCorner)
    val retrying = failed && retryIn != null
    val subtitle = if (retrying) "${task.format.badge()} · ${stringResource(Res.string.downloads_state_retry, retryIn.orEmpty())}" else downloadSubtitle(task, waitingForWifi)
    val gesture = Modifier
        .padding(horizontal = DesignSpacing.Space8, vertical = DesignSpacing.Space2)
        .clip(shape)
        .then(if (selected) Modifier.background(selectedItemFill()) else Modifier)
        .multiSelectGesture(
            selecting = selecting,
            selected = selected,
            shape = shape,
            requestFocus = requestFocus,
            onFocusRequested = onFocusRequested,
            onToggle = onToggleSelected,
            onStartSelection = onStartSelection,
            onClick = if (task.state == DownloadState.COMPLETED) onPlay else null,
        )
    SwipeActionsRow(actions.takeUnless { selecting }, modifier) {
        MediaRow(
            title = task.title,
            modifier = gesture.a11yRowLabel(listOf(task.title, subtitle).joinToString(", ")),
            subtitle = subtitle,
            lead = MediaRowLead.Art(wide = task.format.isVideo, marks = { RowBadgeMarks(marks) }) { s ->
                ArtImage(task.thumbnailUrl, s) { ThumbPlaceholder(Symbols.Outlined.FileDownload, 22.dp) }
            },
            sourceIcon = when {
                retrying -> Symbols.Outlined.Schedule
                failed -> Symbols.Outlined.ErrorOutline
                else -> null
            },
            sourceIconTint = if (retrying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            progress = task.barProgress(),
            titleLines = 2,
            contentPadding = PaddingValues(start = DesignSpacing.Space8, top = RowVertical, bottom = RowVertical),
            contentModifier = Modifier.a11ySilent(),
        ) {
            if (selecting) {
                SelectionCheck(selected)
            } else {
                if (failed) {
                    FilledTonalIconButton(
                        onClick = onRetry,
                        // Retry is on the row's ⋮ too: Tab moves row to row. A remote enters the row for it.
                        modifier = Modifier.focusProperties { canFocus = platformIsTelevision }.tvExitSideways(),
                    ) { Icon(Symbols.Default.Refresh, stringResource(Res.string.retry)) }
                }
                MoreMenu(actions)
            }
        }
    }
}

/** The swipes of a finished [task]'s file; none before it is there to play. */
@Composable
private fun downloadSwipes(task: DownloadTask, fileActions: CompletedFileActions): Map<SwipeAction, () -> Unit> {
    val playback = LocalPlayback.current ?: return emptyMap()
    val uri = task.fileUri?.takeIf { task.state == DownloadState.COMPLETED } ?: return emptyMap()
    val file = remember(playback, task.id, uri) { playback.downloadedFile(task, uri) }
    val swipe = rememberPlayableActions(playback, file) { playback.downloadedItem(task, uri) }.swipe
    return fileActions.share?.let { swipe + (SwipeAction.Share to it) } ?: swipe
}

/** The row's second line: the format, then the state and what it has (percent, sizes, date), or the error on failures. */
@Composable
private fun downloadSubtitle(task: DownloadTask, waitingForWifi: Boolean): String {
    if (task.state == DownloadState.FAILED) return "${task.format.badge()} · ${downloadErrorText(task)}"
    val percent = task.progress?.let { "${(it * 100).toInt()}%" }
    val parts = when (task.state) {
        DownloadState.QUEUED -> listOf(stringResource(if (waitingForWifi) Res.string.downloads_state_waiting_wifi else Res.string.downloads_state_queued))
        DownloadState.PREPARING -> listOf(stringResource(Res.string.downloads_state_preparing))
        DownloadState.DOWNLOADING -> listOf(
            stringResource(Res.string.downloads_state_downloading),
            percent,
            task.sizes(),
        )
        DownloadState.PROCESSING -> listOf(stringResource(Res.string.downloads_state_processing), percent)
        DownloadState.PAUSED -> listOf(
            stringResource(Res.string.downloads_filter_paused),
            task.sizes(),
        )
        DownloadState.COMPLETED -> listOf(humanSize(task.totalBytes), formatShortDate(task.updatedAt))
        DownloadState.FAILED, DownloadState.CANCELED -> listOf(stringResource(Res.string.downloads_state_canceled))
    }
    return (listOf(task.format.badge()) + parts).filterNotNull().joinToString(" · ")
}

@Composable
private fun DownloadTask.sizes(): String? =
    if (totalBytes > 0) "${humanSize(downloadedBytes)} / ${humanSize(totalBytes)}" else null

private val DownloadFormat.isVideo: Boolean get() = this == DownloadFormat.VIDEO_MP4 || this == DownloadFormat.VIDEO_WEBM

@Composable
private fun downloadErrorText(task: DownloadTask): String = downloadErrorUiText(task).resolve()

/** A failed task's message off composition — the shell's download notification shows the card's text. */
suspend fun downloadErrorMessage(task: DownloadTask): String = downloadErrorUiText(task).load()

/** A failed task's message: a category the user acts on as its own text, else the origin-minted
 *  userMessage with its code, else "Something went wrong (code)". */
private fun downloadErrorUiText(task: DownloadTask): UiText {
    val code = task.errorCode ?: return task.errorMessage?.let(UiText::Plain) ?: UiText.Resource(Res.string.downloads_failed)
    return when {
        code == DownloadFolderAccessException.CODE -> UiText.Resource(Res.string.downloads_error_folder_access)
        code == NETWORK_CODE -> UiText.Resource(Res.string.downloads_error_offline)
        playabilityOf(code) == Playability.SignInRequired -> UiText.Resource(Res.string.playback_sign_in_required)
        playabilityOf(code) == Playability.Unavailable -> UiText.Resource(Res.string.playback_unavailable)
        playabilityOf(code) == Playability.RetryLater -> UiText.Resource(Res.string.playback_retry_later)
        task.errorMessage != null -> UiText.Plain("${task.errorMessage} ($code)")
        else -> errorText(code)
    }
}

/** The bar's fraction: downloading, processing and paused with a known one. Other states show none. */
private fun DownloadTask.barProgress(): Float? =
    progress?.takeIf { state == DownloadState.DOWNLOADING || state == DownloadState.PROCESSING || state == DownloadState.PAUSED }

private val LIBRARY_REGISTER_WAIT = 30.seconds

/** A download's file and link actions, each null when it doesn't apply (no Library row, no rename hook…). */
private class CompletedFileActions(
    val addToPlaylist: (() -> Unit)?,
    val share: (() -> Unit)?,
    val rename: (() -> Unit)?,
    val deleteFile: (() -> Unit)?,
)

@Composable
private fun completedFileActions(graph: AppGraph, task: DownloadTask, service: DownloadService, onRename: () -> Unit): CompletedFileActions {
    val store = graph.mediaStore
    val songActions = LocalSongActions.current
    // The service registers the file in the Library only after the task turns COMPLETED; a file outside
    // every Library folder never shows up, so the wait is bounded.
    val libraryItem by produceState<MediaStoreItem?>(null, store, task.state, task.fileUri) {
        if (store == null || task.state != DownloadState.COMPLETED) {
            value = null
            return@produceState
        }
        value = withTimeoutOrNull(LIBRARY_REGISTER_WAIT) {
            store.itemsChanges().onStart { emit(Unit) }.conflate().mapNotNull {
                try {
                    libraryItemOf(store, task)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Throwable) {
                    graph.logger?.fork("downloads", mapOf("taskId" to task.id))
                        ?.log(Logger.Level.WARN, "library lookup failed", failure)
                    null
                }
            }.first()
        }
    }
    val item = libraryItem
    val share = LocalShareYoutube.current
    val canRename = graph.fileRenaming != null && task.fileUri != null && task.state == DownloadState.COMPLETED
    return remember(item, songActions, share, canRename, onRename, service, task) {
        CompletedFileActions(
            addToPlaylist = if (item != null && songActions != null) ({ songActions.addToPlaylist(item) }) else null,
            share = task.youtubeVideoId?.let { videoId -> share?.let { { it(YtFeedItem.KIND_VIDEO, videoId) } } },
            rename = if (canRename) onRename else null,
            deleteFile = if (item != null && songActions?.canDelete == true) {
                { songActions.requestDelete(item) { service.remove(task.id) } }
            } else {
                null
            },
        )
    }
}

/** Renames a completed download's file in place, then re-points its task and its Library row at the new uri. */
@Composable
private fun RenameDownloadDialog(
    graph: AppGraph,
    renamer: FileRenaming,
    service: DownloadService,
    task: DownloadTask,
    onDismiss: () -> Unit,
) {
    val uri = task.fileUri ?: return
    val snackbar = LocalSnackbar.current
    val currentName by produceState<String?>(null, uri) {
        try {
            value = withContext(Dispatchers.IO) { renamer.nameOf(uri) } ?: ""
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Throwable) {
            graph.logger?.fork("download-rename", mapOf("taskId" to task.id))
                ?.log(Logger.Level.WARN, "reading a downloaded file's name failed", failure)
            snackbar(errorText(failure.errorCode() ?: "E70071").load())
            onDismiss()
        }
    }
    val name = currentName ?: return
    val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
    val extension = name.substring(dot)
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    FileNameDialog(name.substring(0, dot), extension, error = error, busy = busy, onDismiss = onDismiss) { stem ->
        busy = true
        error = null
        scope.launch {
            val log = graph.logger?.fork("download-rename", mapOf("taskId" to task.id))
            try {
                val store = graph.mediaStore
                val libraryItem = store?.let { libraryItemOf(it, task) }
                val newUri = withContext(Dispatchers.IO) { renamer.rename(uri, stem + extension) }
                service.relocate(task.id, newUri)
                if (store != null && libraryItem != null) store.relocateItem(libraryItem.id, Uri.parse(newUri))
                onDismiss()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Throwable) {
                log?.log(Logger.Level.WARN, "renaming a downloaded file failed", failure)
                error = errorText(failure.errorCode() ?: "E70070").load()
            } finally {
                busy = false
            }
        }
    }
}

/** The Library row of a completed download, by its exact file uri. */
private suspend fun libraryItemOf(store: BetterMediaStore, task: DownloadTask): MediaStoreItem? =
    task.fileUri?.let { uri -> store.findItemByUri(Uri.parse(uri)) }

private fun DownloadTask.toFeedItem() = YtFeedItem(
    kind = YtFeedItem.KIND_VIDEO,
    id = videoId,
    title = title,
    subtitleLine1 = artist,
    channelTitle = artist,
    thumbs = thumbnailUrl?.let { listOf(YtThumb(it)) } ?: emptyList(),
)

/** The containing folder of a `file://` uri, as a bucket uri; null for opaque uris (Android SAF
 *  `content://` documents, whose parent isn't derivable by string ops — those resolve via findItemByUri). */
private fun String.parentFolderUri(): String? =
    if (startsWith("file://")) substringBeforeLast('/').takeIf { it.length > "file://".length } else null

@Composable
private fun actionsFor(
    task: DownloadTask,
    service: DownloadService,
    mark: MediaUri?,
    swipe: Map<SwipeAction, () -> Unit>,
    onRetry: () -> Unit,
    onPlay: () -> Unit,
    onRevealLibrary: (() -> Unit)?,
    onRevealFolder: (() -> Unit)?,
    fileActions: CompletedFileActions,
    onOtherFormat: (() -> Unit)?,
    onSelect: () -> Unit,
): ItemActions {
    val otherFormat = stringResource(Res.string.download_other_format)
    val select = stringResource(Res.string.downloads_action_select)
    val entries = buildList<MenuEntry> {
        when (task.state) {
            DownloadState.QUEUED, DownloadState.PREPARING, DownloadState.DOWNLOADING, DownloadState.PROCESSING -> {
                add(MenuEntry(stringResource(Res.string.downloads_action_pause), MenuIcons.Pause) { service.pause(task.id) })
                add(MenuEntry(stringResource(Res.string.dialog_cancel), MenuIcons.Cancel) { service.cancel(task.id) })
            }
            DownloadState.PAUSED -> {
                add(MenuEntry(stringResource(Res.string.downloads_action_resume), MenuIcons.Resume) { service.resume(task.id) })
                add(MenuEntry(stringResource(Res.string.dialog_cancel), MenuIcons.Cancel) { service.cancel(task.id) })
            }
            DownloadState.FAILED -> {
                add(MenuEntry(stringResource(Res.string.retry), MenuIcons.Retry, onRetry))
                onOtherFormat?.let { add(MenuEntry(otherFormat, MenuIcons.OtherFormat, it)) }
                fileActions.share?.let { add(MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share, it)) }
                add(MenuEntry(stringResource(Res.string.menu_remove), MenuIcons.Remove) { service.remove(task.id) })
            }
            DownloadState.COMPLETED -> {
                add(MenuEntry(stringResource(Res.string.menu_play), MenuIcons.Play, onPlay))
                swipe[SwipeAction.PlayNext]?.let { add(MenuEntry(stringResource(Res.string.queue_next), MenuIcons.PlayNext, it)) }
                swipe[SwipeAction.AddToQueue]?.let { add(MenuEntry(stringResource(Res.string.queue_last), MenuIcons.AddToQueue, it)) }
                fileActions.addToPlaylist?.let { add(MenuEntry(stringResource(Res.string.menu_add_to_playlist), MenuIcons.AddToPlaylist, it)) }
                onOtherFormat?.let { add(MenuEntry(otherFormat, MenuIcons.OtherFormat, it)) }
                onRevealLibrary?.let { add(MenuEntry(stringResource(Res.string.downloads_action_reveal_library), MenuIcons.RevealInLibrary, it)) }
                val revealLabel = LocalRevealInFileManager.current?.label
                if (onRevealFolder != null && revealLabel != null) add(MenuEntry(stringResource(revealLabel), MenuIcons.RevealInFileManager, onRevealFolder))
                fileActions.rename?.let { add(MenuEntry(stringResource(Res.string.menu_rename), MenuIcons.Rename, it)) }
                fileActions.share?.let { add(MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share, it)) }
                add(MenuEntry(stringResource(Res.string.menu_remove), MenuIcons.Remove) { service.remove(task.id) })
                fileActions.deleteFile?.let { add(MenuEntry(stringResource(Res.string.menu_remove_from_disk), MenuIcons.Delete, it)) }
            }
            DownloadState.CANCELED -> {
                onOtherFormat?.let { add(MenuEntry(otherFormat, MenuIcons.OtherFormat, it)) }
                fileActions.share?.let { add(MenuEntry(stringResource(Res.string.cd_share), MenuIcons.Share, it)) }
                add(MenuEntry(stringResource(Res.string.menu_remove), MenuIcons.Remove) { service.remove(task.id) })
            }
        }
        add(MenuEntry(select, MenuIcons.Select, onSelect))
    }
    return ItemActions(entries, title = task.title, subtitle = task.artist, swipe = swipe, mark = mark, art = { task.thumbnailUrl })
}

private fun DownloadFormat.badge(): String = when (this) {
    DownloadFormat.MP3 -> "MP3"
    DownloadFormat.M4A -> "M4A"
    DownloadFormat.AUDIO_WEBM -> "OPUS"
    DownloadFormat.VIDEO_WEBM -> "WEBM"
    DownloadFormat.VIDEO_MP4 -> "MP4"
    DownloadFormat.SERVER_FILE -> "SERVER"
}

/** An epoch-millis instant as e.g. "Jul 31, 2026", in the device's time zone. */
@Composable
internal fun formatShortDate(epochMs: Long): String {
    val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    val month = stringArrayResource(Res.array.month_abbr)[dt.monthNumber - 1]
    return stringResource(Res.string.downloads_completed_date, month, dt.dayOfMonth, dt.year)
}

@Composable
private fun humanSize(bytes: Long): String {
    if (bytes <= 0) return stringResource(Res.string.download_size_mb, "0")
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1) {
        stringResource(Res.string.download_size_mb, "${(mb * 10).toLong() / 10.0}")
    } else {
        stringResource(Res.string.download_size_kb, "${bytes / 1024}")
    }
}

internal val MediaCardCorner = 6.dp // match the video thumbnail radius (RectThumb)
private val RowCorner = 10.dp
private val RowVertical = 6.dp // 8dp less the 2dp inset: the same row height as the Library's
private val FabClearance = 88.dp // bottom inset so the FAB doesn't cover the last row
