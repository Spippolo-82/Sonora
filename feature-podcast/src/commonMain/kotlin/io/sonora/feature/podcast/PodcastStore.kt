package io.sonora.feature.podcast

import io.sonora.core.model.TrackKind
import io.sonora.core.spi.EpisodeState
import io.sonora.core.spi.FeatureRegistry
import io.sonora.core.spi.PlaybackControl
import io.sonora.core.spi.Podcast
import io.ymusic.settings.SettingsStore
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull

/** Subscriptions and episode progress, kept in the settings store. */
internal class PodcastStore(private val settings: SettingsStore) {
    private val subscribed = Parsed(::parseSubscriptions)
    private val left = Parsed(::parseProgress)
    private val seen = Parsed(::parseKnown)

    val subscriptions: Flow<List<Podcast>> = settings.string(SUBSCRIPTIONS, "").map(subscribed::of)
    val progress: Flow<Map<String, EpisodeState>> = settings.string(PROGRESS, "").map(left::of)

    /** One read-change-write of a list at a time: two overlapping ones would drop the first's change. */
    private val writes = Mutex()

    fun subscriptionsNow(): List<Podcast> = subscribed.of(settings.string(SUBSCRIPTIONS, "").value)

    fun stateOf(audioUrl: String): EpisodeState? = left.of(settings.string(PROGRESS, "").value)[audioUrl]

    suspend fun subscribe(podcast: Podcast) = writes.withLock { put(subscriptionsNow().filter { it.feedUrl != podcast.feedUrl } + podcast) }

    /** Adds [podcasts], keeping existing subscriptions; returns how many were new. */
    suspend fun subscribeAll(podcasts: List<Podcast>): Int = writes.withLock {
        val current = subscriptionsNow()
        val known = current.mapTo(mutableSetOf()) { it.feedUrl }
        val added = podcasts.filter { known.add(it.feedUrl) }
        put(current + added)
        added.size
    }

    /** Replaces a subscription's details with what its feed says, if it is still subscribed. */
    suspend fun refresh(podcast: Podcast) = writes.withLock {
        val current = subscriptionsNow()
        if (current.any { it.feedUrl == podcast.feedUrl }) put(current.filter { it.feedUrl != podcast.feedUrl } + podcast)
    }

    suspend fun unsubscribe(feedUrl: String) = writes.withLock { put(subscriptionsNow().filter { it.feedUrl != feedUrl }) }

    private suspend fun put(list: List<Podcast>) {
        settings.putString(SUBSCRIPTIONS, JsonArray(list.sortedBy { it.title.lowercase() }.map(::encode)).toString())
    }

    suspend fun setState(audioUrl: String, state: EpisodeState?) = writes.withLock {
        val map = LinkedHashMap(parseProgress(settings.string(PROGRESS, "").value))
        map.remove(audioUrl)
        if (state != null) map[audioUrl] = state
        val kept = map.entries.toList().takeLast(MAX_PROGRESS)
        settings.putString(
            PROGRESS,
            JsonObject(kept.associate { (url, s) -> url to buildJsonObject { put("p", s.positionMs); put("d", s.played) } }).toString(),
        )
    }

    fun isKnown(audioUrl: String): Boolean = audioUrl in seen.of(settings.string(KNOWN, "").value)

    /** Keeps [audioUrls] as episodes' before any has a state, so a queue or playlist holding them still tells them from songs later. */
    suspend fun know(audioUrls: Collection<String>) = writes.withLock {
        val before = seen.of(settings.string(KNOWN, "").value)
        val fresh = audioUrls.filterTo(LinkedHashSet()) { it !in before }
        if (fresh.isNotEmpty()) settings.putString(KNOWN, JsonArray((before + fresh).toList().takeLast(MAX_KNOWN).map(::JsonPrimitive)).toString())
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
        (podcastJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            Podcast(o.stringOrNull("feed") ?: return@mapNotNull null, o.stringOrNull("title").orEmpty(), o.stringOrNull("author").orEmpty(), o.stringOrNull("image"))
        }
    }

    private fun parseProgress(stored: String): Map<String, EpisodeState> = if (stored.isEmpty()) {
        emptyMap()
    } else {
        ((podcastJson.parseToJsonElement(stored) as? JsonObject) ?: JsonObject(emptyMap())).mapNotNull { (url, value) ->
            val o = value as? JsonObject ?: return@mapNotNull null
            url to EpisodeState((o["p"] as? JsonPrimitive)?.longOrNull ?: 0L, o["d"]?.jsonPrimitive?.booleanOrNull == true)
        }.toMap()
    }

    private fun parseKnown(stored: String): Set<String> = if (stored.isEmpty()) {
        emptySet()
    } else {
        (podcastJson.parseToJsonElement(stored) as? JsonArray).orEmpty().mapNotNullTo(LinkedHashSet()) { (it as? JsonPrimitive)?.contentOrNull }
    }

    /** What a stored text reads as, read again only once the text changes: lists ask for every row. */
    private class Parsed<T>(private val parse: (String) -> T) {
        private val last = MutableStateFlow<Pair<String, T>?>(null)

        fun of(stored: String): T = last.value?.takeIf { it.first == stored }?.second ?: parse(stored).also { last.value = stored to it }
    }

    private companion object {
        const val SUBSCRIPTIONS = "podcast.subscriptions"
        const val PROGRESS = "podcast.progress"
        const val KNOWN = "podcast.known"
        const val MAX_PROGRESS = 1000
        const val MAX_KNOWN = 2000
    }
}

/**
 * Resumes an episode where it was left and keeps its position while it plays; near its end it is marked
 * played.
 */
internal class PodcastProgress(
    private val features: FeatureRegistry,
    private val store: PodcastStore,
    private val scope: CoroutineScope,
    private val log: Logger?,
) {
    /** Streams queued as episodes, so their first play is tracked before any state exists. */
    private val queued = MutableStateFlow(emptySet<String>())

    fun track(urls: Collection<String>) {
        queued.update { it + urls }
        scope.launch {
            try {
                store.know(urls)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log?.fork("podcast-progress")?.log(Logger.Level.WARN, "the episodes queued could not be kept as such", e)
            }
        }
    }

    fun isEpisode(uri: String, artist: String?): Boolean =
        uri in queued.value || store.stateOf(uri) != null || store.isKnown(uri) ||
            !artist.isNullOrEmpty() && store.subscriptionsNow().any { it.title == artist }

    init {
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            features.observe<PlaybackControl>().flatMapLatest { control ->
                control?.nowPlaying?.map { item -> item?.takeIf { it.track?.kind == TrackKind.Episode }?.streamUrl?.let { control to it } } ?: flowOf(null)
            }.distinctUntilChanged().collectLatest { playing ->
                val (control, uri) = playing ?: return@collectLatest
                try {
                    follow(control, uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    log?.fork("podcast-progress")?.log(Logger.Level.WARN, "saving an episode's position failed", e)
                }
            }
        }
    }

    private suspend fun follow(control: PlaybackControl, uri: String) {
        val saved = store.stateOf(uri)
        if (saved != null && !saved.played && saved.positionMs > RESUME_MIN_MS) {
            control.head.first { it.durationMs > 0 }
            control.seekTo(saved.positionMs - RESUME_REWIND_MS)
        }
        var lastSaved = -1L
        while (true) {
            delay(SAVE_EVERY_MS)
            val p = control.head.value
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
