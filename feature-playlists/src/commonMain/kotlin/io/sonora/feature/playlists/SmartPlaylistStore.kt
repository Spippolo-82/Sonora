package io.sonora.feature.playlists

import io.sonora.core.spi.playlists.SmartField
import io.sonora.core.spi.playlists.SmartOp
import io.sonora.core.spi.playlists.SmartPlaylist
import io.sonora.core.spi.playlists.SmartPlaylists
import io.sonora.core.spi.playlists.SmartRule
import io.sonora.core.spi.playlists.SmartSong
import io.sonora.core.spi.playlists.SmartSongStats
import io.sonora.core.spi.playlists.SmartSort
import io.ymusic.settings.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** The smart playlists, kept in the settings under [KEY] as one JSON list. */
internal class SmartPlaylistStore(private val settings: SettingsStore) : SmartPlaylists {
    override val playlists: Flow<List<SmartPlaylist>> = settings.string(KEY, "").map(::parse)

    override fun all(): List<SmartPlaylist> = parse(settings.string(KEY, "").value)

    override suspend fun save(playlist: SmartPlaylist) {
        val list = all()
        val next = if (list.any { it.id == playlist.id }) list.map { if (it.id == playlist.id) playlist else it } else list + playlist
        settings.putString(KEY, encode(next))
    }

    override suspend fun delete(id: Long) {
        settings.putString(KEY, encode(all().filter { it.id != id }))
    }

    override fun <T : SmartSong> pick(playlist: SmartPlaylist, candidates: List<T>, stats: SmartSongStats, now: Long): List<T> =
        pickSmart(playlist, candidates, stats, now)

    private companion object {
        const val KEY = "smart_playlists"
        val json = Json { ignoreUnknownKeys = true }

        fun encode(list: List<SmartPlaylist>): String = JsonArray(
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

        fun parse(stored: String): List<SmartPlaylist> {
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

        fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

        fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.jsonPrimitive?.longOrNull
    }
}
