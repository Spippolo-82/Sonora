package io.sonora.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * [value] as first shown, kept while the screen stays: what arrives later on its own (an automatic refresh, a list
 * read again) does not swap it under the user's eyes. It takes every value until a [settled] one (every part of it
 * answered) is shown. When [renewal] changes, such as a refresh the user asked for or a source switched on or off,
 * it takes the value if it already differs (by [key]), else the first one that does.
 */
@Composable
internal fun <T> rememberSteady(value: List<T>?, settled: Boolean, renewal: Any?, key: (T) -> Any): List<T>? {
    val held = remember { SteadyHolder<T>() }
    val keys = value?.map(key)
    val differs = keys != held.keys
    val takes = when {
        held.renewal != renewal -> {
            held.renewal = renewal
            held.accepting = !differs
            differs
        }
        !held.settled || held.value.isNullOrEmpty() -> true
        else -> held.accepting && differs
    }
    if (takes) {
        held.value = value
        held.keys = keys
        held.settled = settled
        if (settled) held.accepting = false
    }
    return held.value
}

private class SteadyHolder<T> {
    var value: List<T>? = null
    var keys: List<Any>? = null
    var renewal: Any? = null
    var accepting = false
    var settled = false
}
