package io.ymusic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.sonora.core.design.MenuEntry
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.design.ShowcaseFactKind
import io.sonora.ui.library.LibraryThumb
import io.ymusic.player.formatProgressClock
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.PlayAgainSession
import io.ymusic.ui.playhistory.PlayAgainSource
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.downloads_filter_all
import io.ymusic.ui.resources.menu_play_from_beginning
import io.ymusic.ui.resources.menu_remove
import io.ymusic.ui.resources.play_again_earlier
import io.ymusic.ui.resources.play_again_empty
import io.ymusic.ui.resources.play_again_on_device
import io.ymusic.ui.resources.play_again_removed
import io.ymusic.ui.resources.play_again_resume
import io.ymusic.ui.resources.play_again_resume_at
import io.ymusic.ui.resources.play_again_this_week
import io.ymusic.ui.resources.play_again_today
import io.ymusic.ui.resources.play_again_track_of
import io.ymusic.ui.resources.play_again_yesterday
import io.ymusic.ui.resources.source_local
import io.ymusic.ui.resources.source_podcasts
import io.ymusic.ui.resources.source_server
import io.ymusic.ui.resources.source_youtube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import projectcommon.error.TechnicalException
import projectcommon.log.captureUnlessEnvironmental
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** "Play again" (legacy Rewind playlist): the queues played lately, newest first; a tap resumes one. */
@Composable
fun PlayAgainScreen(graph: AppGraph, coordinator: PlaybackCoordinator) {
    val store = graph.playHistory?.playAgain
    val log = remember { graph.logger?.fork("play-again") }
    val scope = rememberCoroutineScope()
    val showSnackbar = LocalSnackbar.current
    var sessions by remember { mutableStateOf<List<PlayAgainSession>?>(null) }
    var errorCode by remember { mutableStateOf<String?>(null) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var reloads by remember { mutableIntStateOf(0) }
    var filter by remember { mutableStateOf<PlayAgainSource?>(null) }
    var hidden by remember { mutableStateOf(emptySet<String>()) }
    val showUndo = LocalUndoSnackbar.current
    val removedLabel = stringResource(Res.string.play_again_removed)

    if (store == null) {
        EmptyState(stringResource(Res.string.play_again_empty), icon = Symbols.Outlined.History, onReload = null)
        return
    }
    LaunchedEffect(store, reloads) {
        store.changes.onStart { emit(Unit) }.collectLatest {
            try {
                sessions = store.sessions()
                errorCode = null
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureUnlessEnvironmental(TechnicalException("E60060", "play-again list failed to load", cause = e))
                errorCode = "E60060"
            }
        }
    }
    actionError?.let { code ->
        val message = errorMessage(code)
        LaunchedEffect(code, message) {
            showSnackbar(message)
            actionError = null
        }
    }

    fun runAction(session: PlayAgainSession, code: String, what: String, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureError(TechnicalException(code, what, cause = e), prop = mapOf("queueId" to session.queueId))
                actionError = code
            }
        }
    }

    fun remove(session: PlayAgainSession) {
        val id = session.queueId
        hidden = hidden + id
        // Deleted once the undo can no longer come, on the app's scope so leaving the page still deletes it.
        val pending = graph.processScope.launch {
            delay(UNDO_WINDOW)
            try {
                store.delete(id)
            } catch (c: CancellationException) {
                throw c
            } catch (e: Exception) {
                log?.captureError(TechnicalException("E60062", "play-again session failed to delete", cause = e), prop = mapOf("queueId" to id))
                hidden = hidden - id
            }
        }
        showUndo(removedLabel) {
            pending.cancel()
            hidden = hidden - id
        }
    }

    fun restore(session: PlayAgainSession, fromBeginning: Boolean) =
        runAction(session, "E60061", "play-again queue failed to restore") {
            coordinator.playAgain(session, fromBeginning)
        }

    val gridState = rememberLazyGridState()
    TrackScroll { gridState.canScrollBackward }
    val code = errorCode
    val all = sessions?.filter { it.queueId !in hidden }
    val present = all.orEmpty().flatMapTo(LinkedHashSet()) { it.sources }
    val active = filter?.takeIf { it in present }
    val list = all?.filter { active == null || active in it.sources }
    when {
        code != null -> ErrorState(code) { reloads++ }
        list == null -> CenteredBox { PageLoadingIndicator() }
        list.isEmpty() -> EmptyState(stringResource(Res.string.play_again_empty), icon = Symbols.Outlined.History, onReload = null)
        else -> LazyVerticalGrid(
            columns = railStableAdaptive(PlayAgainCardMinWidth),
            modifier = Modifier.fillMaxSize().itemList(),
            state = gridState,
            contentPadding = PaddingValues(
                start = DesignSpacing.Space16,
                end = DesignSpacing.Space16,
                top = DesignSpacing.Space16,
                bottom = DesignSpacing.Space16 + LocalMiniPlayerInset.current,
            ),
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
            verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
        ) {
            item(key = "showcase", span = { GridItemSpan(maxLineSpan) }) {
                Box(
                    Modifier.layout { measurable, constraints ->
                        val side = DesignSpacing.Space16.roundToPx()
                        val placeable = measurable.measure(constraints.copy(maxWidth = constraints.maxWidth + 2 * side, minWidth = constraints.minWidth + 2 * side))
                        layout(constraints.maxWidth, placeable.height - side) { placeable.place(-side, -side) }
                    },
                ) {
                    Showcase(list.take(5), busy = false, key = { it.queueId }, atTop = true) { session ->
                        ShowcaseSlide(
                            title = session.label ?: session.title,
                            subtitle = if (session.label != null) session.title else session.subtitle,
                            facts = sessionFacts(session.copy(label = null, subtitle = null), formatProgressClock(session.positionMs)),
                            art = session.thumbnailUrl,
                            onOpen = { restore(session, fromBeginning = false) },
                            primary = ShowcaseAction(Symbols.Default.PlayArrow, stringResource(Res.string.play_again_resume), onClick = { restore(session, fromBeginning = false) }),
                            secondary = ShowcaseAction(Symbols.Default.Replay, stringResource(Res.string.menu_play_from_beginning), onClick = { restore(session, fromBeginning = true) }),
                        ) { ArtImage(session.thumbnailUrl, ShowcaseCoverShape) { ThumbPlaceholder(Symbols.Default.MusicNote, 48.dp) } }
                    }
                }
            }
            if (present.size > 1) {
                item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8)) {
                        AppChip(stringResource(Res.string.downloads_filter_all), selected = active == null) { filter = null }
                        PlayAgainSource.entries.filter { it in present }.forEach { source ->
                            AppChip(stringResource(source.label), selected = active == source) { filter = source }
                        }
                    }
                }
            }
            val zone = TimeZone.currentSystemDefault()
            val today = Clock.System.now().toLocalDateTime(zone).date.toEpochDays()
            list.groupBy { Age.of(today - Instant.fromEpochMilliseconds(it.updatedAt).toLocalDateTime(zone).date.toEpochDays()) }
                .entries.sortedBy { it.key }
                .forEach { (age, group) ->
                    item(key = "age:$age", span = { GridItemSpan(maxLineSpan) }) {
                        Text(stringResource(age.label), style = ShelfTitleStyle, modifier = Modifier.padding(top = DesignSpacing.Space8))
                    }
                    items(group, key = { it.queueId }) { session ->
                        SwipeToRemove(onRemove = { remove(session) }, modifier = Modifier.animateItem()) {
                            PlayAgainCard(
                                session,
                                modifier = Modifier,
                                onPlay = { restore(session, fromBeginning = false) },
                                onPlayFromBeginning = { restore(session, fromBeginning = true) },
                                onRemove = { remove(session) },
                            )
                        }
                    }
                }
        }
    }
}

