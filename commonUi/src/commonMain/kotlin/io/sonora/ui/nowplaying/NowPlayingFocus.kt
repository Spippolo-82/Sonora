package io.sonora.ui.nowplaying

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import io.ymusic.ui.VideoOverlayNative
import kotlinx.coroutines.launch

internal val LocalOpenChannel = staticCompositionLocalOf<(url: String, title: String) -> Unit> { { _, _ -> } }

internal val LocalOpenLogin = staticCompositionLocalOf<() -> Unit> { {} }

/** The overlay control a [FocusCatcher] hands focus to: play/pause. */
internal val LocalOverlayEntryFocus = staticCompositionLocalOf<FocusRequester?> { null }

/** The video overlay's seek bar, where a [FocusCatcher] sends Left/Right. */
internal val LocalOverlaySeekFocus = staticCompositionLocalOf<FocusRequester?> { null }

/**
 * Without touch, focus must never fall out of Now Playing: when the focused control goes away (Full screen swaps the
 * layout, auto-hidden controls leave composition), a catcher takes focus so keys cannot reach anything else composed.
 * It can take focus only while armed, so it is never a D-pad target otherwise; any key on it brings the controls back
 * and moves focus to the first one, or to the seek bar for Left/Right.
 */
@Composable
internal fun FocusCatcher(content: @Composable () -> Unit) {
    val catcher = remember { FocusRequester() }
    val entry = remember { FocusRequester() }
    val seekBar = remember { FocusRequester() }
    var enterSeekBar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var armed by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf(false) }
    var rootHasFocus by remember { mutableStateOf(false) }
    var enterControls by remember { mutableStateOf(0) }
    LaunchedEffect(enterControls) {
        if (enterControls == 0) return@LaunchedEffect
        // The controls compose a frame or two after show(); hand focus over once play/pause exists.
        repeat(ENTRY_FOCUS_FRAMES) {
            withFrameNanos { }
            if (enterSeekBar && seekBar.requestFocus(FocusDirection.Enter)) return@LaunchedEffect
            if (entry.requestFocus(FocusDirection.Enter)) return@LaunchedEffect
        }
    }
    Box(
        Modifier.fillMaxSize()
            .onFocusChanged { state ->
                rootHasFocus = state.hasFocus
                if (state.hasFocus) return@onFocusChanged
                // A frame later, in case focus was only moving between controls.
                scope.launch {
                    withFrameNanos { }
                    if (rootHasFocus) return@launch
                    armed = true
                    withFrameNanos { }
                    catcher.requestFocus(FocusDirection.Enter)
                }
            }
            .focusGroup(),
    ) {
        Box(
            Modifier.size(1.dp)
                .focusProperties { canFocus = armed }
                .focusRequester(catcher)
                .onFocusChanged { state ->
                    if (state.isFocused) {
                        held = true
                    } else if (held) {
                        held = false
                        armed = false
                    }
                }
                .onKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        VideoOverlayNative.show()
                        enterSeekBar = event.key == Key.DirectionLeft || event.key == Key.DirectionRight
                        enterControls++
                    }
                    true
                }
                .focusable(),
        )
        CompositionLocalProvider(LocalOverlayEntryFocus provides entry, LocalOverlaySeekFocus provides seekBar) { content() }
    }
}

private const val ENTRY_FOCUS_FRAMES = 10
