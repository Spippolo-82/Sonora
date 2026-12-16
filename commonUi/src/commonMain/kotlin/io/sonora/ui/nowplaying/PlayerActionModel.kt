package io.sonora.ui.nowplaying

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.player.PlayableItem
import io.ymusic.settings.AppSettings
import io.ymusic.settings.flow
import io.ymusic.settings.put
import io.ymusic.ui.DevicesSheet
import io.ymusic.ui.EqualizerFxSheet
import io.ymusic.ui.GoToArtistSheet
import io.ymusic.ui.HoldVideoOverlay
import io.ymusic.ui.InSheetRows
import io.ymusic.ui.LYRICS_PANEL
import io.ymusic.ui.LocalShareYoutube
import io.ymusic.ui.LocalYtPlaylistActions
import io.ymusic.ui.NowPlayingPanelSheet
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.PlaybackFxSheet
import io.ymusic.ui.PlayerAction
import io.ymusic.ui.PlayerOverflow
import io.ymusic.ui.SaveQueueDialog
import io.ymusic.ui.arrangeToggled
import io.ymusic.ui.devicesSlots
import io.ymusic.ui.goToTargets
import io.ymusic.ui.rememberNowPlayingPanel
import io.ymusic.ui.rememberPlayerSongActions
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The user's buttons that apply to what is playing, in their order, and the sheet or dialog one of them opened. */
@Stable
internal class PlayerActionModel(
    val available: List<Pair<PlayerAction, () -> Unit>>,
    val casting: Boolean,
    val sleepMs: Long?,
    val sleepArmed: Boolean,
    val quality: QualityChoices?,
    private val openState: MutableState<PlayerAction?>,
    /** The actions the user placed in the ⋯ menu. */
    val inMenu: Set<PlayerAction> = emptySet(),
    /** Adds what is playing to the playlist last used, on a long press of add-to-playlist. */
    val quickAdd: (() -> Unit)? = null,
) {
    var open: PlayerAction?
        get() = openState.value
        set(value) {
            openState.value = value
        }

    fun active(action: PlayerAction) = (action == PlayerAction.SleepTimer && sleepArmed) || (action == PlayerAction.Devices && casting)
}

/** The actions placed in the ⋯ menu, as [stored]. */
internal fun inMenu(stored: String): Set<PlayerAction> =
    stored.split(',').mapNotNull { key -> PlayerAction.entries.firstOrNull { it.key == key } }.toSet()

@Composable
internal fun rememberPlayerActionModel(coordinator: PlaybackCoordinator, onQueue: (() -> Unit)?): PlayerActionModel {
    val graph = coordinator.graph
    val player = coordinator.player
    val stored by remember(graph) { graph.settings.flow(AppSettings.playerActions) }.collectAsStateWithLifecycle()
    val layout = remember(stored) { arrangeToggled(stored, PlayerAction.entries) { it.key } }
    LaunchedEffect(stored) {
        // A list saved without Devices gets it first.
        if (stored.isNotEmpty() && stored.split(',').none { it.removePrefix("-") == PlayerAction.Devices.key }) {
            graph.settings.put(AppSettings.playerActions, PlayerAction.Devices.key + "," + stored)
        }
    }
    val queue by player.queue.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val status by player.status.collectAsStateWithLifecycle()
    val ytPlaylists = LocalYtPlaylistActions.current
    val playlistAdder = io.sonora.ui.playlists.LocalPlaylistAdder.current
    val menuStored by remember(graph) { graph.settings.flow(AppSettings.playerActionsInMenu) }.collectAsStateWithLifecycle()
    val queueVideoIds = remember(queue.items) { queue.items.mapNotNull { it.videoId }.distinct() }
    val songActions = rememberPlayerSongActions(coordinator, current)
    val targets = goToTargets(coordinator, current, status)
    val video = current as? PlayableItem.YtMedia
    val quality = qualityChoices(player)
    val share = LocalShareYoutube.current
    val shareTrack = io.sonora.ui.nowplaying.rememberNowPlayingShare(graph)
    val casting = coordinator.cast?.session?.collectAsStateWithLifecycle()?.value != null
    val hasDevices = coordinator.cast != null || devicesSlots(graph).isNotEmpty()
    val sleepMs by player.sleepTimerMs.collectAsStateWithLifecycle()
    val sleepAfterCurrent by player.sleepAfterCurrent.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val lyricsPanel = rememberNowPlayingPanel(graph, LYRICS_PANEL)
    val openState = remember { mutableStateOf<PlayerAction?>(null) }
    val open: (PlayerAction) -> () -> Unit = { action -> { openState.value = action } }
    val available = layout.filter { it.on }.mapNotNull { (action) ->
        val run: (() -> Unit)? = when (action) {
            PlayerAction.Devices -> if (hasDevices) open(action) else null
            PlayerAction.SleepTimer -> open(action)
            PlayerAction.Share -> shareTrack ?: current?.videoId?.let { id -> share?.let { { it(YtFeedItem.KIND_VIDEO, id) } } }
            PlayerAction.Lyrics -> lyricsPanel?.let { current?.let { open(action) } }
            PlayerAction.Queue -> onQueue
            PlayerAction.Quality -> quality?.takeIf { video != null }?.let { open(action) }
            PlayerAction.AddToPlaylist -> playlistAdder?.let { adder -> current?.let { item -> { adder.open { listOf(item) } } } }
                ?: songActions.addToPlaylist
            PlayerAction.Download -> songActions.download
            PlayerAction.Radio -> songActions.radio
            PlayerAction.GoToArtist -> if (current != null && (targets.artistSubject != null || targets.channel != null)) open(action) else null
            PlayerAction.Details -> video?.let { open(action) }
            PlayerAction.Speed, PlayerAction.Equalizer -> open(action)
            PlayerAction.SaveQueue -> if (graph.playHistory != null && queue.items.isNotEmpty()) open(action) else null
            PlayerAction.SaveQueueToYoutube -> ytPlaylists?.takeIf { queueVideoIds.isNotEmpty() }?.let { yt ->
                { scope.launch { yt.saveAsPlaylist(queueVideoIds) } }
            }
            PlayerAction.Reload -> if (current is PlayableItem.YtMedia || status.error != null) ({ player.reload() }) else null
        }
        run?.let { action to it }
    }
    val quickAdd = playlistAdder?.let { adder -> current?.let { item -> { adder.quickAdd { listOf(item) } } } }
    val model = PlayerActionModel(available, casting, sleepMs, sleepMs != null || sleepAfterCurrent, quality, openState, inMenu(menuStored), quickAdd)
    HoldVideoOverlay(model.open != null)
    return model
}

