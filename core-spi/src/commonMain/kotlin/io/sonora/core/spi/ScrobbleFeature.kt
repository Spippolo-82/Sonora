package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow

enum class ScrobbleService(val id: String, val label: String) {
    LastFm("lastfm", "Last.fm"),
    LibreFm("librefm", "Libre.fm"),
    ListenBrainz("listenbrainz", "ListenBrainz"),
}

/** The well-known error category for an account whose token or session the service refused: only signing in again helps. */
const val SCROBBLE_AUTH_CODE = "scrobble_auth"

/** A connected account: [secret] is the session key (Last.fm, Libre.fm) or the user token (ListenBrainz). */
data class ScrobbleAccount(
    val service: ScrobbleService,
    val user: String,
    val secret: String,
    val apiKey: String? = null,
    val apiSecret: String? = null,
)

/** A playlist ListenBrainz made for the user; [kind] is its generator ("daily-jams", "weekly-exploration"…). */
data class LbPlaylist(val id: String, val title: String, val kind: String, val createdMs: Long?) {
    /** "Daily Jams for rob, 2026-12-10 Thu" → "Daily Jams". */
    val shortTitle: String get() = title.substringBefore(" for ").ifBlank { title }
}

/** [mainArtist] is the first credited artist, what a library files the song under. */
data class LbTrack(
    val title: String,
    val artist: String,
    val mainArtist: String,
    val album: String?,
    val durationMs: Long?,
    val coverUrl: String?,
)

data class LbArtist(val mbid: String, val name: String)

/** An artist to suggest: [because] is the most listened of the user's artists it is like; [score] how many it is like. */
data class LbArtistPick(val artist: LbArtist, val because: String, val score: Int)

/** What ListenBrainz knows of the user whose token opened it. */
interface ListenBrainzReader {
    suspend fun playlistsCreatedFor(user: String): List<LbPlaylist>

    suspend fun playlistTracks(playlistId: String): List<LbTrack>

    /** Artists like the user's most listened ones that are not among them, the ones like several of them first. */
    suspend fun recommendArtists(user: String): List<LbArtistPick>
}

/** Scrobbling to the user's Last.fm, Libre.fm and ListenBrainz accounts, and what those services know. */
interface ScrobbleFeature : AppFeatureComponent {
    val accounts: Flow<Map<ScrobbleService, ScrobbleAccount>>

    /** The accounts kept now, for handing to another device. */
    fun storedAccounts(): Map<ScrobbleService, ScrobbleAccount>

    /** Keeps an account another device already signed in with. */
    suspend fun adopt(account: ScrobbleAccount)

    /** Artists like [artist], from the connected Last.fm account, else ListenBrainz; empty with neither. */
    suspend fun similarArtists(artist: String, limit: Int): List<String>

    fun listenBrainz(token: String): ListenBrainzReader
}
