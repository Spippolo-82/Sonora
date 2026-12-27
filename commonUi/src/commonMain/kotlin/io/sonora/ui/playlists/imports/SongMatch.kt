package io.sonora.ui.playlists.imports

import io.sonora.core.spi.playlists.WantedSong
import io.ymusic.ui.matchKey
import kotlin.math.abs

/** How well a found song answers the one looked for: [Sure] is taken as it is, [Doubtful] is shown to the user to check. */
internal enum class SongMatch { Sure, Doubtful }

/**
 * A title's [key] without its version, and the [versions] it names (live, remix…): the same key in another version
 * is another recording. A remaster is not one.
 */
internal class SongTitle(title: String) {
    val key: String
    val versions: Set<String>

    init {
        val tail = VERSION_TAIL.find(title)
        val plain = if (tail == null) title else title.substring(0, tail.range.first)
        key = matchKey(plain).ifEmpty { letters(plain) }
        val notes = BRACKETS.findAll(title).joinToString(" ") { it.value } + " " + tail?.value.orEmpty()
        versions = VERSIONS.filterValues { it.containsMatchIn(notes) }.keys
    }
}

/** Null when [title] by [artist] is another song than [wanted]. */
internal fun matchOf(wanted: WantedSong, title: String, artist: String?, durationMs: Long?): SongMatch? {
    val asked = SongTitle(wanted.title)
    val have = SongTitle(title)
    if (asked.key.isEmpty() || asked.key != have.key) return null
    val sameArtist = sameArtist(wanted.artist, artist)
    if (!sameArtist && wanted.artist.isNotBlank() && !artist.isNullOrBlank()) return null
    val length = durationGap(wanted, durationMs)
    val sure = sameArtist && asked.versions == have.versions && (length == null || length <= SAME_LENGTH_MS)
    return if (sure) SongMatch.Sure else SongMatch.Doubtful
}

/** How far apart the two lengths are, in ms; null while either is unknown. */
internal fun durationGap(wanted: WantedSong, durationMs: Long?): Long? {
    val asked = wanted.durationMs?.takeIf { it > 0 } ?: return null
    val have = durationMs?.takeIf { it > 0 } ?: return null
    return abs(asked - have)
}

/** The first credited artist: services list every one, a library often files the song under the first. */
internal fun mainArtist(artists: String): String = artists.split(ARTIST_SEPARATOR).first().trim().ifEmpty { artists }

private fun sameArtist(wanted: String, have: String?): Boolean {
    val found = letters(have.orEmpty())
    val main = letters(mainArtist(wanted))
    val all = letters(wanted)
    if (found.isEmpty() || main.isEmpty()) return false
    return found == main || found.contains(main) || all.contains(found)
}

// Any script's letters count here: names are not limited to ASCII.
private fun letters(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

private const val SAME_LENGTH_MS = 10_000L

private val ARTIST_SEPARATOR = Regex("""\s*[,;]\s*|\s+(?:&|feat\.?|ft\.?|featuring|with|x)\s+""", RegexOption.IGNORE_CASE)
private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")

/** What Spotify and the stores put after the title: " - Remastered 2011", " - Live at…", " - Radio Edit". */
private val VERSION_TAIL = Regex(
    """\s[-–]\s[^-–]*\b(?:remaster(?:ed)?|live|dal vivo|edit|version|versione|mix|remix|mono|stereo|acoustic|demo|instrumental|from)\b.*$""",
    RegexOption.IGNORE_CASE,
)

private val VERSIONS = mapOf(
    "live" to """live|dal vivo|concert|unplugged""",
    "remix" to """remix|rmx|mix|dub""",
    "acoustic" to """acoustic|acustic[ao]""",
    "instrumental" to """instrumental|strumentale|karaoke""",
    "demo" to """demo""",
    "cover" to """cover|tribute""",
    "speed" to """sped up|slowed|nightcore""",
).mapValues { (_, words) -> Regex("""\b(?:$words)\b""", RegexOption.IGNORE_CASE) }
