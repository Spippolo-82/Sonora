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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal val LocalScreenCache = staticCompositionLocalOf<ScreenCache?> { null }

/** How long a screen keeps showing its saved content before fresh content replaces it. */
internal val CALM_REFRESH = 3.seconds

internal val LocalShelfLog = staticCompositionLocalOf<Logger?> { null }

/** The shelves of one screen: which kept showing saved content after their refresh failed, and a retry for all. */
internal class ShelfRefresh {
    var attempt by mutableIntStateOf(0)
    val stale = mutableStateMapOf<String, Unit>()
}

internal val LocalShelfRefresh = staticCompositionLocalOf<ShelfRefresh?> { null }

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
    load: suspend () -> T,
): CachedLoad<T> {
    val cache = LocalScreenCache.current
    val log = LocalShelfLog.current
    val attempt = refresh?.attempt ?: 0
    // The text [value] was decoded from or encoded to: another screen may write a newer text under the same key.
    var shownText by remember(key) { mutableStateOf(cache?.peek(key)) }
    var value by remember(key) { mutableStateOf(shownText?.let { decodeSaved(codec, key, it, log) }) }
    var error by remember(key) { mutableStateOf<Throwable?>(null) }
    var stale by remember(key) { mutableStateOf(false) }
    val policy = LocalSyncPolicy.current
    val openedWith = remember(key) { retry to attempt }
    LaunchedEffect(key, retry, attempt) {
        val opened = TimeSource.Monotonic.markNow()
        if (value == null) {
            cache?.read(key)?.let { text ->
                decodeSaved(codec, key, text, log)?.let {
                    value = it
                    shownText = text
                }
            }
        }
        if (value != null && openedWith == (retry to attempt) && policy != null && policy.keepsSaved(cache?.savedAt(key))) {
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
                refresh?.stale?.put(key, Unit)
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
        refresh?.stale?.remove(key)
        try {
            if (text != null) cache?.write(key, text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "shelf $key could not be saved", e)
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

/** Shown above a screen's shelves while some show saved content because they could not refresh. */
@Composable
internal fun StaleShelvesNotice(refresh: ShelfRefresh) {
    if (refresh.stale.isEmpty()) return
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
                stringResource(Res.string.shelves_refresh_failed),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            TextButton(onClick = { refresh.attempt++ }) { Text(stringResource(Res.string.nd_retry)) }
        }
    }
}
