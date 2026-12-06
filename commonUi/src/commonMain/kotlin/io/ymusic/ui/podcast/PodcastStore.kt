package io.ymusic.ui.podcast

import io.ymusic.player.PlayableItem
import io.ymusic.player.Player
import io.ymusic.settings.SettingsStore
import io.ymusic.ui.server.serverJson
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull

/** Where an episode was left: [positionMs] to resume from, or [played]. */
data class EpisodeState(val positionMs: Long, val played: Boolean)

/** Subscriptions and episode progress, kept in the settings store. */
class PodcastStore(private val settings: SettingsStore) {
    val subscriptions: Flow<List<Podcast>> = settings.string(SUBSCRIPTIONS, "").map(::parseSubscriptions)
    val progress: Flow<Map<String, EpisodeState>> = settings.string(PROGRESS, "").map(::parseProgress)

    fun subscriptionsNow(): List<Podcast> = parseSubscriptions(settings.string(SUBSCRIPTIONS, "").value)

    fun stateOf(audioUrl: String): EpisodeState? = parseProgress(settings.string(PROGRESS, "").value)[audioUrl]

    suspend fun subscribe(podcast: Podcast) {
        val list = subscriptionsNow().filter { it.feedUrl != podcast.feedUrl } + podcast
        settings.putString(SUBSCRIPTIONS, JsonArray(list.sortedBy { it.title.lowercase() }.map(::encode)).toString())
    }

    /** Adds [podcasts], keeping existing subscriptions; returns how many were new. */
    suspend fun subscribeAll(podcasts: List<Podcast>): Int {
        val current = subscriptionsNow()
        val known = current.mapTo(mutableSetOf()) { it.feedUrl }
        val added = podcasts.filter { known.add(it.feedUrl) }
        settings.putString(SUBSCRIPTIONS, JsonArray((current + added).sortedBy { it.title.lowercase() }.map(::encode)).toString())
        return added.size
    }

    /** Replaces a subscription's details with what its feed says, if it is still subscribed. */
    suspend fun refresh(podcast: Podcast) {
        if (subscriptionsNow().any { it.feedUrl == podcast.feedUrl }) subscribe(podcast)
    }

    suspend fun unsubscribe(feedUrl: String) {
        settings.putString(SUBSCRIPTIONS, JsonArray(subscriptionsNow().filter { it.feedUrl != feedUrl }.map(::encode)).toString())
    }

    suspend fun setState(audioUrl: String, state: EpisodeState?) {
        val map = LinkedHashMap(parseProgress(settings.string(PROGRESS, "").value))
        map.remove(audioUrl)
        if (state != null) map[audioUrl] = state
        val kept = map.entries.toList().takeLast(MAX_PROGRESS)
        settings.putString(
            PROGRESS,
            JsonObject(kept.associate { (url, s) -> url to buildJsonObject { put("p", s.positionMs); put("d", s.played) } }).toString(),
        )
    }

    private fun encode(p: Podcast) = buildJsonObject {
        put("feed", p.feedUrl)
        put("title", p.title)
        put("author", p.author)
        p.imageUrl?.let { put("image", it) }
    }

    private fun parseSubscriptions(stored: String): List<Podcast> = if (stored.isEmpty()) {
        emptyList()
    } else {
        (serverJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            Podcast(o.stringOrNull("feed") ?: return@mapNotNull null, o.stringOrNull("title").orEmpty(), o.stringOrNull("author").orEmpty(), o.stringOrNull("image"))
        }
    }

    private fun parseProgress(stored: String): Map<String, EpisodeState> = if (stored.isEmpty()) {
        emptyMap()
    } else {
        ((serverJson.parseToJsonElement(stored) as? JsonObject) ?: JsonObject(emptyMap())).mapNotNull { (url, value) ->
            val o = value as? JsonObject ?: return@mapNotNull null
            url to EpisodeState((o["p"] as? JsonPrimitive)?.longOrNull ?: 0L, o["d"]?.jsonPrimitive?.booleanOrNull == true)
        }.toMap()
    }

    private companion object {
        const val SUBSCRIPTIONS = "podcast.subscriptions"
        const val PROGRESS = "podcast.progress"
        const val MAX_PROGRESS = 1000
    }
}

/**
 * Resumes an episode where it was left and keeps its position while it plays; near its end it is marked
 * played. An episode is any queue item whose uri has a saved state or that [isEpisode] recognizes.
 */
class PodcastProgress(
    private val player: Player,
    private val store: PodcastStore,
    scope: CoroutineScope,
    private val log: Logger?,
) {
    /** Uris the podcast screen queued, so their first play is tracked before any state exists. */
    private val queued = mutableSetOf<String>()

    fun track(urls: Collection<String>) {
        queued += urls
    }

    fun isEpisode(uri: String): Boolean = uri in queued || store.stateOf(uri) != null

    init {
        scope.launch {
            player.queue.map { (it.currentItem as? PlayableItem.LocalMedia)?.uri }.distinctUntilChanged().collectLatest { uri ->
                if (uri != null && (uri in queued || store.stateOf(uri) != null)) {
                    try {
                        follow(uri)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log?.fork("podcast-progress")?.log(Logger.Level.WARN, "saving an episode's position failed", e)
                    }
                }
            }
        }
    }

    private suspend fun follow(uri: String) {
        val saved = store.stateOf(uri)
        if (saved != null && !saved.played && saved.positionMs > RESUME_MIN_MS) {
            player.progress.first { it.durationMs > 0 }
            player.seekTo(saved.positionMs - RESUME_REWIND_MS)
        }
        var lastSaved = -1L
        while (true) {
            delay(SAVE_EVERY_MS)
            val p = player.progress.value
            if (p.durationMs <= 0 || p.positionMs == lastSaved) continue
            lastSaved = p.positionMs
            val played = p.durationMs - p.positionMs < PLAYED_WITHIN_MS
            store.setState(uri, EpisodeState(if (played) 0 else p.positionMs, played))
            if (played) return
        }
    }

    private companion object {
        const val SAVE_EVERY_MS = 10_000L
        const val RESUME_MIN_MS = 15_000L
        const val RESUME_REWIND_MS = 5_000L
        const val PLAYED_WITHIN_MS = 45_000L
    }
}
