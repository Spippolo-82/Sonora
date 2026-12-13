package io.ymusic.ui

import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.ui.podcast.Episode
import io.ymusic.ui.podcast.Podcast
import io.ymusic.ui.podcast.PodcastFeed
import io.ymusic.ui.server.ServerAlbum
import io.ymusic.ui.server.ServerArtist
import io.ymusic.ui.server.ServerPlaylist
import io.ymusic.ui.server.ServerSong
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

internal fun JsonObject.str(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull

internal fun JsonObject.bool(name: String): Boolean = this[name]?.jsonPrimitive?.contentOrNull == "true"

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

private fun JsonObject.int(name: String): Int? = this[name]?.jsonPrimitive?.intOrNull

private fun JsonObject.long(name: String): Long? = this[name]?.jsonPrimitive?.longOrNull

private fun JsonObject.double(name: String): Double? = this[name]?.jsonPrimitive?.doubleOrNull

private fun JsonObjectBuilder.putOpt(name: String, value: String?) = value?.let { put(name, it) }

private fun JsonObjectBuilder.putOpt(name: String, value: Number?) = value?.let { put(name, it) }

/** A list codec from one item's encoding and decoding. */
private fun <T> listCodec(encode: JsonObjectBuilder.(T) -> Unit, decode: (JsonObject) -> T) = ShelfCodec<List<T>>(
    encode = { items -> JsonArray(items.map { item -> buildJsonObject { encode(item) } }).toString() },
    decode = { text -> Json.parseToJsonElement(text).jsonArray.map { decode(it.jsonObject) } },
)

internal val ServerPlaylistsCodec = listCodec<ServerPlaylist>(
    encode = { p ->
        put("id", p.id)
        put("name", p.name)
        put("songCount", p.songCount)
        putOpt("durationMs", p.durationMs)
        if (p.smart) put("smart", true)
        putOpt("coverId", p.coverId)
    },
    decode = { o -> ServerPlaylist(o.str("id")!!, o.str("name")!!, o.int("songCount")!!, o.long("durationMs"), o.bool("smart"), o.str("coverId")) },
)

internal val ServerArtistsCodec = listCodec<ServerArtist>(
    encode = { a ->
        put("id", a.id)
        put("name", a.name)
        putOpt("albumCount", a.albumCount)
        putOpt("coverId", a.coverId)
    },
    decode = { o -> ServerArtist(o.str("id")!!, o.str("name")!!, o.int("albumCount"), o.str("coverId")) },
)

internal val ServerSongsCodec = listCodec<ServerSong>(
    encode = { s ->
        put("id", s.id)
        put("title", s.title)
        putOpt("artist", s.artist)
        putOpt("album", s.album)
        putOpt("albumId", s.albumId)
        putOpt("durationMs", s.durationMs)
        putOpt("track", s.track)
        putOpt("disc", s.disc)
        putOpt("coverId", s.coverId)
        putOpt("gainDb", s.gainDb)
        putOpt("artistId", s.artistId)
        putOpt("albumGainDb", s.albumGainDb)
        putOpt("trackPeak", s.trackPeak)
        putOpt("albumPeak", s.albumPeak)
        putOpt("genre", s.genre)
        if (s.starred) put("starred", true)
        putOpt("rating", s.rating)
        putOpt("year", s.year)
        putOpt("addedAt", s.addedAt)
    },
    decode = { o ->
        ServerSong(
            id = o.str("id")!!,
            title = o.str("title")!!,
            artist = o.str("artist"),
            album = o.str("album"),
            albumId = o.str("albumId"),
            durationMs = o.long("durationMs"),
            track = o.int("track"),
            disc = o.int("disc"),
            coverId = o.str("coverId"),
            gainDb = o.double("gainDb"),
            artistId = o.str("artistId"),
            albumGainDb = o.double("albumGainDb"),
            trackPeak = o.double("trackPeak"),
            albumPeak = o.double("albumPeak"),
            genre = o.str("genre"),
            starred = o.bool("starred"),
            rating = o.int("rating"),
            year = o.int("year"),
            addedAt = o.long("addedAt"),
        )
    },
)

private fun JsonObjectBuilder.putPodcast(p: Podcast) {
    put("feedUrl", p.feedUrl)
    put("title", p.title)
    put("author", p.author)
    putOpt("imageUrl", p.imageUrl)
}

private fun JsonObject.podcast() = Podcast(str("feedUrl")!!, str("title")!!, str("author")!!, str("imageUrl"))

private fun JsonObjectBuilder.putEpisode(e: Episode) {
    put("guid", e.guid)
    put("title", e.title)
    put("audioUrl", e.audioUrl)
    putOpt("publishedMs", e.publishedMs)
    putOpt("durationMs", e.durationMs)
    put("description", e.description)
    putOpt("imageUrl", e.imageUrl)
}

private fun JsonObject.episode() = Episode(
    str("guid")!!,
    str("title")!!,
    str("audioUrl")!!,
    long("publishedMs"),
    long("durationMs"),
    str("description")!!,
    str("imageUrl"),
)

internal val LatestEpisodesCodec = listCodec<Pair<Podcast, Episode>>(
    encode = { (podcast, episode) ->
        put("podcast", buildJsonObject { putPodcast(podcast) })
        put("episode", buildJsonObject { putEpisode(episode) })
    },
    decode = { o -> o["podcast"]!!.jsonObject.podcast() to o["episode"]!!.jsonObject.episode() },
)

internal val PodcastFeedCodec = ShelfCodec<PodcastFeed>(
    encode = { feed ->
        buildJsonObject {
            put("podcast", buildJsonObject { putPodcast(feed.podcast) })
            put("description", feed.description)
            put("episodes", JsonArray(feed.episodes.map { e -> buildJsonObject { putEpisode(e) } }))
        }.toString()
    },
    decode = { text ->
        val o = Json.parseToJsonElement(text).jsonObject
        PodcastFeed(o["podcast"]!!.jsonObject.podcast(), o.str("description")!!, o["episodes"]!!.jsonArray.map { it.jsonObject.episode() })
    },
)
