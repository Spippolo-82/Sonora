package io.ymusic.ui

import io.sonora.core.spi.server.ServerSong
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.player.PlayableItem
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.playhistory.LocalPlayStat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.random.Random
import kotlin.time.Clock

/** How a rule reads its song: text, the year, a moment (added, last played) or minutes listened. */
internal enum class SmartFieldKind { Text, Number, Days, Minutes, Seconds, Stars, Bool }

/** [key] is stored: fixed, never renamed. */
internal enum class SmartField(val key: String, val kind: SmartFieldKind) {
    Title("title", SmartFieldKind.Text),
    Artist("artist", SmartFieldKind.Text),
    Album("album", SmartFieldKind.Text),
    Genre("genre", SmartFieldKind.Text),
    Year("year", SmartFieldKind.Number),
    Added("added", SmartFieldKind.Days),
    Played("played", SmartFieldKind.Days),
    Listened("listened", SmartFieldKind.Minutes),
    Duration("duration", SmartFieldKind.Seconds),
    Rating("rating", SmartFieldKind.Stars),
    Loved("loved", SmartFieldKind.Bool),
    ;

    /** False where [source] tells nothing of it: YouTube has no genre or year. */
    fun readableFrom(source: String): Boolean = source != SmartPlaylist.YOUTUBE || (this != Genre && this != Year)

    val ops: List<SmartOp>
        get() = when (kind) {
            SmartFieldKind.Text -> listOf(SmartOp.Contains, SmartOp.NotContains, SmartOp.Is)
            SmartFieldKind.Number -> listOf(SmartOp.Is, SmartOp.AtLeast, SmartOp.AtMost)
            SmartFieldKind.Days -> listOf(SmartOp.InLast, SmartOp.NotInLast)
            SmartFieldKind.Minutes, SmartFieldKind.Seconds -> listOf(SmartOp.AtLeast, SmartOp.AtMost)
            SmartFieldKind.Stars -> listOf(SmartOp.Is, SmartOp.AtLeast, SmartOp.AtMost)
            SmartFieldKind.Bool -> listOf(SmartOp.Is, SmartOp.IsNot)
        }

    companion object {
        fun of(key: String?): SmartField? = entries.firstOrNull { it.key == key }

        /** The fields every one of [sources] can answer. */
        fun commonTo(sources: Set<String>): List<SmartField> = entries.filter { field -> sources.all(field::readableFrom) }
    }
}

/** [key] is stored: fixed, never renamed. */
internal enum class SmartOp(val key: String) {
    Contains("contains"),
    NotContains("not_contains"),
    Is("is"),
    AtLeast("at_least"),
    AtMost("at_most"),
    InLast("in_last"),
    NotInLast("not_in_last"),
    IsNot("is_not"),
    ;

    companion object {
        fun of(key: String?): SmartOp? = entries.firstOrNull { it.key == key }
    }
}

/** [key] is stored: fixed, never renamed. */
internal enum class SmartSort(val key: String) {
    Random("random"),
    Title("title"),
    Artist("artist"),
    Album("album"),
    Year("year"),
    Added("added"),
    MostPlayed("most_played"),
    RecentlyPlayed("recently_played"),
    Rating("rating"),
    ;

    companion object {
        fun of(key: String?): SmartSort? = entries.firstOrNull { it.key == key }
    }
}

internal data class SmartRule(val field: SmartField, val op: SmartOp, val value: String)

/**
 * A playlist whose songs are the songs of its [sources] matching its rules: [SmartPlaylist.DEVICE] and server account
 * ids. [id] is negative, below the system lists'.
 */
