package io.ymusic.ui.server

import io.sonora.core.model.LyricLine
import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.files.FolderLibraryServer
import io.ymusic.ui.files.WebDavFolder
import kmphttp.KmpHttpClient
import kmphttp.create
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

enum class ServerKind(val key: String, val label: String) {
    Navidrome("navidrome", "Navidrome"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin / Emby"),
    Plex("plex", "Plex"),
    WebDav("webdav", "WebDAV"),
    ;

    companion object {
        fun of(key: String): ServerKind? = entries.firstOrNull { it.key == key }
    }
}

/** A music server the user signed in to. [password] is kept so an expired session signs in again; [id] tells
 *  servers apart once added (empty until then); [name] is the user's own, empty to show the address instead. */
data class ServerAccount(
    val kind: ServerKind,
    val baseUrl: String,
    val username: String,
    val password: String,
    val id: String = "",
    val name: String = "",
    /** The address to use at home, on one of [homeWifi] (or, without a Wi-Fi name, when it answers). */
    val localUrl: String = "",
    val homeWifi: List<String> = emptyList(),
    val autoLocal: Boolean = false,
    /** The saved [baseUrl] while [baseUrl] is the home one; never stored. */
    val mainUrl: String = "",
) {
    /** Every address the server answers on, so a stream saved under either is still the server's. */
    val addresses: List<String> get() = listOf(baseUrl, localUrl, mainUrl).filter { it.isNotBlank() }.map { it.trimEnd('/') }.distinct()
}

enum class RatedKind { Song, Album, Artist }

/** [coverId] is what [MusicServer.coverUrl] takes; null when the server has no art for it. */
data class ServerArtist(val id: String, val name: String, val albumCount: Int?, val coverId: String? = null)

data class ServerAlbum(
    val id: String,
    val name: String,
    val artist: String?,
    val artistId: String?,
    val year: Int?,
    val songCount: Int,
    val coverId: String?,
    val starred: Boolean = false,
    /** The user's 1-5 stars; null when unrated or the server keeps no ratings. */
    val rating: Int? = null,
)

data class ServerSong(
    val id: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val albumId: String?,
    val durationMs: Long?,
    val track: Int?,
    val disc: Int?,
    val coverId: String?,
    /** The track's ReplayGain in dB, when the server has measured it. */
    val gainDb: Double? = null,
    val artistId: String? = null,
    /** The album's ReplayGain in dB and the track's and album's peaks (1.0 = full scale), when the server has them. */
    val albumGainDb: Double? = null,
    val trackPeak: Double? = null,
    val albumPeak: Double? = null,
    val genre: String? = null,
    val starred: Boolean = false,
    /** The user's 1-5 stars; null when unrated or the server keeps no ratings. */
    val rating: Int? = null,
    val year: Int? = null,
    /** When the server added the song, in epoch ms. */
    val addedAt: Long? = null,
)

/** The queue a server keeps for its user across clients: [positionMs] into [currentId], saved by [changedBy]. */
data class ServerPlayQueue(val songs: List<ServerSong>, val currentId: String?, val positionMs: Long, val changedBy: String?)

/** [smart]: filled by the server from rules, so its songs cannot be added or removed by hand. */
data class ServerPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val durationMs: Long?,
    val smart: Boolean = false,
    val coverId: String? = null,
)

/** What the server knows about an artist: a biography (plain text), a picture, artists like it. */
data class ArtistInfo(val biography: String?, val imageUrl: String?, val similar: List<ServerArtist>)

class ServerSearchResults(val songs: List<ServerSong>, val albums: List<ServerAlbum>, val artists: List<ServerArtist>)

enum class AlbumSort { Recent, Name, Artist, Year, Random, MostPlayed, Starred }

/** The library's song orders; a server lists the ones it can in [MusicServer.songSorts]. */
enum class SongSort { Title, Artist, Album, Recent, Year, MostPlayed, RecentlyPlayed, Random }

