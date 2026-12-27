package io.sonora.feature.tags

import io.sonora.core.model.TrackTitles.DASHES
import io.sonora.core.model.TrackTitles.cleanTitle
import io.sonora.core.spi.TrackTags
import kmphttp.HttpStatusException
import kmphttp.KmpHttpClient
import kmphttp.RedirectOptions
import kmphttp.RequestBuilder
import kmphttp.byteString
import kmphttp.toHttpUrlOrNull
import kmphttp.utf8String
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okio.Buffer
import okio.Source
import okio.use
import projectcommon.json.intOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** A MusicBrainz recording on one of its releases: the tags it suggests and the release group that has its cover. */
data class LookupMatch(
    val tags: TrackTags,
    val releaseGroupId: String?,
    val kind: ReleaseKind?,
    val score: Int,
)

/** Looks songs up on MusicBrainz and fetches release covers from the Cover Art Archive. */
object MetadataLookup {
    private const val USER_AGENT = "Sonora/1.0 ( https://github.com/Spippolo-82/sonora )"
    private const val ARTIST_MIN_SCORE = 90
    private val gate = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val http: KmpHttpClient by lazy { projectcommon.net.SharedHttp.client { defaultExecuteTimeout = 30.seconds } }
    private var lastCall: TimeSource.Monotonic.ValueTimeMark? = null

    /**
     * Tries the fields as they are, then as a video title gives them ("Artist - Title", a "…VEVO" or "… - Topic"
     * channel as artist), then looser word searches: the first query with a result wins.
     */
    suspend fun search(title: String, artist: String, album: String): List<LookupMatch> {
        for (query in queries(title.trim(), artist.trim(), album.trim())) {
            val found = recordings(query)
            if (found.isNotEmpty()) return found
        }
        return emptyList()
    }

    /** Songs that have every word of [text] in their title, artist or album. */
    suspend fun search(text: String): List<LookupMatch> {
        val query = everyWord(text, "recording", "artist", "release")
        return if (query.isEmpty()) emptyList() else recordings(query)
    }

    private suspend fun recordings(query: String): List<LookupMatch> {
        val json = get("https://musicbrainz.org/ws/2/recording", mapOf("query" to query, "fmt" to "json", "limit" to "15"))
        return json.objects("recordings").flatMap { recording -> matches(recording) }
            .sortedWith(compareBy({ -it.first.score / 10 }, { it.second }, { it.first.tags.year.ifEmpty { "9999" } }))
            .map { it.first }
            .distinctBy { listOf(it.tags.title, it.tags.artist, it.tags.album, it.tags.year) }
            .take(20)
    }

    internal fun everyWord(text: String, vararg fields: String): String =
        searchWords(text).joinToString(" AND ") { word -> fields.joinToString(" OR ", "(", ")") { "$it:$word" } }