private val UNDO_WINDOW = 11.seconds

/** A card that a swipe either way removes, showing a delete mark in the space it leaves. */
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState()
    val remove by rememberUpdatedState(onRemove)
    LaunchedEffect(state.currentValue) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) remove()
    }
    val shape = RoundedCornerShape(MediaCardCorner)
    SwipeToDismissBox(
        state,
        modifier = modifier,
        backgroundContent = {
            val direction = state.dismissDirection
            if (direction == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, shape).padding(horizontal = DesignSpacing.Space24),
                contentAlignment = if (direction == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Icon(Symbols.Outlined.Delete, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        },
    ) { content() }
}

/** How long ago a card was last played, as its heading groups it. */
private enum class Age(val label: StringResource) {
    Today(Res.string.play_again_today),
    Yesterday(Res.string.play_again_yesterday),
    ThisWeek(Res.string.play_again_this_week),
    Earlier(Res.string.play_again_earlier),
    ;

    companion object {
        fun of(daysAgo: Long): Age = when {
            daysAgo <= 0 -> Today
            daysAgo == 1L -> Yesterday
            daysAgo < 7 -> ThisWeek
            else -> Earlier
        }
    }
}

private val PlayAgainSource.label: StringResource
    get() = when (this) {
        PlayAgainSource.YouTube -> Res.string.source_youtube
        PlayAgainSource.Server -> Res.string.source_server
        PlayAgainSource.Device -> Res.string.source_local
        PlayAgainSource.Podcast -> Res.string.source_podcasts
    }

/** One column on a phone; side-by-side cards on a wide window. */
private val PlayAgainCardMinWidth = 340.dp
private val StripTileSize = 30.dp

/** Room kept for the "+N" label after the tiles (three digits at the sub style). */
private val StripMoreLabelWidth = 32.dp

/** A saved queue: its current item, a strip of the queue around it (played dimmed, current ringed), Resume. */
@Composable
private fun PlayAgainCard(
    session: PlayAgainSession,
    modifier: Modifier,
    onPlay: () -> Unit,
    onPlayFromBeginning: () -> Unit,
    onRemove: () -> Unit,
) {
    val fromBeginning = stringResource(Res.string.menu_play_from_beginning)
    val remove = stringResource(Res.string.menu_remove)
    val cardShape = RoundedCornerShape(MediaCardCorner)
    // The list's item stop: Shift+F10 on it opens its ⋮.
    Column(
        modifier
            .fillMaxWidth()
            .focusRing(cardShape)
            .focusable()
            .semantics(mergeDescendants = true) {}
            .background(DesignColors.SettingsCard, cardShape)
            .border(1.dp, DesignColors.Divider, cardShape)
            .padding(start = DesignSpacing.Space16, end = DesignSpacing.Space4, top = DesignSpacing.Space8, bottom = DesignSpacing.Space16),
        verticalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space16),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = DesignSpacing.Space8),
        ) {
            LibraryThumb(Symbols.Default.MusicNote, badge = null, artUrl = session.thumbnailUrl)
            Column(Modifier.weight(1f)) {
                Text(
                    session.label ?: session.title,
                    style = ListTitleStyle.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    sessionLine(session, formatProgressClock(session.positionMs)),
                    style = ListSubStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = DesignSpacing.Space4)
                        .spokenAs(sessionLine(session, spokenDuration(session.positionMs))),
                )
            }
            MoreMenu(ItemActions(listOf(MenuEntry(fromBeginning, MenuIcons.PlayFromBeginning, onPlayFromBeginning), MenuEntry(remove, MenuIcons.Remove, onRemove))))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DesignSpacing.Space8),
            modifier = Modifier.padding(end = DesignSpacing.Space8),
        ) {
            QueueStrip(session, Modifier.weight(1f).a11ySilent())
            PlayPill(Symbols.Default.PlayArrow, stringResource(Res.string.play_again_resume), filled = false, onClick = onPlay)
        }
    }
}