/** A genre as the server tallies it; [id] is what the server filters by (the name where it has no ids). */
data class ServerGenre(val id: String, val name: String, val songCount: Int?, val albumCount: Int?)

/** What a library list narrows to: the user's favorites, one genre. */
data class LibraryFilter(val starred: Boolean = false, val genre: ServerGenre? = null) {
    val none: Boolean get() = !starred && genre == null
}

/** Wrong user or password: the one sign-in failure the screen explains in words. */
class ServerAuthException : Exception("music server: bad credentials")

/** One music server's library, whatever its API: what the server section browses and plays. */
interface MusicServer {
    val account: ServerAccount

    /** The album orders this server can list; the first is the default. */
    val albumSorts: List<AlbumSort>

    /** Signs in if not signed in yet; throws [ServerAuthException] on bad credentials. */
    suspend fun signIn()

    suspend fun albums(sort: AlbumSort, start: Int, count: Int): List<ServerAlbum>

    suspend fun artists(): List<ServerArtist>

    /** The artists credited for whole albums. */
    suspend fun albumArtists(): List<ServerArtist> = artists()

    /** Whether [albumArtists] lists other artists than [artists]. */
    val listsAlbumArtists: Boolean get() = false

    /** Whether the user can mark artists as favorites on this server, so [starredArtists] lists them. */
    val starsArtists: Boolean get() = false

    suspend fun starredArtists(): List<ServerArtist> = emptyList()

    suspend fun isArtistStarred(artistId: String): Boolean = false

    suspend fun setArtistStarred(artistId: String, starred: Boolean) {}

    /** Whether the user can mark albums as favorites on this server. */
    val starsAlbums: Boolean get() = false

    suspend fun isAlbumStarred(albumId: String): Boolean = false

    suspend fun setAlbumStarred(albumId: String, starred: Boolean) {}

    /** Whether the user can give songs, albums and artists 1 to 5 stars on this server. */
    val ratesItems: Boolean get() = false

    /** The user's stars for [id], a song, album or artist as [kind] says; null when unrated. */
    suspend fun rating(kind: RatedKind, id: String): Int? = null

    /** Gives [id] [stars] from 1 to 5; 0 takes its rating away. */
    suspend fun setRating(kind: RatedKind, id: String, stars: Int) {}

    /** The song orders [songs] takes; empty where the server can't list its songs. */
    val songSorts: List<SongSort> get() = emptyList()

    suspend fun songs(sort: SongSort, filter: LibraryFilter, start: Int, count: Int): List<ServerSong> = emptyList()

    /** Empty where the server keeps no genres. */
    suspend fun genres(): List<ServerGenre> = emptyList()

    /** Whether [albums] takes a [LibraryFilter]. */
    val filtersAlbums: Boolean get() = false

    suspend fun albums(sort: AlbumSort, filter: LibraryFilter, start: Int, count: Int): List<ServerAlbum> =
        if (filter.none) albums(sort, start, count) else emptyList()

    suspend fun artistAlbums(artistId: String): List<ServerAlbum>

    suspend fun albumSongs(albumId: String): List<ServerSong>

    suspend fun playlists(): List<ServerPlaylist>

    /** Rule-based playlists the server keeps itself; null when it has none. */
    val smartPlaylists: ServerSmartPlaylists? get() = null

    suspend fun playlistSongs(playlistId: String): List<ServerSong>

    suspend fun createPlaylist(name: String, songIds: List<String> = emptyList()): ServerPlaylist

    suspend fun renamePlaylist(playlistId: String, name: String)

    suspend fun deletePlaylist(playlistId: String)

    suspend fun addToPlaylist(playlistId: String, songIds: List<String>)

    /** Takes out the songs at [positions] of [playlistSongs]' list. */
    suspend fun removeFromPlaylist(playlistId: String, positions: List<Int>)

