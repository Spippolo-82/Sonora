package io.sonora.feature.podcast

import io.sonora.core.spi.Episode
import io.sonora.core.spi.Podcast
import io.sonora.core.spi.PodcastFeed
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull

/** The saved forms of what the podcast pages show, so they open filled. */
internal object PodcastCodecs {
    fun encodeLatest(items: List<Pair<Podcast, Episode>>): String = JsonArray(
        items.map { (podcast, episode) ->
            buildJsonObject {
                put("podcast", buildJsonObject { putPodcast(podcast) })
                put("episode", buildJsonObject { putEpisode(episode) })
            }
        },
    ).toString()

    fun decodeLatest(text: String): List<Pair<Podcast, Episode>> = Json.parseToJsonElement(text).jsonArray.map {
        val o = it.jsonObject
        o.getValue("podcast").jsonObject.podcast() to o.getValue("episode").jsonObject.episode()
    }

    fun encodeFeed(feed: PodcastFeed): String = buildJsonObject {
        put("podcast", buildJsonObject { putPodcast(feed.podcast) })
        put("description", feed.description)
        put("episodes", JsonArray(feed.episodes.map { e -> buildJsonObject { putEpisode(e) } }))
    }.toString()

    fun decodeFeed(text: String): PodcastFeed {
        val o = Json.parseToJsonElement(text).jsonObject
        return PodcastFeed(o.getValue("podcast").jsonObject.podcast(), o.str("description"), o.getValue("episodes").jsonArray.map { it.jsonObject.episode() })
    }

    private fun JsonObjectBuilder.putPodcast(p: Podcast) {
        put("feedUrl", p.feedUrl)
        put("title", p.title)
        put("author", p.author)
        p.imageUrl?.let { put("imageUrl", it) }
    }

    private fun JsonObject.podcast() = Podcast(str("feedUrl"), str("title"), str("author"), stringOrNull("imageUrl"))

    private fun JsonObjectBuilder.putEpisode(e: Episode) {
        put("guid", e.guid)
        put("title", e.title)
        put("audioUrl", e.audioUrl)
        e.publishedMs?.let { put("publishedMs", it) }
        e.durationMs?.let { put("durationMs", it) }
        put("description", e.description)
        e.imageUrl?.let { put("imageUrl", it) }
    }

    private fun JsonObject.episode() = Episode(
        str("guid"),
        str("title"),
        str("audioUrl"),
        long("publishedMs"),
        long("durationMs"),
        str("description"),
        stringOrNull("imageUrl"),
    )

    private fun JsonObject.str(name: String): String = requireNotNull(stringOrNull(name)) { "no $name" }

    private fun JsonObject.long(name: String): Long? = this[name]?.jsonPrimitive?.longOrNull
}
