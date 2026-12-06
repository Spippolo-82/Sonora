package io.ymusic.ui

import io.ymusic.mediastore.model.MediaStoreItem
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
internal enum class SmartFieldKind { Text, Number, Days, Minutes }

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
    ;

    val ops: List<SmartOp>
        get() = when (kind) {
            SmartFieldKind.Text -> listOf(SmartOp.Contains, SmartOp.NotContains, SmartOp.Is)
            SmartFieldKind.Number -> listOf(SmartOp.Is, SmartOp.AtLeast, SmartOp.AtMost)
            SmartFieldKind.Days -> listOf(SmartOp.InLast, SmartOp.NotInLast)
            SmartFieldKind.Minutes -> listOf(SmartOp.AtLeast, SmartOp.AtMost)
        }

    companion object {
        fun of(key: String?): SmartField? = entries.firstOrNull { it.key == key }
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
    ;

    companion object {
        fun of(key: String?): SmartSort? = entries.firstOrNull { it.key == key }
    }
}

internal data class SmartRule(val field: SmartField, val op: SmartOp, val value: String)

/** A playlist whose songs are the library's songs matching its rules. [id] is negative, below the system lists'. */
internal data class SmartPlaylist(
    val id: Long,
    val name: String,
    val rules: List<SmartRule>,
    val matchAll: Boolean,
    val sort: SmartSort,
    val limit: Int,
) {
    fun songs(library: List<MediaStoreItem>, stats: Map<String, LocalPlayStat>, now: Long): List<MediaStoreItem> {
        val matching = library.filter { item ->
            val stat = stats[item.playlistCode]
            if (matchAll) rules.all { it.matches(item, stat, now) } else rules.any { it.matches(item, stat, now) }
        }
        val sorted = when (sort) {
            SmartSort.Random -> matching.shuffled()
            SmartSort.Title -> matching.sortedBy { it.title.lowercase() }
            SmartSort.Artist -> matching.sortedWith(compareBy({ it.artist?.lowercase() ?: "￿" }, { it.album?.lowercase() }, { it.trackNumber ?: Int.MAX_VALUE }))
            SmartSort.Album -> matching.sortedWith(compareBy({ it.album?.lowercase() ?: "￿" }, { it.trackNumber ?: Int.MAX_VALUE }))
            SmartSort.Year -> matching.sortedByDescending { it.year ?: Int.MIN_VALUE }
            SmartSort.Added -> matching.sortedByDescending { it.createdAt }
            SmartSort.MostPlayed -> matching.sortedByDescending { stats[it.playlistCode]?.watchTimeMs ?: 0L }
            SmartSort.RecentlyPlayed -> matching.sortedByDescending { stats[it.playlistCode]?.lastPlayedAt ?: 0L }
        }
        return if (limit > 0) sorted.take(limit) else sorted
    }

    companion object {
        const val FIRST_ID = -1000L

        fun newId(): Long = FIRST_ID - Random.nextLong(1, Long.MAX_VALUE / 2)
    }
}

private const val DAY_MS = 86_400_000L

internal fun SmartRule.matches(item: MediaStoreItem, stat: LocalPlayStat?, now: Long): Boolean = when (field.kind) {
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
    SmartFieldKind.Number -> {
        val year = item.year
        val n = value.trim().toIntOrNull()
        year != null && n != null && when (op) {
            SmartOp.AtLeast -> year >= n
            SmartOp.AtMost -> year <= n
            else -> year == n
        }
    }
    SmartFieldKind.Days -> {
        val days = value.trim().toLongOrNull()
        if (days == null) {
            false
        } else {
            val at = if (field == SmartField.Added) item.createdAt else stat?.lastPlayedAt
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

/** The songs of smart playlist [id] right now; empty when it is gone or there is no library. */
suspend fun smartPlaylistSongs(graph: AppGraph, id: Long): List<MediaStoreItem> {
    val playlist = SmartPlaylistStore.all(graph.settings).firstOrNull { it.id == id } ?: return emptyList()
    val store = graph.mediaStore ?: return emptyList()
    val stats = graph.playHistory?.localStats().orEmpty()
    val library = store.allItems()
    return withContext(Dispatchers.Default) { playlist.songs(library, stats, Clock.System.now().toEpochMilliseconds()) }
}