/** The sheet or dialog of the button [model] opened; the quality menu hangs on its own button instead. */
@Composable
internal fun PlayerActionSheets(coordinator: PlaybackCoordinator, model: PlayerActionModel) {
    val graph = coordinator.graph
    val player = coordinator.player
    val queue by player.queue.collectAsStateWithLifecycle()
    val current = queue.currentItem
    val status by player.status.collectAsStateWithLifecycle()
    val targets = goToTargets(coordinator, current, status)
    val video = current as? PlayableItem.YtMedia
    val sleepAfterCurrent by player.sleepAfterCurrent.collectAsStateWithLifecycle()
    val lastSleepMinutes by remember(graph) { graph.settings.flow(AppSettings.sleepTimerMinutes) }.collectAsStateWithLifecycle()
    val lyricsPanel = rememberNowPlayingPanel(graph, LYRICS_PANEL)
    val scope = rememberCoroutineScope()
    val close = { model.open = null }
    when (model.open) {
        PlayerAction.Devices -> DevicesSheet(coordinator, model.casting, close)
        PlayerAction.SleepTimer -> SleepTimerSheet(
            sleepMs = model.sleepMs,
            afterCurrent = sleepAfterCurrent,
            lastMinutes = lastSleepMinutes,
            onDismiss = close,
            onChoose = { choice ->
                close()
                applySleepChoice(coordinator, scope, choice)
            },
        )
        PlayerAction.GoToArtist -> current?.let { GoToArtistSheet(coordinator, it, status, targets, close) }
        PlayerAction.Details -> video?.let { VideoDetails(coordinator, it.videoId, close) }
        PlayerAction.Lyrics -> lyricsPanel?.let { NowPlayingPanelSheet(it, close) }
        PlayerAction.Speed -> PlaybackFxSheet(player, close)
        PlayerAction.Equalizer -> EqualizerFxSheet(graph, close)
        PlayerAction.SaveQueue -> SaveQueueDialog(coordinator, queue, close)
        else -> Unit
    }
}

/** The quality menu of [model], hung on the Quality button it is composed beside. */
@Composable
internal fun PlayerQualityMenu(coordinator: PlaybackCoordinator, model: PlayerActionModel) {
    val choices = model.quality ?: return
    QualityMenu(model.open == PlayerAction.Quality, choices.options, choices.selectedId, onSelect = {
        coordinator.player.selectVideoQuality(it)
        model.open = null
    }, onDismiss = { model.open = null })
}

/** The sleep timer's time left, as the button shows it beside its icon. */
@Composable
internal fun SleepCountdown(model: PlayerActionModel, action: PlayerAction) {
    val left = model.sleepMs
    if (action != PlayerAction.SleepTimer || left == null) return
    val seconds = (left + 999) / 1000
    Text(
        "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}",
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        color = LocalContentColor.current,
    )
}

/** The buttons, other than those [shown] already, that the ⋮ sheet offers as tiles. */
@Composable
internal fun PlayerActionModel.overflow(shown: Set<PlayerAction>): List<PlayerOverflow> {
    val picked = remember(available, shown) { available.filter { it.first !in shown && it.first !in InSheetRows } }
    val labels = picked.map { stringResource(it.first.label) }
    val painters = picked.map { it.first.painter(casting) }
    return remember(picked, labels, painters) {
        picked.mapIndexed { index, (_, run) -> PlayerOverflow(painters[index], labels[index], run) }
    }
}
