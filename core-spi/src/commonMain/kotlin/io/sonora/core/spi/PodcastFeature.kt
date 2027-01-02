package io.sonora.core.spi

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** A subscribed or found podcast. [feedUrl] is its identity. */
data class Podcast(val feedUrl: String, val title: String, val author: String, val imageUrl: String?)

/** One episode; [audioUrl] (the enclosure) is its identity for progress. */
data class Episode(
    val guid: String,
    val title: String,
    val audioUrl: String,
    val publishedMs: Long?,
    val durationMs: Long?,
    val description: String,
    val imageUrl: String?,
)

class PodcastFeed(val podcast: Podcast, val description: String, val episodes: List<Episode>)

/** Where an episode was left: [positionMs] to resume from, or [played]. */
data class EpisodeState(val positionMs: Long, val played: Boolean)

/** The newest episodes across the subscriptions, newest first; [error] is the first feed that failed to load. */
class LatestEpisodes(val episodes: List<Pair<Podcast, Episode>>, val error: Exception?)

/** Podcast subscriptions, their feeds and the progress of their episodes. */
interface PodcastFeature : AppFeatureComponent {
    val subscriptions: Flow<List<Podcast>>

    /** By episode [Episode.audioUrl]. */
    val progress: Flow<Map<String, EpisodeState>>

    fun subscriptionsNow(): List<Podcast>

    /** Adds [podcasts], keeping existing subscriptions; returns how many were new. */
    suspend fun subscribeAll(podcasts: List<Podcast>): Int

    /** Rereads every subscribed feed for its details; a feed that cannot be read goes to [onError]. */
    suspend fun refreshSubscriptions(onError: suspend (Exception) -> Unit)

    suspend fun fetch(feedUrl: String): PodcastFeed

    /** The podcast directory's matches for [term]. */
    suspend fun search(term: String): List<Podcast>

    /** The newest episodes of every subscription. */
    suspend fun latest(): LatestEpisodes

    /** Every episode of the subscriptions left halfway, however old, newest first. */
    suspend fun started(): LatestEpisodes

    fun stateOf(audioUrl: String): EpisodeState?

    suspend fun setState(audioUrl: String, state: EpisodeState?)

    /** Whether the web address [uri] is an episode's: one played, queued or kept in a playlist, or one by the podcast followed as [artist]. */
    fun isEpisode(uri: String, artist: String? = null): Boolean

    /** Plays [episodes] from [startIndex], resuming each where it was left. */
    fun play(episodes: List<Pair<Podcast, Episode>>, startIndex: Int)

    /** The podcast the app is asked to show; the shell brings the podcasts page up while it is set. */
    val opened: StateFlow<Podcast?>

    fun open(podcast: Podcast)
}