internal data class SmartPlaylist(
    val id: Long,
    val name: String,
    val rules: List<SmartRule>,
    val matchAll: Boolean,
    val sort: SmartSort,
    val limit: Int,
    val sources: Set<String> = setOf(DEVICE),
) {
    val serverIds: Set<String> get() = sources - DEVICE - YOUTUBE

    /** True when every song is a device one, so the Library can list it as its own. */
    val onlyDevice: Boolean get() = sources == setOf(DEVICE)

    fun songs(library: List<MediaStoreItem>, stats: SmartStats, now: Long): List<MediaStoreItem> =
        pick(library.map(SmartSong::Device), stats, now).map { (it as SmartSong.Device).item }

    /** The [candidates] matching the rules, in [sort] order and cut to [limit]; [stats] tells each one's listening, heart and stars. */
    fun pick(candidates: List<SmartSong>, stats: SmartStats, now: Long): List<SmartSong> {
        val played = HashMap<SmartSong, LocalPlayStat?>()
        fun statOf(song: SmartSong) = played.getOrPut(song) { stats.of(song) }
        val matching = candidates.filter { song ->
            val stat = statOf(song)
            if (matchAll) rules.all { it.matches(song, stat, stats, now) } else rules.any { it.matches(song, stat, stats, now) }
        }
        val sorted = when (sort) {
            SmartSort.Random -> matching.shuffled()
            SmartSort.Title -> matching.sortedBy { it.title.lowercase() }
            SmartSort.Artist -> matching.sortedWith(compareBy({ it.artist?.lowercase() ?: "\uFFFF" }, { it.album?.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE }))
            SmartSort.Album -> matching.sortedWith(compareBy({ it.album?.lowercase() ?: "\uFFFF" }, { it.trackNumber ?: Int.MAX_VALUE }))
            SmartSort.Year -> matching.sortedByDescending { it.year ?: Int.MIN_VALUE }
            SmartSort.Added -> matching.sortedByDescending { it.addedAt ?: Long.MIN_VALUE }
            SmartSort.MostPlayed -> matching.sortedByDescending { statOf(it)?.watchTimeMs ?: 0L }
            SmartSort.RecentlyPlayed -> matching.sortedByDescending { statOf(it)?.lastPlayedAt ?: 0L }
            SmartSort.Rating -> matching.sortedByDescending { stats.markOf(it).rating }
        }
        return if (limit > 0) sorted.take(limit) else sorted
    }

    companion object {
        const val FIRST_ID = -1000L

        /** The [sources] key of this device's library. */
        const val DEVICE = "device"

        /** The [sources] key of YouTube: the account's liked songs and the YouTube songs heard in Sonora. */
        const val YOUTUBE = "youtube"

        fun newId(): Long = FIRST_ID - Random.nextLong(1, Long.MAX_VALUE / 2)
    }
}

/** A song a smart playlist's rules read, from this device's library, a music server's or YouTube. */
internal sealed interface SmartSong {
    val title: String
    val artist: String?
    val album: String?
    val genre: String?
    val year: Int?
    val addedAt: Long?
    val trackNumber: Int?
    val durationMs: Long?

    data class Device(val item: MediaStoreItem) : SmartSong {
        override val title get() = item.title
        override val artist get() = item.artist
        override val album get() = item.album
        override val genre get() = item.genre
        override val year get() = item.year
        override val addedAt: Long get() = item.createdAt
        override val trackNumber get() = item.trackNumber
        override val durationMs get() = item.durationMs
    }

    data class Server(val accountId: String, val song: ServerSong) : SmartSong {
        override val title get() = song.title
        override val artist get() = song.artist
        override val album get() = song.album
        override val genre get() = song.genre
        override val year get() = song.year
        override val addedAt get() = song.addedAt
        override val trackNumber get() = song.track
        override val durationMs get() = song.durationMs
    }

    /**
     * YouTube tells no genre, year or track number; [addedAt] is when Sonora first heard it, null for a liked song not heard
     * yet; [liked]: in the account's liked songs.
     */
    data class YouTube(val item: PlayableItem.YtMedia, override val album: String?, override val addedAt: Long?, val liked: Boolean = false) : SmartSong {
        override val title get() = item.title.orEmpty()
        override val artist get() = item.artist
        override val genre: String? get() = null
        override val year: Int? get() = null
        override val trackNumber: Int? get() = null
        override val durationMs get() = item.durationMs
    }
}

private const val DAY_MS = 86_400_000L

internal fun SmartRule.matches(item: SmartSong, stat: LocalPlayStat?, stats: SmartStats, now: Long): Boolean = when (field.kind) {
    SmartFieldKind.Text -> {
        val text = when (field) {
            SmartField.Title -> item.title
            SmartField.Artist -> item.artist
            SmartField.Album -> item.album
            else -> item.genre
        }.orEmpty().lowercase()
        val wanted = value.trim().lowercase()
        when (op) {
            SmartOp.NotContains -> !text.contains(wanted)
            SmartOp.Is -> text == wanted
            else -> text.contains(wanted)
        }
    }
    SmartFieldKind.Number, SmartFieldKind.Stars -> {
        val actual = if (field == SmartField.Rating) stats.markOf(item).rating else item.year
        val n = value.trim().toIntOrNull()
        actual != null && n != null && when (op) {
            SmartOp.AtLeast -> actual >= n
            SmartOp.AtMost -> actual <= n
            else -> actual == n
        }
    }
    SmartFieldKind.Seconds -> {
        val seconds = item.durationMs?.div(1000)
        val n = value.trim().toLongOrNull()
        seconds != null && n != null && if (op == SmartOp.AtMost) seconds <= n else seconds >= n
    }
    SmartFieldKind.Bool -> stats.markOf(item).liked == (op == SmartOp.Is)
    SmartFieldKind.Days -> {
        val days = value.trim().toLongOrNull()
        if (days == null) {
            false
        } else {
            val at = if (field == SmartField.Added) item.addedAt else stat?.lastPlayedAt
            val within = at != null && at >= now - days * DAY_MS
            if (op == SmartOp.NotInLast) !within else within
        }
    }
    SmartFieldKind.Minutes -> {
        val minutes = (stat?.watchTimeMs ?: 0L) / 60_000L
        val n = value.trim().toLongOrNull()
        n != null && if (op == SmartOp.AtMost) minutes <= n else minutes >= n
    }
}

