package io.ymusic.ui.tags

import io.ymusic.ui.server.serverHttp
import io.ymusic.ui.server.serverJson
import kmphttp.HttpStatusException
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
import kotlinx.serialization.json.JsonObject
import okio.Buffer
import okio.Source
import okio.use
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.TimeSource

/** A MusicBrainz recording on one of its releases: the tags it suggests and where its cover is. */
data class LookupMatch(
    val tags: TrackTags,
    val releaseId: String?,
    val releaseGroupId: String?,
    val score: Int,
)

/** Looks songs up on MusicBrainz and fetches release covers from the Cover Art Archive. */
object MetadataLookup {
    private const val USER_AGENT = "Sonora/1.0 ( https://github.com/Spippolo-82/sonora )"
    private val gate = Mutex()
    private var lastCall: TimeSource.Monotonic.ValueTimeMark? = null

    suspend fun search(title: String, artist: String, album: String): List<LookupMatch> {
        val terms = buildList {
            if (title.isNotBlank()) add("recording:${quote(title)}")
            if (artist.isNotBlank()) add("artist:${quote(artist)}")
            if (album.isNotBlank()) add("release:${quote(album)}")
        }
        if (terms.isEmpty()) return emptyList()
        val json = get("https://musicbrainz.org/ws/2/recording", mapOf("query" to terms.joinToString(" AND "), "fmt" to "json", "limit" to "15"))
        return json.objects("recordings").flatMap { recording -> matches(recording) }.distinctBy { it.tags to it.releaseGroupId }.take(20)
    }

    private fun matches(recording: JsonObject): List<LookupMatch> {
        val title = recording.stringOrNull("title").orEmpty()
        val artist = credit(recording)
        val score = recording["score"]?.toString()?.trim('"')?.toIntOrNull() ?: 0
        val genre = recording.objects("tags").maxByOrNull { it["count"]?.toString()?.toIntOrNull() ?: 0 }?.stringOrNull("name").orEmpty()
        val releases = recording.objects("releases")
        if (releases.isEmpty()) return listOf(LookupMatch(TrackTags(title = title, artist = artist, genre = genre), null, null, score))
        return releases.take(3).map { release ->
            val group = release["release-group"] as? JsonObject
            val track = release.objects("media").firstOrNull()?.objects("track")?.firstOrNull()?.stringOrNull("number").orEmpty()
            LookupMatch(
                tags = TrackTags(
                    title = title,
                    artist = artist,
                    album = release.stringOrNull("title").orEmpty(),
                    albumArtist = credit(release).ifEmpty { artist },
                    year = release.stringOrNull("date").orEmpty().take(4),
                    track = track,
                    genre = genre,
                ),
                releaseId = release.stringOrNull("id"),
                releaseGroupId = group?.stringOrNull("id"),
                score = score,
            )
        }
    }

    private fun credit(entity: JsonObject): String = entity.objects("artist-credit").joinToString("") { part ->
        part.stringOrNull("name").orEmpty() + part.stringOrNull("joinphrase").orEmpty()
    }

    /** The release's front cover, else its release group's; null when the archive has none. */
    suspend fun cover(match: LookupMatch): Source? {
        match.releaseId?.let { id -> image("https://coverartarchive.org/release/$id/front-500")?.let { return it } }
        match.releaseGroupId?.let { id -> image("https://coverartarchive.org/release-group/$id/front-500")?.let { return it } }
        return null
    }

    private suspend fun image(url: String): Source? {
        var next = url
        repeat(MAX_REDIRECTS) {
            val request = RequestBuilder().url(requireNotNull(next.toHttpUrlOrNull()) { "not a url: $next" })
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val (code, location, bytes) = withContext(Dispatchers.IO) {
                serverHttp.execute(request).use { response ->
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

    private suspend fun get(url: String, query: Map<String, String>): JsonObject {
        val builder = requireNotNull(url.toHttpUrlOrNull()) { "not a url: $url" }.newBuilder()
        query.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val request = RequestBuilder().url(builder.build())
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()
        // MusicBrainz allows one request a second per client.
        val (code, text) = gate.withLock {
            lastCall?.elapsedNow()?.inWholeMilliseconds?.let { since -> if (since < 1100) delay(1100 - since) }
            try {
                withContext(Dispatchers.IO) { serverHttp.execute(request).use { it.code to it.body.utf8String() } }
            } finally {
                lastCall = TimeSource.Monotonic.markNow()
            }
        }
        if (code !in 200..299) throw HttpStatusException(code)
        return serverJson.parseToJsonElement(text) as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun quote(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private const val MAX_REDIRECTS = 5
}
