package io.ymusic.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Back steps a section's own screen takes (a drilled-in folder, an opened playlist) before App's
 * back leaves the section. App consults it after overlays and layers, so it serves every platform's
 * back path (Android's system back, desktop's back shortcut), not just Android's dispatcher.
 */
@Stable
internal class NestedBackStack {
    private val entries = mutableStateListOf<NestedBackStep>()

    val active: Boolean get() = entries.isNotEmpty()

    /** Whether the next step brings its screen back to its own first page. */
    val atLastStep: Boolean get() = entries.lastOrNull()?.last == true

    /** Runs the most recently registered step; false when none is registered. */
    fun back(): Boolean {
        val step = entries.lastOrNull() ?: return false
        step.run()
        return true
    }

    fun add(step: NestedBackStep) {
        entries.add(step)
    }

    fun remove(step: NestedBackStep) {
        entries.remove(step)
    }
}

internal class NestedBackStep(val last: Boolean, val run: () -> Unit)

internal val LocalNestedBack = staticCompositionLocalOf<NestedBackStack?> { null }

@Composable
internal fun NestedBackHandler(enabled: Boolean, last: Boolean = false, onBack: () -> Unit) {
    val stack = LocalNestedBack.current ?: return
    val latest by rememberUpdatedState(onBack)
    DisposableEffect(stack, enabled, last) {
        if (!enabled) return@DisposableEffect onDispose {}
        val step = NestedBackStep(last) { latest() }
        stack.add(step)
        onDispose { stack.remove(step) }
    }
}
