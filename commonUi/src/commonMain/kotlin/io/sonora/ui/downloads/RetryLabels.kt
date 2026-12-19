package io.sonora.ui.downloads

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.downloads_in_hours
import io.ymusic.ui.resources.downloads_in_minutes
import io.ymusic.ui.resources.downloads_in_soon
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private const val TICK_MS = 5_000L
private const val MINUTE_MS = 60_000L
private const val HOUR_MINUTES = 60

/** The time now in epoch milliseconds, brought up to date every few seconds while [ticking]. */
@Composable
internal fun rememberNowMs(ticking: Boolean): Long {
    var now by remember { mutableLongStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(ticking) {
        while (ticking) {
            now = Clock.System.now().toEpochMilliseconds()
            delay(TICK_MS)
        }
    }
    return now
}

/** How long until [atMs], in wide steps: "in a few seconds", "in 5 min", "in 1 h". */
@Composable
internal fun inText(atMs: Long, nowMs: Long): String {
    val left = atMs - nowMs
    if (left < MINUTE_MS) return stringResource(Res.string.downloads_in_soon)
    val minutes = ((left + MINUTE_MS - 1) / MINUTE_MS).toInt()
    if (minutes < HOUR_MINUTES) return pluralStringResource(Res.plurals.downloads_in_minutes, minutes, minutes)
    val hours = (minutes + HOUR_MINUTES / 2) / HOUR_MINUTES
    return pluralStringResource(Res.plurals.downloads_in_hours, hours, hours)
}