    suspend fun search(text: String): ServerSearchResults

    suspend fun coverUrl(coverId: String, size: Int): String

    /** The queue items for [songs]: http streams the local engine plays like files. */
    suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia>

    /** The song's lyrics as the server has them, or null. */
    suspend fun lyrics(songId: String): List<LyricLine>?

    /** The song id of one of this server's stream URLs, or null for any other URI. */
    fun songIdOf(uri: String): String?

    /** A stream of the song transcoded to a format every engine decodes, or null when the server can't transcode. */
    suspend fun transcodedStream(songId: String): String? = null

    /** Whether the user marked the song a favorite on the server. */
    suspend fun isStarred(songId: String): Boolean

    suspend fun setStarred(songId: String, starred: Boolean)

    /** Reports the song as playing now, or with [submission] as played (the server's play count). */
    suspend fun scrobble(songId: String, submission: Boolean)

    /** The artist's biography, picture and similar artists, as far as the server has them. */
    suspend fun artistInfo(artistId: String): ArtistInfo

    /** Where the song's original file is downloaded, as the server stores it. */
    suspend fun downloadFile(songId: String): ServerFile

    /** Up to [count] songs the server mixes from [songId], without it; random songs when it has no mix. */
    suspend fun similarSongs(songId: String, count: Int): List<ServerSong>

    /** Whether the server keeps a play queue per user (Subsonic's savePlayQueue). */
    val keepsPlayQueue: Boolean get() = false

    /** The saved queue, or null when there is none or the server keeps none. */
    suspend fun playQueue(): ServerPlayQueue? = null

    /** One song by id, with its album and artist ids; null when the server has no such song. */
    suspend fun song(songId: String): ServerSong?

    /** Saves the queue for the user's other devices; does nothing where [keepsPlayQueue] is false. */
    suspend fun savePlayQueue(songIds: List<String>, currentId: String, positionMs: Long) = Unit

    companion object {
        const val PAGE = 60

        fun create(account: ServerAccount, settings: SettingsStore): MusicServer = when (account.kind) {
            ServerKind.Navidrome -> NavidromeServer(account, streamKbps = { streamKbps(settings) })
            ServerKind.Subsonic -> SubsonicServer(account, streamKbps = { streamKbps(settings) })
            ServerKind.Jellyfin -> JellyfinServer(account, deviceId = { ServerSettings.deviceId(settings) }, streamKbps = { streamKbps(settings) })
            ServerKind.Plex -> PlexServer(account) { ServerSettings.deviceId(settings) }
            ServerKind.WebDav -> FolderLibraryServer(account, WebDavFolder(account, serverHttp))
        }
    }
}

/**
 * The music servers the user added, one of them active: the one the server pages, lyrics, Auto DJ and
 * downloads talk to. Kept as a JSON list; a sign-in saved before there could be several still counts.
 */
object ServerSettings {
    private const val ACCOUNTS = "server.accounts"
    private const val ACTIVE = "server.active"
    private const val KIND = "server.kind"
    private const val URL = "server.url"
    private const val USER = "server.user"
    private const val PASSWORD = "server.password"
    private const val DEVICE_ID = "server.device_id"
    private const val LAST_KIND = "server.last_kind"
    private const val LAST_USER = "server.last_user"

    private const val LEGACY_URL = "navidrome.url"
    private const val LEGACY_USER = "navidrome.user"
    private const val LEGACY_PASSWORD = "navidrome.password"

    /** The servers, each at the address to use now: the home one where [ServerEndpoints] found the home network. */
    fun accounts(settings: SettingsStore): List<ServerAccount> = storedAccounts(settings).map(ServerEndpoints::effective)

    /** The servers as the user saved them, each at its main address. */
    fun storedAccounts(settings: SettingsStore): List<ServerAccount> {
        val stored = settings.string(ACCOUNTS, "").value
        if (stored.isNotEmpty()) return parse(stored)
        return listOfNotNull(singleAccount(settings))
    }

