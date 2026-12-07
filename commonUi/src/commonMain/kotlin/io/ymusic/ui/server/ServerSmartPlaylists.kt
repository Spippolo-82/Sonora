package io.ymusic.ui.server

import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.smart_bool_no
import io.ymusic.ui.resources.smart_bool_yes
import io.ymusic.ui.resources.smart_field_added
import io.ymusic.ui.resources.smart_field_played
import io.ymusic.ui.resources.smart_nd_album_artist
import io.ymusic.ui.resources.smart_nd_bpm
import io.ymusic.ui.resources.smart_nd_comment
import io.ymusic.ui.resources.smart_nd_compilation
import io.ymusic.ui.resources.smart_nd_date_loved
import io.ymusic.ui.resources.smart_nd_duration
import io.ymusic.ui.resources.smart_nd_loved
import io.ymusic.ui.resources.smart_nd_play_count
import io.ymusic.ui.resources.smart_nd_rating
import io.ymusic.ui.resources.smart_op_after
import io.ymusic.ui.resources.smart_op_before
import io.ymusic.ui.resources.smart_op_contains
import io.ymusic.ui.resources.smart_op_ends_with
import io.ymusic.ui.resources.smart_op_in_last
import io.ymusic.ui.resources.smart_op_is
import io.ymusic.ui.resources.smart_op_is_not
import io.ymusic.ui.resources.smart_op_less_than
import io.ymusic.ui.resources.smart_op_more_than
import io.ymusic.ui.resources.smart_op_not_contains
import io.ymusic.ui.resources.smart_op_not_in_last
import io.ymusic.ui.resources.smart_op_starts_with
import io.ymusic.ui.resources.smart_sort_added
import io.ymusic.ui.resources.smart_sort_album
import io.ymusic.ui.resources.smart_sort_artist
import io.ymusic.ui.resources.smart_sort_most_played
import io.ymusic.ui.resources.smart_sort_random
import io.ymusic.ui.resources.smart_sort_rating
import io.ymusic.ui.resources.smart_sort_recently_played
import io.ymusic.ui.resources.smart_sort_title
import io.ymusic.ui.resources.smart_sort_year
import io.ymusic.ui.resources.tag_album
import io.ymusic.ui.resources.tag_artist
import io.ymusic.ui.resources.tag_genre
import io.ymusic.ui.resources.tag_title
import io.ymusic.ui.resources.tag_year
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import org.jetbrains.compose.resources.StringResource

/** Playlists the server fills from rules and keeps up to date itself, so every client sees the same songs. */
interface ServerSmartPlaylists {
    /** The rules of [playlistId] in the server's own form, or null when it is an ordinary playlist. */
    suspend fun rules(playlistId: String): JsonObject?

    /** Creates a smart playlist, or with [playlistId] replaces one's name and rules. */
    suspend fun save(playlistId: String?, name: String, rules: JsonObject): ServerPlaylist

    /** The values the library holds for the text field [key] (genres, artists, albums), to pick from in a rule. */
    suspend fun values(key: String): List<String> = emptyList()
}

internal enum class SmartRuleKind { Text, Number, Date, Bool }

/** A song field Navidrome's rules can test; [key] is Navidrome's own name for it. */
internal enum class SmartRuleField(val key: String, val kind: SmartRuleKind, val label: StringResource) {
    Title("title", SmartRuleKind.Text, Res.string.tag_title),
    Artist("artist", SmartRuleKind.Text, Res.string.tag_artist),
    AlbumArtist("albumartist", SmartRuleKind.Text, Res.string.smart_nd_album_artist),
    Album("album", SmartRuleKind.Text, Res.string.tag_album),
    Genre("genre", SmartRuleKind.Text, Res.string.tag_genre),
    Comment("comment", SmartRuleKind.Text, Res.string.smart_nd_comment),
    Year("year", SmartRuleKind.Number, Res.string.tag_year),
    Rating("rating", SmartRuleKind.Number, Res.string.smart_nd_rating),
    PlayCount("playcount", SmartRuleKind.Number, Res.string.smart_nd_play_count),
    Duration("duration", SmartRuleKind.Number, Res.string.smart_nd_duration),
    Bpm("bpm", SmartRuleKind.Number, Res.string.smart_nd_bpm),
    Loved("loved", SmartRuleKind.Bool, Res.string.smart_nd_loved),
    Compilation("compilation", SmartRuleKind.Bool, Res.string.smart_nd_compilation),
    LastPlayed("lastplayed", SmartRuleKind.Date, Res.string.smart_field_played),
    DateAdded("dateadded", SmartRuleKind.Date, Res.string.smart_field_added),
    DateLoved("dateloved", SmartRuleKind.Date, Res.string.smart_nd_date_loved),
    ;

