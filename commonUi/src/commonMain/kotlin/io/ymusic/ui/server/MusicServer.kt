package io.ymusic.ui.server

import io.ymusic.download.ServerFile
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.lyrics.LyricLine
import kmphttp.KmpHttpClient
import kmphttp.create
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.serialization.json.Json
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds

enum class ServerKind(val key: String, val label: String) {
    Navidrome("navidrome", "Navidrome"),
    Subsonic("subsonic", "Subsonic"),
    Jellyfin("jellyfin", "Jellyfin / Emby"),
    Plex("plex", "Plex"),
    ;

    companion object {
        fun of(key: String): ServerKind? = entries.firstOrNull { it.key == key }
    }
}

/** A music server the user signed in to. [password] is kept so an expired session signs in again. */
data class ServerAccount(val kind: ServerKind, val baseUrl: String, val username: String, val password: String)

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
)

data class ServerPlaylist(val id: String, val name: String, val songCount: Int, val durationMs: Long?)

class ServerSearchResults(val songs: List<ServerSong>, val albums: List<ServerAlbum>, val artists: List<ServerArtist>)

enum class AlbumSort { Recent, Name, Artist, Year, Random, MostPlayed, Starred }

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

    suspend fun artistAlbums(artistId: String): List<ServerAlbum>

    suspend fun albumSongs(albumId: String): List<ServerSong>

    suspend fun playlists(): List<ServerPlaylist>

    suspend fun playlistSongs(playlistId: String): List<ServerSong>

    suspend fun search(text: String): ServerSearchResults

    suspend fun coverUrl(coverId: String, size: Int): String

    /** The queue items for [songs]: http streams the local engine plays like files. */
    suspend fun playable(songs: List<ServerSong>): List<PlayableItem.LocalMedia>

    /** The song's lyrics as the server has them, or null. */
    suspend fun lyrics(songId: String): List<LyricLine>?

    /** The song id of one of this server's stream URLs, or null for any other URI. */
    fun songIdOf(uri: String): String?

    /** Whether the user marked the song a favorite on the server. */
    suspend fun isStarred(songId: String): Boolean

    suspend fun setStarred(songId: String, starred: Boolean)

    /** Reports the song as playing now, or with [submission] as played (the server's play count). */
    suspend fun scrobble(songId: String, submission: Boolean)

    /** Where the song's original file is downloaded, as the server stores it. */
    suspend fun downloadFile(songId: String): ServerFile

    /** Up to [count] songs the server mixes from [songId], without it; random songs when it has no mix. */
    suspend fun similarSongs(songId: String, count: Int): List<ServerSong>

    companion object {
        const val PAGE = 60

        fun create(account: ServerAccount, settings: SettingsStore): MusicServer = when (account.kind) {
            ServerKind.Navidrome -> NavidromeServer(account)
            ServerKind.Subsonic -> SubsonicServer(account)
            ServerKind.Jellyfin -> JellyfinServer(account) { ServerSettings.deviceId(settings) }
            ServerKind.Plex -> PlexServer(account) { ServerSettings.deviceId(settings) }
        }
    }
}

/** Where the signed-in account is kept; the server section writes it, lyrics read it. */
object ServerSettings {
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

    /** The signed-in account; a Navidrome sign-in saved before other servers existed still counts. */
    fun account(settings: SettingsStore): ServerAccount? {
        val kind = ServerKind.of(settings.string(KIND, "").value)
        if (kind == null) {
            val url = settings.string(LEGACY_URL, "").value
            val user = settings.string(LEGACY_USER, "").value
            if (url.isEmpty() || user.isEmpty()) return null
            return ServerAccount(ServerKind.Navidrome, url, user, settings.string(LEGACY_PASSWORD, "").value)
        }
        val url = settings.string(URL, "").value
        val user = settings.string(USER, "").value
        if (url.isEmpty() || user.isEmpty()) return null
        return ServerAccount(kind, url, user, settings.string(PASSWORD, "").value)
    }

    fun accountFlow(settings: SettingsStore): Flow<ServerAccount?> =
        combine(listOf(KIND, URL, USER, PASSWORD, LEGACY_URL, LEGACY_USER, LEGACY_PASSWORD).map { settings.string(it, "") }) {
            account(settings)
        }.distinctUntilChanged()

    /** What the sign-in form starts from: the last server's kind, address and user, kept after signing out. */
    fun lastServer(settings: SettingsStore): Triple<ServerKind, String, String> = Triple(
        ServerKind.of(settings.string(LAST_KIND, "").value) ?: ServerKind.Navidrome,
        settings.string(URL, "").value.ifEmpty { settings.string(LEGACY_URL, "").value },
        settings.string(LAST_USER, "").value.ifEmpty { settings.string(LEGACY_USER, "").value },
    )

    suspend fun save(settings: SettingsStore, account: ServerAccount) {
        settings.putString(URL, account.baseUrl)
        settings.putString(USER, account.username)
        settings.putString(PASSWORD, account.password)
        settings.putString(KIND, account.kind.key)
        settings.putString(LAST_KIND, account.kind.key)
        settings.putString(LAST_USER, account.username)
        removeLegacy(settings)
    }

    suspend fun signOut(settings: SettingsStore) {
        settings.remove(PASSWORD)
        settings.remove(USER)
        settings.remove(KIND)
        removeLegacy(settings)
    }

    /** Moves a sign-in saved under the old Navidrome-only keys to the current ones. */
    suspend fun migrate(settings: SettingsStore) {
        if (settings.string(KIND, "").value.isNotEmpty()) return
        val legacy = account(settings) ?: return
        save(settings, legacy)
    }

    private suspend fun removeLegacy(settings: SettingsStore) {
        settings.remove(LEGACY_URL)
        settings.remove(LEGACY_USER)
        settings.remove(LEGACY_PASSWORD)
    }

    /** A stable id Jellyfin and Plex use to tell this install's sessions apart. */
    suspend fun deviceId(settings: SettingsStore): String = settings.string(DEVICE_ID, "").value.ifEmpty {
        val id = (1..32).map { "0123456789abcdef"[Random.nextInt(16)] }.joinToString("")
        settings.putString(DEVICE_ID, id)
        id
    }
}

internal val serverJson = Json { ignoreUnknownKeys = true }

internal val serverHttp: KmpHttpClient by lazy { KmpHttpClient.create { defaultExecuteTimeout = 30.seconds } }

internal fun normalizeBaseUrl(input: String): String {
    val trimmed = input.trim().trimEnd('/')
    return if ("://" in trimmed) trimmed else "https://$trimmed"
}
