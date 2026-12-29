package io.ymusic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.ScreenCache
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.shelves_refresh_failed
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal val LocalScreenCache = staticCompositionLocalOf<ScreenCache?> { null }

/** How long a screen keeps showing its saved content before fresh content replaces it. */
internal val CALM_REFRESH = 3.seconds

internal val LocalShelfLog = staticCompositionLocalOf<Logger?> { null }

internal typealias ShelfRefresh = io.sonora.core.design.ShelfRefresh

internal val LocalShelfRefresh = io.sonora.core.design.LocalShelfRefresh

/**
 * A shelf's content: the saved one at once, then the fresh one; [error] only when there is nothing to show, [stale]
 * while the saved content stays because it could not refresh.
 */
internal class CachedLoad<T>(val value: T?, val error: Throwable?, val stale: Boolean)

/** One kind of shelf content as text for [ScreenCache]. */
internal class ShelfCodec<T>(val encode: (T) -> String, val decode: (String) -> T)

/**
 * [load]'s result under [key], starting from what [key] held last so a screen opens filled; a fresh result
 * replaces it and is saved. A failed refresh keeps the saved content and tells [LocalShelfRefresh].
 */
@Composable
internal fun <T> rememberCachedLoad(
    key: String,
    codec: ShelfCodec<T>,
    retry: Int,
    refresh: ShelfRefresh? = LocalShelfRefresh.current,
    maxSavedAgeMs: Long? = null,
    load: suspend () -> T,
): CachedLoad<T> {
    val cache = LocalScreenCache.current
    val log = LocalShelfLog.current
    val attempt = refresh?.attempt ?: 0
    val asked by rememberUpdatedState(refresh?.asked ?: 0)
    // The text [value] was decoded from or encoded to: another screen may write a newer text under the same key.
    var shownText by remember(key) { mutableStateOf(cache?.peek(key)) }
    var value by remember(key) { mutableStateOf(shownText?.let { decodeSaved(codec, key, it, log) }) }
    var error by remember(key) { mutableStateOf<Throwable?>(null) }
    var stale by remember(key) { mutableStateOf(false) }
    val policy = LocalSyncPolicy.current
    val openedWith = remember(key) { retry to attempt }
    val askedAtOpen = remember(key) { asked }
    LaunchedEffect(key, retry, attempt) {
        val opened = TimeSource.Monotonic.markNow()
        refresh?.loading(key)
        try {
            if (value == null) {
                cache?.read(key)?.let { text ->
                    decodeSaved(codec, key, text, log)?.let {
                        value = it
                        shownText = text
                    }
                }
            }
            val savedAt = cache?.savedAt(key)
            val young = maxSavedAgeMs == null || (savedAt != null && Clock.System.now().toEpochMilliseconds() - savedAt < maxSavedAgeMs)
            if (value != null && openedWith == (retry to attempt) && policy != null && young && policy.keepsSaved(savedAt)) {
                refresh?.refreshed(key)
                return@LaunchedEffect
            }
            val fresh = try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "shelf $key could not refresh", e)
                if (value != null) {
                    stale = true
                    refresh?.failed(key, asked = retry != openedWith.first || asked != askedAtOpen)
                }
                error = e
                return@LaunchedEffect
            }
            val text = try {
                codec.encode(fresh)
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "shelf $key could not be encoded", e)
                null
            }
            val unchanged = value != null && text != null && text == shownText
            if (!unchanged) {
                if (value != null) delay(CALM_REFRESH - opened.elapsedNow())
                value = fresh
                shownText = text
            }
            error = null
            stale = false
            refresh?.refreshed(key)
            try {
                if (text != null) cache?.write(key, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.log(Logger.Level.WARN, "shelf $key could not be saved", e)
            }
        } finally {
            refresh?.settled(key)
        }
    }
    return CachedLoad(value, if (value == null) error else null, stale)
}

private fun <T> decodeSaved(codec: ShelfCodec<T>, key: String, text: String, log: Logger?): T? = try {
    codec.decode(text)
} catch (e: Exception) {
    log?.log(Logger.Level.WARN, "saved shelf $key could not be read", e)
    null
}

/**
 * Shown above a screen's shelves while they show saved content because they could not refresh, when that matters:
 * see [ShelfRefresh.showsNotice].
 */
@Composable
internal fun StaleShelvesNotice(refresh: ShelfRefresh) {
    if (refresh.showsNotice) {
        StaleContentNotice(stringResource(Res.string.shelves_refresh_failed), stringResource(Res.string.nd_retry), refresh::retry)
    }
}

/** [text] over content that is only the saved one, with the [action] that helps. */
@Composable
internal fun StaleContentNotice(text: String, action: String, onAction: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Symbols.Outlined.CloudOff, null, modifier = Modifier.size(20.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}