@Composable
private fun QueueStrip(session: PlayAgainSession, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val gap = DesignSpacing.Space4
        // Whole tiles only: the ones that don't fit fold into the "+N" label, never a squeezed tile.
        val fit = ((maxWidth - StripMoreLabelWidth + gap) / (StripTileSize + gap)).toInt().coerceAtLeast(1)
        val currentOffset = session.queueIndex - session.stripStart
        val first = (currentOffset - fit + 1).coerceIn(0, (session.stripThumbs.size - 1).coerceAtLeast(0))
        val shown = session.stripThumbs.drop(first).take(fit)
        val more = session.queueSize - session.stripStart - first - shown.size
        Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
            val tileShape = RoundedCornerShape(10.dp)
            shown.forEachIndexed { offset, url ->
                val index = session.stripStart + first + offset
                Box(
                    Modifier
                        .size(StripTileSize)
                        .alpha(if (index < session.queueIndex) 0.35f else 1f)
                        .then(
                            if (index == session.queueIndex) Modifier.border(1.dp, DesignColors.Accent, tileShape) else Modifier,
                        )
                        .padding(if (index == session.queueIndex) 1.5.dp else 0.dp)
                        .clip(tileShape),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtImage(url, tileShape) { ThumbPlaceholder(Symbols.Default.MusicNote, 14.dp) }
                }
            }
            if (more > 0) {
                Text(
                    "+$more",
                    style = ListSubStyle.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.padding(start = DesignSpacing.Space4),
                )
            }
        }
    }
}

/**
 * "artist · 7 of 32" — or "artist · Resume at 1:12:40" when left mid-item, the time as [resumeAt]. A card named
 * after its playlist leads with the song it was left on.
 */
@Composable
private fun sessionLine(session: PlayAgainSession, resumeAt: String): String =
    sessionFacts(session, resumeAt).joinToString(" · ") { it.text }

@Composable
private fun sessionFacts(session: PlayAgainSession, resumeAt: String): List<ShowcaseFact> {
    // Under a second the clock reads 0:00 — that is the track's start, not a resume point.
    val position = if (session.resumesMidItem && session.positionMs >= 1_000L) {
        stringResource(Res.string.play_again_resume_at, resumeAt)
    } else {
        stringResource(Res.string.play_again_track_of, session.queueIndex + 1, session.queueSize)
    }
    val device = session.device?.let { stringResource(Res.string.play_again_on_device, it) }
    val song = if (session.label != null) session.title else null
    return listOfNotNull(
        song?.let { ShowcaseFact(it) },
        session.subtitle?.let { ShowcaseFact(it) },
        ShowcaseFact(position, ShowcaseFactKind.Progress),
        device?.let { ShowcaseFact(it) },
    )
}