/** The smart playlists, kept in the settings as one JSON list. */
internal object SmartPlaylistStore {
    private const val KEY = "smart_playlists"
    private val json = Json { ignoreUnknownKeys = true }

    fun flow(settings: SettingsStore): Flow<List<SmartPlaylist>> = settings.string(KEY, "").map(::parse)

    fun all(settings: SettingsStore): List<SmartPlaylist> = parse(settings.string(KEY, "").value)

    suspend fun save(settings: SettingsStore, playlist: SmartPlaylist) {
        val list = all(settings)
        val next = if (list.any { it.id == playlist.id }) list.map { if (it.id == playlist.id) playlist else it } else list + playlist
        settings.putString(KEY, encode(next))
    }

    suspend fun delete(settings: SettingsStore, id: Long) {
        settings.putString(KEY, encode(all(settings).filter { it.id != id }))
    }

    private fun encode(list: List<SmartPlaylist>): String = JsonArray(
        list.map { p ->
            buildJsonObject {
                put("id", p.id)
                put("name", p.name)
                put("all", p.matchAll)
                put("sort", p.sort.key)
                put("limit", p.limit)
                if (p.sources != setOf(SmartPlaylist.DEVICE)) put("sources", JsonArray(p.sources.map(::JsonPrimitive)))
                put(
                    "rules",
                    JsonArray(
                        p.rules.map { r ->
                            buildJsonObject {
                                put("field", r.field.key)
                                put("op", r.op.key)
                                put("value", r.value)
                            }
                        },
                    ),
                )
            }
        },
    ).toString()

    private fun parse(stored: String): List<SmartPlaylist> {
        if (stored.isBlank()) return emptyList()
        val array = json.parseToJsonElement(stored) as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val o = element as? JsonObject ?: return@mapNotNull null
            SmartPlaylist(
                id = o.long("id") ?: return@mapNotNull null,
                name = o.string("name") ?: return@mapNotNull null,
                rules = (o["rules"] as? JsonArray).orEmpty().mapNotNull { r ->
                    val rule = r as? JsonObject ?: return@mapNotNull null
                    val field = SmartField.of(rule.string("field")) ?: return@mapNotNull null
                    val op = SmartOp.of(rule.string("op"))?.takeIf { it in field.ops } ?: return@mapNotNull null
                    SmartRule(field, op, rule.string("value").orEmpty())
                },
                matchAll = o.string("all") != "false",
                sort = SmartSort.of(o.string("sort")) ?: SmartSort.Random,
                limit = o.long("limit")?.toInt() ?: 0,
                sources = (o["sources"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet()
                    ?.takeIf { it.isNotEmpty() } ?: setOf(SmartPlaylist.DEVICE),
            )
        }
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.jsonPrimitive?.longOrNull
}

/** The smart playlists' ids and names, for surfaces outside the Library (Android Auto). */
fun smartPlaylistNames(settings: SettingsStore): List<Pair<Long, String>> = SmartPlaylistStore.all(settings).map { it.id to it.name }

/** True for an id [smartPlaylistNames] gives: smart playlists sit below the system lists. */
fun isSmartPlaylistId(id: Long): Boolean = id <= SmartPlaylist.FIRST_ID

/** The device songs of smart playlist [id] right now; empty when it is gone, reads no device songs or there is no library. */
suspend fun smartPlaylistSongs(graph: AppGraph, id: Long): List<MediaStoreItem> {
    val playlist = SmartPlaylistStore.all(graph.settings).firstOrNull { it.id == id }?.takeIf { SmartPlaylist.DEVICE in it.sources } ?: return emptyList()
    val store = graph.mediaStore ?: return emptyList()
    val stats = SmartStats.load(graph)
    val library = store.allItems()
    return withContext(Dispatchers.Default) { playlist.songs(library, stats, Clock.System.now().toEpochMilliseconds()) }
}