    val ops: List<SmartRuleOp>
        get() = when (kind) {
            SmartRuleKind.Text -> listOf(
                SmartRuleOp.Contains,
                SmartRuleOp.NotContains,
                SmartRuleOp.Is,
                SmartRuleOp.IsNot,
                SmartRuleOp.StartsWith,
                SmartRuleOp.EndsWith,
            )
            SmartRuleKind.Number -> listOf(SmartRuleOp.Is, SmartRuleOp.IsNot, SmartRuleOp.Gt, SmartRuleOp.Lt)
            SmartRuleKind.Date -> listOf(SmartRuleOp.InTheLast, SmartRuleOp.NotInTheLast, SmartRuleOp.Before, SmartRuleOp.After)
            SmartRuleKind.Bool -> listOf(SmartRuleOp.Is, SmartRuleOp.IsNot)
        }
}

/** [key] is Navidrome's operator name. */
internal enum class SmartRuleOp(val key: String) {
    Contains("contains"),
    NotContains("notContains"),
    Is("is"),
    IsNot("isNot"),
    StartsWith("startsWith"),
    EndsWith("endsWith"),
    Gt("gt"),
    Lt("lt"),
    InTheLast("inTheLast"),
    NotInTheLast("notInTheLast"),
    Before("before"),
    After("after"),
    ;

    /** A yes/no field reads its operator as the answer: "Loved: yes". */
    fun label(kind: SmartRuleKind): StringResource = when (this) {
        Is -> if (kind == SmartRuleKind.Bool) Res.string.smart_bool_yes else Res.string.smart_op_is
        IsNot -> if (kind == SmartRuleKind.Bool) Res.string.smart_bool_no else Res.string.smart_op_is_not
        Contains -> Res.string.smart_op_contains
        NotContains -> Res.string.smart_op_not_contains
        StartsWith -> Res.string.smart_op_starts_with
        EndsWith -> Res.string.smart_op_ends_with
        Gt -> Res.string.smart_op_more_than
        Lt -> Res.string.smart_op_less_than
        InTheLast -> Res.string.smart_op_in_last
        NotInTheLast -> Res.string.smart_op_not_in_last
        Before -> Res.string.smart_op_before
        After -> Res.string.smart_op_after
    }

    /** Days for the in-the-last pair, a YYYY-MM-DD date for before/after. */
    val takesDate: Boolean get() = this == Before || this == After
}

/** An order and the direction its label implies. */
internal enum class SmartRuleSort(val key: String, val descending: Boolean, val label: StringResource) {
    Random("random", false, Res.string.smart_sort_random),
    Title("title", false, Res.string.smart_sort_title),
    Artist("artist", false, Res.string.smart_sort_artist),
    Album("album", false, Res.string.smart_sort_album),
    Year("year", true, Res.string.smart_sort_year),
    DateAdded("dateadded", true, Res.string.smart_sort_added),
    PlayCount("playcount", true, Res.string.smart_sort_most_played),
    LastPlayed("lastplayed", true, Res.string.smart_sort_recently_played),
    Rating("rating", true, Res.string.smart_sort_rating),
}

/** [value] as typed; a yes/no rule ignores it. */
internal data class SmartRuleDraft(val field: SmartRuleField, val op: SmartRuleOp, val value: String) {
    val complete: Boolean
        get() = when {
            this.field.kind == SmartRuleKind.Bool -> true
            this.field.kind == SmartRuleKind.Number || (this.field.kind == SmartRuleKind.Date && !op.takesDate) -> value.trim().toDoubleOrNull() != null
            op.takesDate -> DATE.matches(value.trim())
            else -> value.isNotBlank()
        }