    fun storedAccountsFlow(settings: SettingsStore): Flow<List<ServerAccount>> =
        combine(storedKeys.map { settings.string(it, "") }) { storedAccounts(settings) }.distinctUntilChanged()

    fun storedAccountById(settings: SettingsStore, id: String): ServerAccount? = storedAccounts(settings).firstOrNull { it.id == id }

    /** The active server, or null when none was added. */
    fun account(settings: SettingsStore): ServerAccount? {
        val all = accounts(settings)
        val active = settings.string(ACTIVE, "").value
        return all.firstOrNull { it.id == active } ?: all.firstOrNull()
    }

    fun accountsFlow(settings: SettingsStore): Flow<List<ServerAccount>> =
        combine(storedKeys.map { settings.string(it, "") } + ServerEndpoints.home) { accounts(settings) }.distinctUntilChanged()

    fun accountFlow(settings: SettingsStore): Flow<ServerAccount?> =
        combine(storedKeys.map { settings.string(it, "") } + ServerEndpoints.home) { account(settings) }.distinctUntilChanged()

    fun accountById(settings: SettingsStore, id: String): ServerAccount? = accounts(settings).firstOrNull { it.id == id }

    /** What the sign-in form starts from: the last server's kind and user. */
    fun lastServer(settings: SettingsStore): Triple<ServerKind, String, String> = Triple(
        ServerKind.of(settings.string(LAST_KIND, "").value) ?: ServerKind.Navidrome,
        "",
        settings.string(LAST_USER, "").value,
    )

    /** Adds [account] (replacing one with the same server and user) and makes it the active one. */
    suspend fun save(settings: SettingsStore, account: ServerAccount) {
        val existing = storedAccounts(settings)
        val same = existing.firstOrNull { it.kind == account.kind && it.baseUrl == account.baseUrl && it.username == account.username }
        val saved = account.copy(id = same?.id ?: account.id.ifEmpty { newId() }, name = account.name.ifBlank { same?.name.orEmpty() })
        val list = existing.map { if (it.id == saved.id) saved else it }.let { if (same == null) it + saved else it }
        store(settings, list)
        settings.putString(ACTIVE, saved.id)
        settings.putString(LAST_KIND, saved.kind.key)
        settings.putString(LAST_USER, saved.username)
    }

    /** Replaces the server with [account]'s id, keeping its place in the list, the active server and its source key. */
    suspend fun update(settings: SettingsStore, account: ServerAccount) {
        store(settings, storedAccounts(settings).map { if (it.id == account.id) account else it })
        settings.putString(LAST_KIND, account.kind.key)
        settings.putString(LAST_USER, account.username)
    }

    suspend fun setActive(settings: SettingsStore, id: String) {
        settings.putString(ACTIVE, id)
    }

    suspend fun remove(settings: SettingsStore, id: String) {
        val list = storedAccounts(settings).filter { it.id != id }
        store(settings, list)
        if (settings.string(ACTIVE, "").value == id) settings.putString(ACTIVE, list.firstOrNull()?.id.orEmpty())
    }

    /** Removes the active server. */
    suspend fun signOut(settings: SettingsStore) {
        account(settings)?.let { remove(settings, it.id) }
    }

    /** Moves a sign-in saved under the single-server keys into the list. */
    suspend fun migrate(settings: SettingsStore) {
        if (settings.string(ACCOUNTS, "").value.isNotEmpty()) return
        val single = singleAccount(settings) ?: return
        store(settings, listOf(single))
        settings.putString(ACTIVE, single.id)
    }

