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
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.playhistory.ScreenCache
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.nd_retry
import io.ymusic.ui.resources.shelves_refresh_failed
import io.ymusic.ui.server.ServerAlbum
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.stringResource

internal val LocalScreenCache = staticCompositionLocalOf<ScreenCache?> { null }

internal val LocalShelfLog = staticCompositionLocalOf<Logger?> { null }

/** The shelves of one screen: which kept showing saved content after their refresh failed, and a retry for all. */
internal class ShelfRefresh {
    var attempt by mutableIntStateOf(0)
    val stale = mutableStateMapOf<String, Unit>()
}

internal val LocalShelfRefresh = staticCompositionLocalOf<ShelfRefresh?> { null }

/** A shelf's content: the saved one at once, then the fresh one; [error] only when there is nothing to show. */
internal class CachedLoad<T>(val value: T?, val error: Throwable?)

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
    load: suspend () -> T,
): CachedLoad<T> {
    val cache = LocalScreenCache.current
    val log = LocalShelfLog.current
    val refresh = LocalShelfRefresh.current
    val attempt = refresh?.attempt ?: 0
    var value by remember(key) { mutableStateOf(cache?.peek(key)?.let { decodeSaved(codec, key, it, log) }) }
    var error by remember(key) { mutableStateOf<Throwable?>(null) }
    LaunchedEffect(key, retry, attempt) {
        if (value == null) cache?.read(key)?.let { decodeSaved(codec, key, it, log) }?.let { value = it }
        val fresh = try {
            load()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "shelf $key could not refresh", e)
            if (value != null) refresh?.stale?.put(key, Unit)
            error = e
            return@LaunchedEffect
        }
        value = fresh
        error = null
        refresh?.stale?.remove(key)
        try {
            cache?.write(key, codec.encode(fresh))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log?.log(Logger.Level.WARN, "shelf $key could not be saved", e)
        }
    }
    return CachedLoad(value, if (value == null) error else null)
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

private fun JsonObject.str(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

private fun JsonObject.bool(name: String): Boolean = this[name]?.jsonPrimitive?.contentOrNull == "true"

internal val ServerAlbumsCodec = ShelfCodec<List<ServerAlbum>>(
    encode = { albums ->
        buildJsonArray {
            albums.forEach { a ->
                add(
                    buildJsonObject {
                        put("id", a.id)
                        put("name", a.name)
                        a.artist?.let { put("artist", it) }
                        a.artistId?.let { put("artistId", it) }
                        a.year?.let { put("year", it) }
                        put("songCount", a.songCount)
                        a.coverId?.let { put("coverId", it) }
                        if (a.starred) put("starred", true)
                        a.rating?.let { put("rating", it) }
                    },
                )
            }
        }.toString()
    },
    decode = { text ->
        Json.parseToJsonElement(text).jsonArray.map { e ->
            val o = e.jsonObject
            ServerAlbum(
                id = o.str("id")!!,
                name = o.str("name")!!,
                artist = o.str("artist"),
                artistId = o.str("artistId"),
                year = o["year"]?.jsonPrimitive?.intOrNull,
                songCount = o["songCount"]!!.jsonPrimitive.int,
                coverId = o.str("coverId"),
                starred = o.bool("starred"),
                rating = o["rating"]?.jsonPrimitive?.intOrNull,
            )
        }
    },
)

internal val YtFeedItemsCodec = ShelfCodec<List<YtFeedItem>>(
    encode = { items ->
        buildJsonArray {
            items.forEach { i ->
                add(
                    buildJsonObject {
                        put("kind", i.kind)
                        put("id", i.id)
                        put("title", i.title)
                        i.subtitleLine1?.let { put("sub1", it) }
                        i.subtitleLine2?.let { put("sub2", it) }
                        i.channelId?.let { put("channelId", it) }
                        i.channelTitle?.let { put("channelTitle", it) }
                        i.channelUrl?.let { put("channelUrl", it) }
                        i.url?.let { put("url", it) }
                        put(
                            "thumbs",
                            JsonArray(
                                i.thumbs.map { t ->
                                    buildJsonObject {
                                        put("url", t.url)
                                        t.w?.let { put("w", it) }
                                        t.h?.let { put("h", it) }
                                    }
                                },
                            ),
                        )
                        i.duration?.let { put("duration", it) }
                        i.durationMs?.let { put("durationMs", it) }
                        i.itemCount?.let { put("itemCount", it) }
                        if (i.live) put("live", true)
                        if (i.musicVideo) put("musicVideo", true)
                        i.watchedPercent?.let { put("watched", it) }
                        if (i.album) put("album", true)
                        i.ownerBadge?.let { put("ownerBadge", it) }
                        i.accent?.let { put("accent", it) }
                    },
                )
            }
        }.toString()
    },
    decode = { text ->
        Json.parseToJsonElement(text).jsonArray.map { e ->
            val o = e.jsonObject
            YtFeedItem(
                kind = o.str("kind")!!,
                id = o.str("id")!!,
                title = o.str("title")!!,
                subtitleLine1 = o.str("sub1"),
                subtitleLine2 = o.str("sub2"),
                channelId = o.str("channelId"),
                channelTitle = o.str("channelTitle"),
                channelUrl = o.str("channelUrl"),
                url = o.str("url"),
                thumbs = o["thumbs"]?.jsonArray.orEmpty().map { t ->
                    val to = t.jsonObject
                    YtThumb(to.str("url")!!, to["w"]?.jsonPrimitive?.intOrNull, to["h"]?.jsonPrimitive?.intOrNull)
                },
                duration = o.str("duration"),
                durationMs = o["durationMs"]?.jsonPrimitive?.longOrNull,
                itemCount = o.str("itemCount"),
                live = o.bool("live"),
                musicVideo = o.bool("musicVideo"),
                watchedPercent = o["watched"]?.jsonPrimitive?.intOrNull,
                album = o.bool("album"),
                ownerBadge = o.str("ownerBadge"),
                accent = o.str("accent"),
            )
        }
    },
)
