package io.ymusic.ui.podcast

import io.ymusic.player.PlayableItem
import io.ymusic.ui.server.serverHttp
import io.ymusic.ui.server.serverJson
import kmphttp.HttpStatusException
import kmphttp.RequestBuilder
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okio.use
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** A subscribed or found podcast. [feedUrl] is its identity. */
data class Podcast(val feedUrl: String, val title: String, val author: String, val imageUrl: String?)

/** One episode; [audioUrl] (the enclosure) is its identity for progress. */
data class Episode(
    val guid: String,
    val title: String,
    val audioUrl: String,
    val publishedMs: Long?,
    val durationMs: Long?,
    val description: String,
    val imageUrl: String?,
)

class PodcastFeed(val podcast: Podcast, val description: String, val episodes: List<Episode>)

fun Episode.toPlayable(podcast: Podcast) = PlayableItem.LocalMedia(
    uri = audioUrl,
    title = title,
    artist = podcast.title,
    album = podcast.author.ifEmpty { null },
    thumbnailUrl = imageUrl ?: podcast.imageUrl,
    durationMs = durationMs,
)

/** The feed is not RSS, or has no playable episode. */
class NotAFeedException(message: String) : Exception(message)

object PodcastDirectory {
    private const val USER_AGENT = "Sonora/1.0 (podcasts; https://github.com/Spippolo-82/sonora)"

    suspend fun fetch(feedUrl: String): PodcastFeed {
        val text = get(feedUrl, emptyMap())
        val root = parseXml(text)
        val channel = root.child("rss")?.child("channel") ?: root.child("channel")
            ?: throw NotAFeedException("no rss channel in $feedUrl")
        val image = channel.child("itunes:image")?.attributes?.get("href")
            ?: channel.child("image")?.childText("url")
        val podcast = Podcast(
            feedUrl = feedUrl,
            title = channel.childText("title") ?: feedUrl,
            author = channel.childText("itunes:author") ?: channel.childText("author").orEmpty(),
            imageUrl = image,
        )
        val episodes = channel.all("item").mapNotNull { item ->
            val enclosure = item.all("enclosure").firstOrNull { it.attributes["url"] != null } ?: return@mapNotNull null
            val audio = enclosure.attributes.getValue("url")
            Episode(
                guid = item.childText("guid") ?: audio,
                title = item.childText("title") ?: audio.substringAfterLast('/'),
                audioUrl = audio,
                publishedMs = item.childText("pubDate")?.let(::parseRfc822),
                durationMs = item.childText("itunes:duration")?.let(::parseDuration),
                description = plainText(item.childText("itunes:summary") ?: item.childText("description").orEmpty()),
                imageUrl = item.child("itunes:image")?.attributes?.get("href"),
            )
        }.sortedByDescending { it.publishedMs ?: 0L }
        if (episodes.isEmpty()) throw NotAFeedException("no playable episode in $feedUrl")
        return PodcastFeed(podcast, plainText(channel.childText("description").orEmpty()), episodes)
    }

    /** The newest episodes across [subscriptions], [perPodcast] from each, newest first. A feed that fails to load
     *  is left out and handed to [onFeedError]. */
    suspend fun latest(
        subscriptions: List<Podcast>,
        perPodcast: Int,
        max: Int,
        onFeedError: suspend (Exception) -> Unit,
    ): List<Pair<Podcast, Episode>> {
        val gate = Semaphore(4)
        val feeds = coroutineScope {
            subscriptions.map { podcast ->
                async {
                    gate.withPermit {
                        try {
                            fetch(podcast.feedUrl)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            onFeedError(e)
                            null
                        }
                    }
                }
            }.awaitAll()
        }
        return feeds.filterNotNull().flatMap { feed -> feed.episodes.take(perPodcast).map { feed.podcast to it } }
            .sortedByDescending { it.second.publishedMs ?: 0L }
            .take(max)
    }

    /** Apple's podcast directory, which AntennaPod searches too. */
    suspend fun search(term: String): List<Podcast> {
        val json = serverJson.parseToJsonElement(
            get("https://itunes.apple.com/search", mapOf("media" to "podcast", "entity" to "podcast", "limit" to "30", "term" to term)),
        ) as? JsonObject ?: return emptyList()
        return json.objects("results").mapNotNull { r ->
            Podcast(
                feedUrl = r.stringOrNull("feedUrl") ?: return@mapNotNull null,
                title = r.stringOrNull("collectionName") ?: return@mapNotNull null,
                author = r.stringOrNull("artistName").orEmpty(),
                imageUrl = r.stringOrNull("artworkUrl600") ?: r.stringOrNull("artworkUrl100"),
            )
        }
    }

    private suspend fun get(url: String, query: Map<String, String>): String {
        val builder = requireNotNull(url.trim().toHttpUrlOrNull()) { "not a url: $url" }.newBuilder()
        query.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val request = RequestBuilder().url(builder.build()).header("User-Agent", USER_AGENT).get().build()
        val (code, text) = withContext(Dispatchers.IO) { serverHttp.execute(request).use { it.code to it.body.utf8String() } }
        if (code !in 200..299) throw HttpStatusException(code)
        return text
    }
}

/** `HH:MM:SS`, `MM:SS` or plain seconds. */
internal fun parseDuration(text: String): Long? {
    val parts = text.trim().split(':').map { it.trim().toDoubleOrNull() ?: return null }
    val seconds = parts.fold(0.0) { acc, part -> acc * 60 + part }
    return (seconds * 1000).toLong().takeIf { it > 0 }
}

private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** RFC 822 dates as feeds write them (`Tue, 03 Jun 2025 08:00:00 +0000`); the time zone is applied when numeric. */
internal fun parseRfc822(text: String): Long? {
    val m = Regex("""(\d{1,2})\s+([A-Za-z]{3})[a-z]*\s+(\d{2,4})(?:\s+(\d{1,2}):(\d{2})(?::(\d{2}))?)?(?:\s+([+-]\d{4}))?""").find(text) ?: return null
    val day = m.groupValues[1].toInt()
    val month = months.indexOf(m.groupValues[2].lowercase()).takeIf { it >= 0 } ?: return null
    val year = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
    val hour = m.groupValues[4].toIntOrNull() ?: 0
    val minute = m.groupValues[5].toIntOrNull() ?: 0
    val second = m.groupValues[6].toIntOrNull() ?: 0
    val offset = m.groupValues[7].takeIf { it.isNotEmpty() }?.let {
        val sign = if (it[0] == '-') -1 else 1
        sign * (it.substring(1, 3).toInt() * 60 + it.substring(3, 5).toInt())
    } ?: 0
    val days = daysFromCivil(year, month + 1, day)
    return ((days * 86_400L + hour * 3_600L + minute * 60L + second) - offset * 60L) * 1000L
}

/** Days since 1970-01-01 for a proleptic Gregorian date (Howard Hinnant's algorithm). */
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = (if (y >= 0) y else y - 399) / 400
    val yoe = y - era * 400
    val doy = (153 * (month + (if (month > 2) -3 else 9)) + 2) / 5 + day - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097L + doe - 719_468L
}

internal fun plainText(html: String): String = decodeEntities(
    html.replace(Regex("<br\\s*/?>|</p>", RegexOption.IGNORE_CASE), "\n").replace(Regex("<[^>]+>"), ""),
).lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
