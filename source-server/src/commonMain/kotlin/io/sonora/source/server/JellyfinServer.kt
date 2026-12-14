package io.sonora.source.server

import io.sonora.core.model.LyricLine
import io.sonora.core.spi.server.AlbumSort
import io.sonora.core.spi.server.ArtistInfo
import io.sonora.core.spi.server.MusicServer
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerAlbum
import io.sonora.core.spi.server.ServerArtist
import io.sonora.core.spi.server.ServerDownload
import io.sonora.core.spi.server.ServerPlaylist
import io.sonora.core.spi.server.ServerSearchResults
import io.sonora.core.spi.server.ServerSong
import io.sonora.core.spi.server.ServerStream
import kmphttp.KmpHttpClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import projectcommon.json.boolOrNull
import projectcommon.json.longOrNull
import projectcommon.json.objectOrNull
import projectcommon.json.objects
import projectcommon.json.stringOrNull

/**
 * Jellyfin's REST API, which Emby shares: `AuthenticateByName` for a token, `/Users/{id}/Items` for the library,
 * `/Audio/{id}/universal` for streams the server transcodes only when the device can't play the file.
 */
internal class JellyfinServer(
    account: ServerAccount,
    http: KmpHttpClient = serverHttp,
    deviceId: suspend () -> String,
    private val streamKbps: () -> Int = { 0 },
) : JellyfinApi(account, http, deviceId),
    MusicServer {

    override val albumSorts: List<AlbumSort> = AlbumSort.entries

    override suspend fun signIn() {
        login()
    }

    override suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum> {
        val (sortBy, order) = when (sort) {
            AlbumSort.Recent -> "DateCreated,SortName" to "Descending"
            AlbumSort.Name -> "SortName" to "Ascending"
            AlbumSort.Artist -> "AlbumArtist,SortName" to "Ascending"
            AlbumSort.Year -> "ProductionYear,SortName" to "Descending"
            AlbumSort.Random -> "Random" to "Ascending"
            AlbumSort.MostPlayed -> "PlayCount,SortName" to "Descending"
            AlbumSort.Starred -> "SortName" to "Ascending"
        }
        return items(
            mapOf(
                "IncludeItemTypes" to "MusicAlbum",
                "SortBy" to sortBy,
                "SortOrder" to order,
                "StartIndex" to start.toString(),
                "Limit" to count.toString(),
                "Filters" to if (sort == AlbumSort.Starred) "IsFavorite" else null,
            ),
        ).map(::album)
    }

    override suspend fun artists(): List<ServerArtist> =
        get("Artists", "AlbumArtists", query = mapOf("UserId" to login().userId, "SortBy" to "SortName"))
            ?.objects("Items").orEmpty().map(::artist)

    override val starsArtists: Boolean get() = true

    override suspend fun starredArtists(): List<ServerArtist> =
        get("Artists", query = mapOf("UserId" to login().userId, "SortBy" to "SortName", "IsFavorite" to "true"))
            ?.objects("Items").orEmpty().map(::artist)

    override suspend fun artistAlbums(artistId: String): List<ServerAlbum> = items(
        mapOf("IncludeItemTypes" to "MusicAlbum", "AlbumArtistIds" to artistId, "SortBy" to "ProductionYear,SortName"),
    ).map(::album)

    override suspend fun albumSongs(albumId: String): List<ServerSong> = items(
        mapOf("ParentId" to albumId, "IncludeItemTypes" to "Audio", "SortBy" to "ParentIndexNumber,IndexNumber,SortName"),
    ).map(::song)

    override suspend fun playlists(): List<ServerPlaylist> =
        items(mapOf("IncludeItemTypes" to "Playlist", "SortBy" to "SortName"))
            .filter { it.stringOrNull("MediaType") != "Video" }
            .map(::playlist)

    override suspend fun playlistSongs(playlistId: String): List<ServerSong> =
        get("Playlists", playlistId, "Items", query = mapOf("UserId" to login().userId, "Fields" to FIELDS))
            ?.objects("Items").orEmpty().filter { it.stringOrNull("Type") == "Audio" }.map(::song)

    override suspend fun createPlaylist(name: String, songIds: List<String>): ServerPlaylist {
        val body = buildJsonObject {
            put("Name", name)
            put("UserId", login().userId)
            put("MediaType", "Audio")
            put("Ids", JsonArray(songIds.map(::JsonPrimitive)))
        }.toString()
        val id = send("POST", "Playlists", body = body)?.stringOrNull("Id") ?: error("jellyfin createPlaylist: no Id")
        return ServerPlaylist(id, name, songIds.size, null)
    }

    /** Jellyfin 10.9's playlist update; older servers answer an HTTP error. */
    override suspend fun renamePlaylist(playlistId: String, name: String) {
        send("POST", "Playlists", playlistId, body = buildJsonObject { put("Name", name) }.toString())
    }

    override suspend fun deletePlaylist(playlistId: String) {
        send("DELETE", "Items", playlistId)
    }

    override suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        send("POST", "Playlists", playlistId, "Items", query = mapOf("Ids" to songIds.joinToString(","), "UserId" to login().userId))
    }

    override suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>) {
        val entries = get("Playlists", playlistId, "Items", query = mapOf("UserId" to login().userId))
            ?.objects("Items").orEmpty().filter { it.stringOrNull("Type") == "Audio" }
        val ids = positions.mapNotNull { entries.getOrNull(it)?.stringOrNull("PlaylistItemId") }
        if (ids.isNotEmpty()) send("DELETE", "Playlists", playlistId, "Items", query = mapOf("EntryIds" to ids.joinToString(",")))
    }

    override suspend fun search(text: String): ServerSearchResults = ServerSearchResults(
        songs = items(mapOf("SearchTerm" to text, "IncludeItemTypes" to "Audio", "Limit" to "50")).map(::song),
        albums = items(mapOf("SearchTerm" to text, "IncludeItemTypes" to "MusicAlbum", "Limit" to "30")).map(::album),
        artists = get("Artists", query = mapOf("SearchTerm" to text, "UserId" to login().userId, "Limit" to "30"))
            ?.objects("Items").orEmpty().map(::artist),
    )

    /** Jellyfin 10.9's `/Audio/{id}/Lyrics`; servers without it (older Jellyfin, Emby) answer 404 → null. */
    override suspend fun lyrics(songId: String): List<LyricLine>? {
        val json = get("Audio", songId, "Lyrics") ?: return null
        val synced = json.objectOrNull("Metadata")?.boolOrNull("IsSynced") == true
        val lines = json.objects("Lyrics").map { line ->
            LyricLine(
                timeMs = if (synced) line.longOrNull("Start")?.let { it / TICKS_PER_MS } else null,
                text = line.stringOrNull("Text").orEmpty().trim(),
            )
        }
        val usable = if (synced && lines.any { it.timeMs == null }) lines.map { it.copy(timeMs = null) } else lines
        return usable.takeIf { it.any { line -> line.text.isNotEmpty() } }
    }

    override fun songIdOf(uri: String): String? {
        val prefix = account.addresses.map { "$it/Audio/" }.firstOrNull { uri.startsWith(it) } ?: return null
        return uri.removePrefix(prefix).substringBefore('/').takeIf { it.isNotEmpty() }
    }

    override suspend fun song(songId: String): ServerSong? = get("Users", USER, "Items", songId)?.let(::song)

    override suspend fun isStarred(songId: String): Boolean =
        get("Users", USER, "Items", songId)?.objectOrNull("UserData")?.boolOrNull("IsFavorite") == true

    override suspend fun setStarred(songId: String, starred: Boolean) {
        send(if (starred) "POST" else "DELETE", "Users", USER, "FavoriteItems", songId)
    }

    override suspend fun isArtistStarred(artistId: String): Boolean = isStarred(artistId)

    override suspend fun setArtistStarred(artistId: String, starred: Boolean) = setStarred(artistId, starred)

    override val starsAlbums: Boolean get() = true

    override suspend fun isAlbumStarred(albumId: String): Boolean = isStarred(albumId)

    override suspend fun setAlbumStarred(albumId: String, starred: Boolean) = setStarred(albumId, starred)

    /** Jellyfin keeps no "now playing" without a playback session, so only a finished play is reported. */
    override suspend fun scrobble(songId: String, submission: Boolean) {
        if (submission) send("POST", "Users", USER, "PlayedItems", songId)
    }

    override suspend fun artistInfo(artistId: String): ArtistInfo {
        val item = get("Users", USER, "Items", artistId)
        val similar = get("Artists", artistId, "Similar", query = mapOf("UserId" to login().userId, "Limit" to "12"))
            ?.objects("Items").orEmpty().map(::artist)
        return ArtistInfo(
            biography = plainBiography(item?.stringOrNull("Overview")),
            imageUrl = item?.takeIf { it.hasPrimaryImage() }?.let { coverUrl(artistId, 600) },
            similar = similar,
        )
    }

    override suspend fun similarSongs(songId: String, count: Int): List<ServerSong> {
        val mix = get("Items", songId, "InstantMix", query = mapOf("UserId" to login().userId, "Limit" to "${count + 1}", "Fields" to FIELDS))
            ?.objects("Items").orEmpty().map(::song).filter { it.id != songId }.take(count)
        if (mix.isNotEmpty()) return mix
        return items(mapOf("IncludeItemTypes" to "Audio", "SortBy" to "Random", "Limit" to "$count")).map(::song).filter { it.id != songId }
    }

    override suspend fun coverUrl(coverId: String, size: Int): String {
        val current = login()
        return url("Items", coverId, "Images", "Primary")
            .addQueryParameter("maxHeight", size.toString())
            .addQueryParameter("quality", "90")
            .addQueryParameter("api_key", current.token)
            .build().toString()
    }

    override suspend fun downloadFile(songId: String): ServerDownload =
        ServerDownload(url("Items", songId, "Download").addQueryParameter("api_key", login().token).build().toString())

    override suspend fun transcodedStream(songId: String): String {
        val current = login()
        return url("Audio", songId, "universal")
            .addQueryParameter("UserId", current.userId)
            .addQueryParameter("DeviceId", current.deviceId)
            .addQueryParameter("api_key", current.token)
            .addQueryParameter("Container", "mp3")
            .addQueryParameter("TranscodingContainer", "mp3")
            .addQueryParameter("TranscodingProtocol", "http")
            .addQueryParameter("AudioCodec", "mp3")
            .addQueryParameter("MaxStreamingBitrate", "320000")
            .build().toString()
    }

    override suspend fun streams(songs: List<ServerSong>): List<ServerStream> {
        val current = login()
        val kbps = streamKbps()
        return songs.map { song ->
            val stream = url("Audio", song.id, "universal")
                .addQueryParameter("UserId", current.userId)
                .addQueryParameter("DeviceId", current.deviceId)
                .addQueryParameter("api_key", current.token)
                .addQueryParameter("Container", "opus,webm|opus,mp3,aac,m4a|aac,m4b|aac,flac,webma,wav,ogg")
                .addQueryParameter("TranscodingContainer", "mp4")
                .addQueryParameter("TranscodingProtocol", "http")
                .addQueryParameter("AudioCodec", "aac")
                .addQueryParameter("MaxStreamingBitrate", if (kbps > 0) "${kbps * 1000}" else "320000000")
                .build().toString()
            ServerStream(song, uri = stream, thumbnailUrl = song.coverId?.let { coverUrl(it, 600) })
        }
    }
}