    private suspend fun store(settings: SettingsStore, list: List<ServerAccount>) {
        settings.putString(
            ACCOUNTS,
            JsonArray(
                list.map { a ->
                    buildJsonObject {
                        put("id", a.id)
                        put("kind", a.kind.key)
                        put("url", a.baseUrl)
                        put("user", a.username)
                        put("password", a.password)
                        if (a.name.isNotEmpty()) put("name", a.name)
                        if (a.localUrl.isNotEmpty()) put("localUrl", a.localUrl)
                        if (a.homeWifi.isNotEmpty()) put("homeWifi", JsonArray(a.homeWifi.map(::JsonPrimitive)))
                        if (a.autoLocal) put("autoLocal", true)
                    }
                },
            ).toString(),
        )
        for (key in listOf(KIND, URL, USER, PASSWORD, LEGACY_URL, LEGACY_USER, LEGACY_PASSWORD)) settings.remove(key)
    }

    private fun parse(stored: String): List<ServerAccount> =
        (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            ServerAccount(
                kind = ServerKind.of(o.stringOrNull("kind").orEmpty()) ?: return@mapNotNull null,
                baseUrl = o.stringOrNull("url") ?: return@mapNotNull null,
                username = o.stringOrNull("user") ?: return@mapNotNull null,
                password = o.stringOrNull("password").orEmpty(),
                id = o.stringOrNull("id") ?: return@mapNotNull null,
                name = o.stringOrNull("name").orEmpty(),
                localUrl = o.stringOrNull("localUrl").orEmpty(),
                homeWifi = (o["homeWifi"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
                autoLocal = (o["autoLocal"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }

    /** The one account saved before servers became a list (under the Navidrome-only keys before that). */
    private fun singleAccount(settings: SettingsStore): ServerAccount? {
        val kind = ServerKind.of(settings.string(KIND, "").value)
        val (url, user, password) = if (kind == null) {
            Triple(settings.string(LEGACY_URL, "").value, settings.string(LEGACY_USER, "").value, settings.string(LEGACY_PASSWORD, "").value)
        } else {
            Triple(settings.string(URL, "").value, settings.string(USER, "").value, settings.string(PASSWORD, "").value)
        }
        if (url.isEmpty() || user.isEmpty()) return null
        return ServerAccount(kind ?: ServerKind.Navidrome, url, user, password, id = SINGLE_ID)
    }

    private const val SINGLE_ID = "first"

    private val storedKeys = listOf(ACCOUNTS, ACTIVE, KIND, URL, USER, PASSWORD, LEGACY_URL, LEGACY_USER, LEGACY_PASSWORD)

    private fun newId(): String = (1..12).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")

    /** A stable id Jellyfin and Plex use to tell this install's sessions apart. */
    suspend fun deviceId(settings: SettingsStore): String = settings.string(DEVICE_ID, "").value.ifEmpty {
        val id = (1..32).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")
        settings.putString(DEVICE_ID, id)
        id
    }
}

/** Server biographies come as HTML (Last.fm's, with a "Read more" link): the plain text, without the link. */
internal fun plainBiography(html: String?): String? = html
    ?.replace(Regex("<a [^>]*>.*?</a>", RegexOption.IGNORE_CASE), "")
    ?.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    ?.replace(Regex("<[^>]+>"), "")
    ?.replace("&amp;", "&")?.replace("&quot;", "\"")?.replace("&#39;", "'")?.replace("&lt;", "<")?.replace("&gt;", ">")
    ?.trim()
    ?.takeIf { it.length > 1 }

internal val serverJson = Json { ignoreUnknownKeys = true }

internal val serverHttp: KmpHttpClient by lazy { KmpHttpClient.create {
    defaultExecuteTimeout = 30.seconds
    interceptors += projectcommon.net.HostCredentials.interceptor
    interceptors += projectcommon.net.ByteRangeFragment.interceptor
} }

internal fun normalizeBaseUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    return if ("://" in trimmed) trimmed else "https://$trimmed"
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun isoMillis(text: String): Long? = try {
    kotlin.time.Instant.parse(text).toEpochMilliseconds()
} catch (e: IllegalArgumentException) {
    null
}
