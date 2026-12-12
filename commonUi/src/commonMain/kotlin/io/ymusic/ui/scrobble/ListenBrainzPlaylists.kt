package io.ymusic.ui.scrobble

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull
import kotlin.time.Instant

/** A playlist ListenBrainz made for the user; [kind] is its generator ("daily-jams", "weekly-exploration"…). */
data class LbPlaylist(val id: String, val title: String, val kind: String, val createdMs: Long?) {
    /** "Daily Jams for rob, 2026-12-10 Thu" → "Daily Jams". */
    val shortTitle: String get() = title.substringBefore(" for ").ifBlank { title }
}

/** [mainArtist] is the first credited artist, what a library files the song under. */
data class LbTrack(
    val title: String,
    val artist: String,
    val mainArtist: String,
    val album: String?,
    val durationMs: Long?,
    val coverUrl: String?,
)

private const val JSPF_PLAYLIST = "https://musicbrainz.org/doc/jspf#playlist"
private const val JSPF_TRACK = "https://musicbrainz.org/doc/jspf#track"

internal fun parseLbPlaylist(playlist: JsonObject): LbPlaylist? {
    val id = playlist.stringOrNull("identifier")?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: return null
    val ext = playlist.objectOrNull("extension")?.objectOrNull(JSPF_PLAYLIST)
    val kind = ext?.objectOrNull("additional_metadata")?.objectOrNull("algorithm_metadata")?.stringOrNull("source_patch").orEmpty()
    val created = playlist.stringOrNull("date")?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() }
    return LbPlaylist(id, playlist.stringOrNull("title").orEmpty(), kind, created)
}

internal fun parseLbTrack(track: JsonObject): LbTrack? {
    val title = track.stringOrNull("title")?.takeIf { it.isNotBlank() } ?: return null
    val artist = track.stringOrNull("creator")?.takeIf { it.isNotBlank() } ?: return null
    val meta = track.objectOrNull("extension")?.objectOrNull(JSPF_TRACK)?.objectOrNull("additional_metadata")
    val main = meta?.objects("artists")?.firstOrNull()?.stringOrNull("artist_credit_name")?.takeIf { it.isNotBlank() } ?: artist
    val release = meta?.stringOrNull("caa_release_mbid")?.takeIf { it.isNotBlank() }
    return LbTrack(
        title = title,
        artist = artist,
        mainArtist = main,
        album = track.stringOrNull("album")?.takeIf { it.isNotBlank() },
        durationMs = (track["duration"] as? JsonPrimitive)?.content?.toDoubleOrNull()?.toLong() ?: track.longOrNull("duration"),
        coverUrl = release?.let { "https://coverartarchive.org/release/$it/front-250" },
    )
}

/** The newest playlist of each generator, newest first: older weeks are already replaced. */
internal fun newestPerKind(playlists: List<LbPlaylist>): List<LbPlaylist> =
    playlists.groupBy { it.kind.ifBlank { it.shortTitle } }
        .values.map { group -> group.maxBy { it.createdMs ?: 0L } }
        .sortedByDescending { it.createdMs ?: 0L }

data class LbArtist(val mbid: String, val name: String)

/** An artist to suggest: [because] is the most listened of the user's artists it is like; [score] how many it is like. */
data class LbArtistPick(val artist: LbArtist, val because: String, val score: Int)

/**
 * Artists like the user's most listened ones that are not among them, the ones like several of them first. Seeds come
 * from the last quarter, else from all time.
 */
internal suspend fun recommendArtists(api: ListenBrainzApi, user: String, seeds: Int = 10, perSeed: Int = 20, max: Int = 40): List<LbArtistPick> {
    val top = api.topArtists(user, "quarter", seeds).ifEmpty { api.topArtists(user, "all_time", seeds) }
    val known = top.map { it.mbid }.toSet()
    val picks = LinkedHashMap<String, LbArtistPick>()
    top.forEach { seed ->
        api.similarArtists(seed.mbid, perSeed).filter { it.mbid !in known }.forEach { similar ->
            val seen = picks[similar.mbid]
            picks[similar.mbid] = seen?.copy(score = seen.score + 1) ?: LbArtistPick(similar, seed.name, 1)
        }
    }
    return picks.values.sortedByDescending { it.score }.take(max)
}