    /** The MusicBrainz id of the artist named [name], when one matches it closely. */
    suspend fun artistMbid(name: String): String? {
        val json = get("https://musicbrainz.org/ws/2/artist", mapOf("query" to "artist:\"${name.replace("\"", "")}\"", "fmt" to "json", "limit" to "1"))
        val best = json.objects("artists").firstOrNull() ?: return null
        return best.stringOrNull("id")?.takeIf { (best.intOrNull("score") ?: 0) >= ARTIST_MIN_SCORE }
    }

    internal fun queries(title: String, artist: String, album: String): List<String> {
        val channel = artist.removeSuffix(" - Topic").removeSuffix("VEVO").removeSuffix(" - Official").removeSuffix(" Official").trim()
        val dash = DASHES.mapNotNull { d -> title.indexOf(d).takeIf { it > 0 }?.let { it to d.length } }.minByOrNull { it.first }
        val pairs = buildList {
            add(cleanTitle(title) to channel)
            if (dash != null) add(cleanTitle(title.substring(dash.first + dash.second)) to title.substring(0, dash.first))
        }.map { (t, a) -> unquote(t) to unquote(a) }.filter { it.first.isNotEmpty() }.distinct()
        return buildList {
            if (title.isNotBlank() || artist.isNotBlank()) add(phrases(title, artist, album))
            pairs.forEach { (t, a) -> add(phrases(t, a, album)) }
            pairs.forEach { (t, a) -> add(phrases(t, a, "")) }
            pairs.forEach { (t, a) -> add(words(t, a)) }
        }.filter { it.isNotEmpty() }.distinct()
    }

    private fun unquote(text: String) = text.filterNot { it == '"' || it == '“' || it == '”' }.trim()

    private fun phrases(title: String, artist: String, album: String) = buildList {
        if (title.isNotBlank()) add("recording:${quote(title)}")
        if (artist.isNotBlank()) add("artist:${quote(artist)}")
        if (album.isNotBlank()) add("release:${quote(album)}")
    }.joinToString(" AND ")

    /** Every word of the title must be there, and the artist's words count towards the score. */
    private fun words(title: String, artist: String): String {
        val titleWords = searchWords(title)
        if (titleWords.isEmpty()) return ""
        val artistWords = searchWords(artist)
        return titleWords.joinToString(" AND ", "recording:(", ")") +
            if (artistWords.isEmpty()) "" else artistWords.joinToString(" ", " artist:(", ")")
    }

    private fun searchWords(text: String): List<String> =
        text.lowercase().split(Regex("""[\s!-/:-@\[-`{-~“”‘’«»–—]+""")).filter { it.length > 1 || it.firstOrNull()?.isDigit() == true }

    /** Every release of [recording], with how much it looks like the song's original album: lower is better. */
    private fun matches(recording: JsonObject): List<Pair<LookupMatch, Int>> {
        val title = recording.stringOrNull("title").orEmpty()
        val artist = credit(recording)
        val score = recording["score"]?.toString()?.trim('"')?.toIntOrNull() ?: 0
        val genre = recording.objects("tags").maxByOrNull { it["count"]?.toString()?.toIntOrNull() ?: 0 }?.stringOrNull("name").orEmpty()
        val video = recording["video"]?.toString() == "true"
        val releases = recording.objects("releases")
        if (releases.isEmpty()) return listOf(LookupMatch(TrackTags(title = title, artist = artist, genre = genre), null, null, score) to 50)
        return releases.map { release ->
            val group = release["release-group"] as? JsonObject
            val track = release.objects("media").firstOrNull()?.objects("track")?.firstOrNull()?.stringOrNull("number").orEmpty()
            val match = LookupMatch(
                tags = TrackTags(
                    title = title,
                    artist = artist,
                    album = release.stringOrNull("title").orEmpty(),
                    albumArtist = credit(release).ifEmpty { artist },
                    year = release.stringOrNull("date").orEmpty().take(4),
                    track = track,
                    genre = genre,
                ),
                releaseGroupId = group?.stringOrNull("id"),
                kind = group?.let(ReleaseKind::of),
                score = score,
            )
            match to originality(release, group, video)
        }
    }

    private fun originality(release: JsonObject, group: JsonObject?, video: Boolean): Int {
        val status = when (release.stringOrNull("status")) {
            "Official" -> 0
            null -> 4
            "Bootleg" -> 30
            else -> 8
        }
        val type = when (group?.stringOrNull("primary-type")) {
            "Album" -> 0
            "Single", "EP" -> 3
            null -> 6
            else -> 9
        }
        val secondary = (group?.get("secondary-types") as? JsonArray).orEmpty()
            .sumOf { if (it.toString().trim('"') == "Live") 15 else 10 }
        return status + type + secondary + if (video) 10 else 0
    }

    private fun credit(entity: JsonObject): String = entity.objects("artist-credit").joinToString("") { part ->
        part.stringOrNull("name").orEmpty() + part.stringOrNull("joinphrase").orEmpty()
    }

    /** The picture at [url]; null when it is not there. */
    internal suspend fun image(url: String): Source? {
        var next = url
        repeat(MAX_REDIRECTS) {
            val request = RequestBuilder().url(requireNotNull(next.toHttpUrlOrNull()) { "not a url: $next" })
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val (code, location, bytes) = withContext(Dispatchers.IO) {
                http.execute(request).use { response ->
                    // Covers are a few hundred KB, read whole so the connection closes here.
                    Triple(response.code, response.headers["Location"], if (response.code in 200..299) Buffer().write(response.body.byteString()) else null)
                }
            }
            when {
                code == 404 -> return null
                code in 300..399 && location != null -> next = location
                code in 200..299 && bytes != null -> return bytes
                else -> throw HttpStatusException(code)
            }
        }
        throw HttpStatusException(310)
    }

    /** Whether [url] leads to a picture, without fetching it: the archive answers with a redirect where it has one. */
    internal suspend fun hasImage(url: String): Boolean {
        val request = RequestBuilder().url(requireNotNull(url.toHttpUrlOrNull()) { "not a url: $url" })
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val code = withContext(Dispatchers.IO) { http.execute(request, RedirectOptions(false, false)).use { it.code } }
        return when (code) {
            404 -> false
            in 200..399 -> true
            else -> throw HttpStatusException(code)
        }
    }

    internal suspend fun get(url: String, query: Map<String, String>): JsonObject {
        val builder = requireNotNull(url.toHttpUrlOrNull()) { "not a url: $url" }.newBuilder()
        query.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val request = RequestBuilder().url(builder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        // MusicBrainz allows one request a second per client.
        var attempt = 0
        while (true) {
            val (code, text) = gate.withLock {
                lastCall?.elapsedNow()?.inWholeMilliseconds?.let { since -> if (since < 1100) delay(1100 - since) }
                try {
                    withContext(Dispatchers.IO) { http.execute(request).use { it.code to it.body.utf8String() } }
                } finally {
                    lastCall = TimeSource.Monotonic.markNow()
                }
            }
            if (code in 200..299) return json.parseToJsonElement(text) as? JsonObject ?: JsonObject(emptyMap())
            // 503 is MusicBrainz turning away requests over its rate, its own or all clients' together.
            if (code != 503 || ++attempt >= BUSY_RETRIES) throw HttpStatusException(code)
            delay(1500L * attempt)
        }
    }

    internal fun quote(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private const val MAX_REDIRECTS = 5
    private const val BUSY_RETRIES = 4
}
