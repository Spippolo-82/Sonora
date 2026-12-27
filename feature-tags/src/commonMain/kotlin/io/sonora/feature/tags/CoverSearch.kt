package io.sonora.feature.tags

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okio.Source
import projectcommon.json.intOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/** What a release group is, for telling its cover from the others' at a glance. */
enum class ReleaseKind {
    Album,
    Single,
    Ep,
    Live,
    Compilation,
    Soundtrack,
    ;

    internal companion object {
        fun of(group: JsonObject): ReleaseKind? {
            val secondary = (group["secondary-types"] as? JsonArray).orEmpty().map { it.toString().trim('"') }
            return when {
                "Live" in secondary -> Live
                "Compilation" in secondary -> Compilation
                "Soundtrack" in secondary -> Soundtrack
                else -> when (group.stringOrNull("primary-type")) {
                    "Album" -> Album
                    "Single" -> Single
                    "EP" -> Ep
                    else -> null
                }
            }
        }
    }
}

/** A release group with a front cover on the Cover Art Archive. */
internal data class CoverMatch(val id: String, val title: String, val kind: ReleaseKind?, val year: String) {
    val thumbnailUrl get() = "$ARCHIVE/$id/front-250"
    val imageUrl get() = "$ARCHIVE/$id/front-500"

    private companion object {
        const val ARCHIVE = "https://coverartarchive.org/release-group"
    }
}

/** The covers found, and why some release groups could not be asked about theirs. */
internal class CoverResults(val covers: List<CoverMatch>, val failures: List<Exception>)

/** Finds album covers: the release groups MusicBrainz knows that the Cover Art Archive has a front of. */
internal object CoverSearch {
    /** The album's covers, else those of the releases the song is on. */
    suspend fun search(title: String, artist: String, album: String, albumArtist: String): CoverResults =
        firstWithCovers(
            {
                if (album.isBlank()) return@firstWithCovers emptyList()
                val by = albumArtist.ifBlank { artist }.trim()
                val query = "releasegroup:${MetadataLookup.quote(album.trim())}" + if (by.isEmpty()) "" else " AND artist:${MetadataLookup.quote(by)}"
                groups(query).ifEmpty { groups(words("$by $album")) }
            },
            { ofSongs(MetadataLookup.search(title, artist, "")) },
        )

    /** The covers of the albums, else of the songs, that have every word of [text]. */
    suspend fun search(text: String): CoverResults =
        firstWithCovers({ groups(words(text)) }, { ofSongs(MetadataLookup.search(text)) })

    suspend fun download(cover: CoverMatch): Source? = MetadataLookup.image(cover.imageUrl)

    private fun words(text: String) = MetadataLookup.everyWord(text, "releasegroup", "artist")

    private suspend fun firstWithCovers(vararg searches: suspend () -> List<CoverMatch>): CoverResults {
        val failures = mutableListOf<Exception>()
        for (search in searches) {
            val results = withCovers(search())
            failures += results.failures
            if (results.covers.isNotEmpty()) return CoverResults(results.covers, failures)
        }
        // "None found" would be untrue of groups that were never answered for.
        failures.firstOrNull()?.let { throw it }
        return CoverResults(emptyList(), emptyList())
    }

    private suspend fun groups(query: String): List<CoverMatch> {
        if (query.isEmpty()) return emptyList()
        val json = MetadataLookup.get("https://musicbrainz.org/ws/2/release-group", mapOf("query" to query, "fmt" to "json", "limit" to "$MOST"))
        return json.objects("release-groups")
            .mapNotNull { group ->
                val id = group.stringOrNull("id") ?: return@mapNotNull null
                val year = group.stringOrNull("first-release-date").orEmpty().take(4)
                CoverMatch(id, group.stringOrNull("title").orEmpty(), ReleaseKind.of(group), year) to (group.intOrNull("score") ?: 0)
            }
            .sortedWith(compareBy({ -it.second / 10 }, { it.first.kind?.ordinal ?: ReleaseKind.entries.size }, { it.first.year.ifEmpty { "9999" } }))
            .map { it.first }
    }

    private fun ofSongs(songs: List<LookupMatch>): List<CoverMatch> = songs
        .mapNotNull { song -> song.releaseGroupId?.let { CoverMatch(it, song.tags.album, song.kind, song.tags.year) } }
        .distinctBy { it.id }
        .take(MOST)

    private suspend fun withCovers(groups: List<CoverMatch>): CoverResults = coroutineScope {
        val gate = Semaphore(AT_ONCE)
        val asked = groups.map { group ->
            async {
                gate.withPermit {
                    try {
                        Result.success(MetadataLookup.hasImage(group.thumbnailUrl))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }
        }.awaitAll()
        CoverResults(
            covers = groups.filterIndexed { index, _ -> asked[index].getOrDefault(false) },
            failures = asked.mapNotNull { it.exceptionOrNull() as? Exception },
        )
    }

    private const val MOST = 12
    private const val AT_ONCE = 4
}
