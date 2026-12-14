package io.sonora.feature.tags.reader

import io.sonora.core.spi.tags.EmbeddedPicture
import io.sonora.core.spi.tags.FileTags

internal fun tagsOf(f: Map<String, String>, duration: Long?, picture: EmbeddedPicture?): FileTags = FileTags(
    title = f["TITLE"].clean(),
    artist = f["ARTIST"].clean(),
    album = f["ALBUM"].clean(),
    albumArtist = (f["ALBUMARTIST"] ?: f["ALBUM ARTIST"] ?: f["ALBUM_ARTIST"]).clean(),
    genre = f["GENRE"].clean(),
    track = f["TRACKNUMBER"]?.leadingInt(),
    disc = f["DISCNUMBER"]?.leadingInt(),
    year = (f["DATE"] ?: f["YEAR"] ?: f["ORIGINALDATE"])?.leadingInt()?.takeIf { it in 1000..9999 },
    durationMs = duration?.takeIf { it > 0 },
    gainDb = f["REPLAYGAIN_TRACK_GAIN"]?.decibels(),
    albumGainDb = f["REPLAYGAIN_ALBUM_GAIN"]?.decibels(),
    trackPeak = f["REPLAYGAIN_TRACK_PEAK"]?.trim()?.toDoubleOrNull(),
    albumPeak = f["REPLAYGAIN_ALBUM_PEAK"]?.trim()?.toDoubleOrNull(),
    picture = picture?.takeIf { it.length > 0 },
    lyrics = (f["LYRICS"] ?: f["UNSYNCEDLYRICS"] ?: f["UNSYNCED LYRICS"] ?: f["USLT"])?.removePrefix("\uFEFF").clean(),
)

internal fun String?.clean(): String? = this?.trim()?.trimEnd('\u0000')?.takeIf { it.isNotEmpty() }

internal fun String.leadingInt(): Int? = trim().takeWhile { it in '0'..'9' }.toIntOrNull()

internal fun String.decibels(): Double? = trim().removeSuffix("dB").removeSuffix("db").trim().toDoubleOrNull()

internal fun genreName(value: String): String {
    val v = value.trim()
    val index = v.removePrefix("(").substringBefore(')').toIntOrNull()
    val rest = if (v.startsWith("(")) v.substringAfter(')').trim() else ""
    return when {
        rest.isNotEmpty() -> rest
        index != null -> GENRES.getOrNull(index) ?: v
        else -> v
    }
}

internal val MULTI_KEYS = setOf("ARTIST", "GENRE")

internal val ID3_KEYS = mapOf(
    "TIT2" to "TITLE", "TT2" to "TITLE",
    "TPE1" to "ARTIST", "TP1" to "ARTIST",
    "TALB" to "ALBUM", "TAL" to "ALBUM",
    "TPE2" to "ALBUMARTIST", "TP2" to "ALBUMARTIST",
    "TCON" to "GENRE", "TCO" to "GENRE",
    "TRCK" to "TRACKNUMBER", "TRK" to "TRACKNUMBER",
    "TPOS" to "DISCNUMBER", "TPA" to "DISCNUMBER",
    "TDRC" to "DATE", "TYER" to "YEAR", "TYE" to "YEAR", "TDOR" to "ORIGINALDATE",
)

internal val MP4_KEYS = mapOf(
    "©nam" to "TITLE",
    "©lyr" to "LYRICS",
    "©ART" to "ARTIST",
    "©alb" to "ALBUM",
    "aART" to "ALBUMARTIST",
    "©gen" to "GENRE",
    "gnre" to "GENRE",
    "trkn" to "TRACKNUMBER",
    "disk" to "DISCNUMBER",
    "©day" to "DATE",
)

internal val GENRES = (
    "Blues|Classic Rock|Country|Dance|Disco|Funk|Grunge|Hip-Hop|Jazz|Metal|New Age|Oldies|Other|Pop|R&B|Rap|Reggae|Rock|" +
        "Techno|Industrial|Alternative|Ska|Death Metal|Pranks|Soundtrack|Euro-Techno|Ambient|Trip-Hop|Vocal|Jazz+Funk|Fusion|" +
        "Trance|Classical|Instrumental|Acid|House|Game|Sound Clip|Gospel|Noise|AlternRock|Bass|Soul|Punk|Space|Meditative|" +
        "Instrumental Pop|Instrumental Rock|Ethnic|Gothic|Darkwave|Techno-Industrial|Electronic|Pop-Folk|Eurodance|Dream|" +
        "Southern Rock|Comedy|Cult|Gangsta|Top 40|Christian Rap|Pop/Funk|Jungle|Native American|Cabaret|New Wave|Psychadelic|" +
        "Rave|Showtunes|Trailer|Lo-Fi|Tribal|Acid Punk|Acid Jazz|Polka|Retro|Musical|Rock & Roll|Hard Rock"
    ).split('|')
