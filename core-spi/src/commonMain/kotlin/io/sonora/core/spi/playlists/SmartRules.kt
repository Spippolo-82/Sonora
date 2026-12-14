package io.sonora.core.spi.playlists

import kotlin.random.Random

/** How a rule reads its song: text, the year, a moment (added, last played) or minutes listened. */
enum class SmartFieldKind { Text, Number, Days, Minutes, Seconds, Stars, Bool }

/** [key] is stored: fixed, never renamed. */
enum class SmartField(val key: String, val kind: SmartFieldKind) {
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
enum class SmartOp(val key: String) {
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
enum class SmartSort(val key: String) {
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

data class SmartRule(val field: SmartField, val op: SmartOp, val value: String)

/**
 * A playlist whose songs are the songs of its [sources] matching its rules: [SmartPlaylist.DEVICE], [SmartPlaylist.YOUTUBE]
 * and server account ids. [id] is negative, below the system lists'.
 */
data class SmartPlaylist(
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

    companion object {
        const val FIRST_ID = -1000L

        /** The [sources] key of this device's library. */
        const val DEVICE = "device"

        /** The [sources] key of YouTube: the account's liked songs and the YouTube songs heard in Sonora. */
        const val YOUTUBE = "youtube"

        fun newId(): Long = FIRST_ID - Random.nextLong(1, Long.MAX_VALUE / 2)

        /** True for a smart playlist's id: smart playlists sit below the system lists. */
        fun isSmartId(id: Long): Boolean = id <= FIRST_ID
    }
}

/** A song a smart playlist's rules read, from this device's library, a music server's or YouTube. */
interface SmartSong {
    val title: String
    val artist: String?
    val album: String?
    val genre: String?
    val year: Int?
    val addedAt: Long?
    val trackNumber: Int?
    val durationMs: Long?
}

/** How much a song was listened to on this device, and when last. */
class SmartPlayStat(val watchTimeMs: Long, val lastPlayedAt: Long)

/** The heart and stars a song's menu shows. */
data class SmartMark(val liked: Boolean = false, val rating: Int = 0)

/** What the app knows of a song's listening, heart and stars, for the rules that read them. */
interface SmartSongStats {
    fun playOf(song: SmartSong): SmartPlayStat?

    fun markOf(song: SmartSong): SmartMark
}