    private fun jsonValue(): JsonPrimitive = when {
        this.field.kind == SmartRuleKind.Bool -> JsonPrimitive(true)
        op.takesDate -> JsonPrimitive(value.trim())
        this.field.kind == SmartRuleKind.Number || this.field.kind == SmartRuleKind.Date -> {
            val n = value.trim().toDouble()
            if (n == kotlin.math.floor(n)) JsonPrimitive(n.toLong()) else JsonPrimitive(n)
        }
        else -> JsonPrimitive(value.trim())
    }

    fun toJson(): JsonObject = buildJsonObject { put(op.key, buildJsonObject { put(field.key, jsonValue()) }) }

    companion object {
        val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    }
}

/** A smart playlist's rules in the one shape this app edits: one all/any list of simple tests, an order, a limit. */
internal data class SmartRules(
    val matchAll: Boolean,
    val rules: List<SmartRuleDraft>,
    val sort: SmartRuleSort,
    val descending: Boolean,
    val limit: Int,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put(if (matchAll) "all" else "any", JsonArray(rules.map { it.toJson() }))
        put("sort", sort.key)
        put("order", if (descending) "desc" else "asc")
        if (limit > 0) put("limit", limit)
    }

    companion object {
        val NEW = SmartRules(
            matchAll = true,
            rules = listOf(SmartRuleDraft(SmartRuleField.Artist, SmartRuleOp.Contains, "")),
            sort = SmartRuleSort.Random,
            descending = false,
            limit = 0,
        )

        /** Null when the rules use something this editor cannot show (nested groups, other fields or tests), so
         *  saving would lose it. */
        fun parse(json: JsonObject): SmartRules? {
            val matchAll = when {
                json["all"] is JsonArray -> true
                json["any"] is JsonArray -> false
                else -> return null
            }
            val list = json[if (matchAll) "all" else "any"] as JsonArray
            val rules = list.map { parseRule(it) ?: return null }
            val sortText = (json["sort"] as? JsonPrimitive)?.contentOrNull.orEmpty().substringBefore(',').trim()
            val sortKey = sortText.trimStart('+', '-').lowercase()
            val sort = if (sortKey.isEmpty()) SmartRuleSort.Random else SmartRuleSort.entries.firstOrNull { it.key == sortKey } ?: return null
            val order = (json["order"] as? JsonPrimitive)?.contentOrNull?.lowercase()
            val descending = when {
                sortText.startsWith('-') -> true
                sortText.startsWith('+') -> false
                order != null -> order == "desc"
                else -> sort.descending
            }
            val limit = (json["limit"] as? JsonPrimitive)?.intOrNull ?: 0
            return SmartRules(matchAll, rules, sort, descending, limit)
        }

        private fun parseRule(element: JsonElement): SmartRuleDraft? {
            val obj = element as? JsonObject ?: return null
            val (opKey, test) = obj.entries.singleOrNull() ?: return null
            val op = SmartRuleOp.entries.firstOrNull { it.key == opKey } ?: return null
            val (fieldKey, raw) = (test as? JsonObject)?.entries?.singleOrNull() ?: return null
            val field = SmartRuleField.entries.firstOrNull { it.key == fieldKey.lowercase() } ?: return null
            if (op !in field.ops) return null
            val primitive = raw as? JsonPrimitive ?: return null
            if (field.kind == SmartRuleKind.Bool) {
                val yes = primitive.booleanOrNull ?: primitive.contentOrNull?.toBooleanStrictOrNull() ?: return null
                return SmartRuleDraft(field, if (yes == (op == SmartRuleOp.Is)) SmartRuleOp.Is else SmartRuleOp.IsNot, "")
            }
            val value = primitive.longOrNull?.toString() ?: primitive.contentOrNull ?: return null
            return SmartRuleDraft(field, op, value)
        }
    }
}
