package io.sonora.ui.nowplaying

import androidx.compose.runtime.Immutable
import io.sonora.core.design.NowPlayingActionSlot
import io.sonora.core.design.NowPlayingLineSlot
import io.sonora.core.design.UiExtensionRegistry
import io.ymusic.player.LoopMode
import io.ymusic.player.PlayableItem
import io.ymusic.player.PlaybackStatus
import io.ymusic.player.Player
import io.ymusic.player.PlayerError
import io.ymusic.player.Progress
import io.ymusic.player.QueueState
import io.ymusic.settings.AppSettings
import io.ymusic.settings.SettingsStore
import io.ymusic.settings.flow
import io.ymusic.ui.cycled
import io.ymusic.ui.showsPause
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** What Now Playing shows of the player, apart from the position: that ticks on [NowPlayingStateHolder.progress]. */
@Immutable
internal data class NowPlayingUiState(val status: PlaybackStatus, val queue: QueueState) {
    val current: PlayableItem? get() = queue.currentItem
    val showsPause: Boolean get() = status.showsPause()
    val error: PlayerError? get() = status.error
    val currentIndex: Int get() = queue.currentIndex
    val total: Int get() = queue.displayTotal
    val shuffle: Boolean get() = queue.shuffle
    val loopMode: LoopMode get() = queue.loopMode
}

/**
 * Now Playing's state and commands over [player], with no Compose in it: the screen's layouts read the flows and
 * call the commands, so what they draw does not depend on how the player is reached. [scope] lives as long as the
 * screen; the slot lists follow [uiExtensions] while it does.
 */
internal class NowPlayingStateHolder(
    private val player: Player,
    settings: SettingsStore,
    uiExtensions: UiExtensionRegistry,
    scope: CoroutineScope,
) {
    val state: StateFlow<NowPlayingUiState> = combine(player.status, player.queue, ::NowPlayingUiState)
        .stateIn(scope, SharingStarted.Eagerly, NowPlayingUiState(player.status.value, player.queue.value))

    val progress: StateFlow<Progress> = player.progress

    val stopAfterCurrent: StateFlow<Boolean> = player.sleepAfterCurrent

    val actionSlots: StateFlow<List<NowPlayingActionSlot>> =
        uiExtensions.observe<NowPlayingActionSlot>().stateIn(scope, SharingStarted.Eagerly, uiExtensions.slots())

    val lineSlots: StateFlow<List<NowPlayingLineSlot>> =
        uiExtensions.observe<NowPlayingLineSlot>().stateIn(scope, SharingStarted.Eagerly, uiExtensions.slots())

    val lyricLine: StateFlow<Boolean> = settings.flow(AppSettings.playerLyricLine)

    val bars: StateFlow<Boolean> = settings.flow(AppSettings.playerBars)

    fun togglePlay() = player.togglePlay()

    fun skipNext() = player.skipNext()

    fun skipPrevious() = player.skipPrev()

    fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    fun rewind() = player.seekTo((player.progress.value.positionMs - SKIP_STEP_MS).coerceAtLeast(0))

    fun forward() = player.seekTo(player.progress.value.positionMs + SKIP_STEP_MS)

    fun setShuffle(enabled: Boolean) = player.setShuffle(enabled)

    fun cycleLoopMode() = player.setLoopMode(player.queue.value.loopMode.cycled())

    fun playAt(index: Int) = player.playAt(index)

    fun moveInQueue(from: Int, to: Int) = player.move(from, to)

    fun loadMore() = player.loadMore()

    fun setStopAfterCurrent(enabled: Boolean) = player.setSleepAfterCurrent(enabled)

    private companion object {
        const val SKIP_STEP_MS = 10_000L
    }
}
