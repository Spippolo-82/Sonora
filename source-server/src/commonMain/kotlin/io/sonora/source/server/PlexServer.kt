package io.sonora.source.server

import io.sonora.core.model.LyricLine
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.RatedKind
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerDownload
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSearchResults
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerStream
import kmphttp.KmpHttpClient
import kmphttp.toHttpUrlOrNull
import projectcommon.json.doubleOrNull
import projectcommon.json.intOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/**
 * A Plex Media Server's music library: the plex.tv account signs in for a token (a two-factor code goes after
 * the password), the server address the user gives serves the first music library. Streams are the original
 * files, which the local engine plays directly.
 */
internal class PlexServer(
    account: ServerAccount,
    http: KmpHttpClient = serverHttp,
    clientId: suspend () -> String,
) : PlexApi(account, http, clientId),
    MusicServer {

    override val albumSorts: List<AlbumSort> =
        listOf(AlbumSort.Recent, AlbumSort.Name, AlbumSort.Artist, AlbumSort.Year, AlbumSort.Random, AlbumSort.MostPlayed)

    override suspend fun signIn() {
        login()
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val order = when (sort) {
            AlbumSort.Recent, AlbumSort.Starred -> "addedAt:desc"
            AlbumSort.Name -> "titleSort"
            AlbumSort.Artist -> "artist.titleSort,titleSort"
            AlbumSort.Year -> "year:desc,titleSort"
            AlbumSort.Random -> "random"
            AlbumSort.MostPlayed -> "viewCount:desc"
        }
        return metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_ALBUM, "sort" to order) + page(start, count))
            .map(::album)
    }

    override suspend fun artists(): List<ServerArtist> =
        metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_ARTIST, "sort" to "titleSort")).map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> =
        metadata("library/metadata/$artistId/children").filter { it.stringOrNull("type") == "album" }.map(::album)

    override suspend fun albumSongs(albumId: String): List<ServerSong> =
        metadata("library/metadata/$albumId/children").map(::song)

    override suspend fun playlists(): List<ServerPlaylist> =
        metadata("playlists", mapOf("playlistType" to "audio")).map { o ->
            ServerPlaylist(
                id = o.stringOrNull("ratingKey").orEmpty(),
                name = o.stringOrNull("title").orEmpty(),
                songCount = o.intOrNull("leafCount") ?: 0,
                durationMs = o.longOrNull("duration"),
            )
        }

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        metadata("playlists/$playlistId/items").filter { it.stringOrNull("type") == "track" }.map(::song)

    /** A playlist item uri: `server://{machine}/…/library/metadata/{ids}`. */
    private suspend fun itemsUri(songIds: List<String>): String =
        "server://${machineId()}/com.plexapp.plugins.library/library/metadata/${songIds.joinToString(",")}"

    internal suspend fun machineId(): String =
        get("identity")?.container()?.stringOrNull("machineIdentifier") ?: error("plex identity: no machineIdentifier")

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist {
        val query = mapOf("type" to "audio", "title" to name, "smart" to "0", "uri" to if (songIds.isEmpty()) null else itemsUri(songIds))
        val created = get("playlists", query, method = "POST")?.container()?.objects("Metadata")?.firstOrNull()
        val id = created?.stringOrNull("ratingKey") ?: error("plex createPlaylist: no ratingKey")
        return ServerPlaylist(id, name, songIds.size, null)
    }

    override suspend fun renamePlaylist(playlistId: String, name: String) {
        get("playlists/$playlistId", mapOf("title" to name), method = "PUT")
    }

    override suspend fun deletePlaylist(playlistId: String) {
        get("playlists/$playlistId", method = "DELETE")
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        get("playlists/$playlistId/items", mapOf("uri" to itemsUri(songIds)), method = "PUT")
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        val entries = metadata("playlists/$playlistId/items").filter { it.stringOrNull("type") == "track" }
        positions.mapNotNull { entries.getOrNull(it)?.stringOrNull("playlistItemID") }.forEach { entry ->
            get("playlists/$playlistId/items/$entry", method = "DELETE")
        }
    }

    override suspend fun search(text: String): ServerSearchResults {
        val hubs = get("hubs/search", mapOf("query" to text, "limit" to "30", "sectionId" to login().sectionId))
            ?.container()?.objects("Hub").orEmpty()
        fun hub(type: String) = hubs.firstOrNull { it.stringOrNull("type") == type }?.objects("Metadata").orEmpty()
        return ServerSearchResults(
            songs = hub("track").map(::song),
            albums = hub("album").map(::album),
            artists = hub("artist").map(::artist),
        )
    }

    /** Plex keeps lyrics as a stream of the track only with a Plex Pass; LRCLIB covers them instead. */
    override suspend fun lyrics(songId: String): List<LyricLine>? = null

    override fun songIdOf(uri: String): String? {
        if (account.addresses.none { uri.startsWith("$it/library/parts/") }) return null
        return uri.toHttpUrlOrNull()?.queryParameter(SONG_ID)
    }

    override suspend fun song(songId: String): ServerSong? = metadata("library/metadata/$songId").firstOrNull()?.let(::song)

    override val ratesItems: Boolean get() = true

    override suspend fun rating(kind: RatedKind, id: String): Int? =
        metadata("library/metadata/$id").firstOrNull()?.let(::plexStars)

    override suspend fun setRating(kind: RatedKind, id: String, stars: Int) {
        val plex = stars.coerceIn(0, 5).let { if (it == 0) -1 else it * 2 }
        get(":/rate", mapOf("key" to id, "identifier" to LIBRARY_ID, "rating" to "$plex"), method = "PUT")
    }

    override suspend fun isStarred(songId: String): Boolean =
        (metadata("library/metadata/$songId").firstOrNull()?.doubleOrNull("userRating") ?: 0.0) >= LOVED

    override suspend fun setStarred(songId: String, starred: Boolean) {
        get(
            ":/rate",
            mapOf("key" to songId, "identifier" to LIBRARY_ID, "rating" to if (starred) "10" else "-1"),
            method = "PUT",
        )
    }

    override suspend fun scrobble(songId: String, submission: Boolean) {
        if (submission) {
            get(":/scrobble", mapOf("key" to songId, "identifier" to LIBRARY_ID))
        } else {
            get(
                ":/timeline",
                mapOf("ratingKey" to songId, "key" to "/library/metadata/$songId", "state" to "playing", "time" to "0"),
            )
        }
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo {
        val item = metadata("library/metadata/$artistId").firstOrNull()
        return ArtistInfo(
            biography = item?.stringOrNull("summary")?.trim()?.takeIf { it.isNotEmpty() },
            imageUrl = item?.stringOrNull("thumb")?.let { coverUrl(it, 600) },
            similar = emptyList(),
        )
    }

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val nearest = metadata("library/metadata/$songId/nearest", mapOf("limit" to "$count")).map(::song).filter { it.id != songId }
        if (nearest.isNotEmpty()) return nearest
        return metadata("library/sections/$SECTION/all", mapOf("type" to TYPE_TRACK, "sort" to "random") + page(0, count))
            .map(::song).filter { it.id != songId }
    }

    override suspend fun coverUrl(coverId: String, size: Int): String {
        val current = login()
        return url("photo", ":", "transcode")
            .addQueryParameter("width", "$size")
            .addQueryParameter("height", "$size")
            .addQueryParameter("minSize", "1")
            .addQueryParameter("url", coverId)
            .addQueryParameter("X-Plex-Token", current.token)
            .build().toString()
    }

    private suspend fun partOf(songId: String): String = parts[songId]
        ?: metadata("library/metadata/$songId").firstOrNull()?.let { partKey(it) }?.also { parts[songId] = it }
        ?: error("plex: track $songId has no file")

    private suspend fun fileUrl(songId: String, download: Boolean): String {
        val current = login()
        val builder = requireNotNull("$base${partOf(songId)}".toHttpUrlOrNull()) { "plex: bad part path" }.newBuilder()
        if (download) builder.addQueryParameter("download", "1")
        return builder
            .addQueryParameter(SONG_ID, songId)
            .addQueryParameter("X-Plex-Token", current.token)
            .build().toString()
    }

    override suspend fun downloadFile(songId: String): ServerDownload {
        val url = fileUrl(songId, download = true)
        return ServerDownload(url, partOf(songId).substringAfterLast('/').substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() })
    }

    override suspend fun streams(songs: List<ServerSong>): List<ServerStream> = songs.map { song ->
        ServerStream(song, uri = fileUrl(song.id, download = false), thumbnailUrl = song.coverId?.let { coverUrl(it, 600) })
    }
}
