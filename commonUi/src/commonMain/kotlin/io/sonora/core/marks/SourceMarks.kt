package io.sonora.core.marks

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import io.sonora.core.spi.FavoriteCapability
import io.sonora.core.spi.LocalSource
import io.sonora.core.spi.RatingCapability
import io.sonora.core.spi.SourceRegistry
import io.sonora.core.spi.YouTubeSource
import io.sonora.core.spi.server.ServerSource
import io.sonora.ui.server.ServerFailure
import io.sonora.ui.server.serverFailure
import io.ymusic.ui.playhistory.ItemMark
import io.ymusic.ui.playhistory.ItemMarks
import kmpcommon.log.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The user's hearts and stars, kept on this device alike for every source and matched with what each source keeps
 * itself: a server its favorites and ratings, YouTube its likes. A change shows at once and waits here for its source
 * while that is out of reach, signed out or keeps none.
 */
class SourceMarks(private val kept: ItemMarks, private val sources: SourceRegistry, private val scope: CoroutineScope, private val log: Logger?, private val taken: TakenMarks? = null) {
    private val turns = MutableStateFlow<Map<String, Mutex>>(emptyMap())
    private val heard = MutableStateFlow(HeardMarks())

    init {
        scope.launch {
            sources.activeSources.collectLatest {
                delay(SETTLE_MS)
                while (true) {
                    sendWaiting()
                    delay(RETRY_MS)
                }
            }
        }
    }

    fun mark(uri: MediaUri): Flow<ItemMark> = kept.mark(keyOf(uri))

    /** Matches [uri]'s mark with its source; a source that does not answer leaves the mark as it is here. */
    suspend fun refresh(uri: MediaUri) {
        exchange(uri)
    }

    /** Whether [uri] is a favorite now, its source asked first where it keeps favorites; null when it did not answer. */
    suspend fun likedNow(uri: MediaUri): Boolean? =
        if (favoritesOf(uri) == null || exchange(uri) == null) kept.get(keyOf(uri)).liked else null

    /** Keeps the heart here, then sends it; [onRefused] hears of a source that answered and would not take it. */
    fun setLiked(uri: MediaUri, liked: Boolean, onRefused: suspend (Throwable) -> Unit = {}) = change(uri, onRefused) { kept.setLiked(it, liked) }

    /** Keeps [stars] from 1 to 5 here, 0 for none, then sends them; [onRefused] as in [setLiked]. */
    fun setRating(uri: MediaUri, stars: Int, onRefused: suspend (Throwable) -> Unit = {}) = change(uri, onRefused) { kept.setRating(it, stars) }

    /** Gives [to] the mark kept for [from], the same song under another address. */
    suspend fun move(from: MediaUri, to: MediaUri) = kept.move(keyOf(from), keyOf(to))

    /** Adds [marks] kept on another device, by [keyOf], where there is none here yet. */
    suspend fun adopt(marks: Map<String, ItemMark>) = kept.adopt(marks)

    /** Every mark kept, by [keyOf]. */
    suspend fun all(): Map<String, ItemMark> = kept.all()

    /** [all] again after every change. */
    fun changes(): Flow<Map<String, ItemMark>> = kept.changes()

    /** Everything with a heart here, again after every change to them. */
    fun hearts(): Flow<List<MediaUri>> = kept.changes().map { it.likedUris() }.distinctUntilChanged()

    /** The marks kept, to read a list's items with, again after every change. */
    fun listed(): Flow<ListedMarks> = kept.changes().combine(heard, ::ListedMarks)

    private fun change(uri: MediaUri, onRefused: suspend (Throwable) -> Unit, keep: suspend (String) -> Unit) {
        scope.launch {
            keep(keyOf(uri))
            exchange(uri)?.takeIf { it.serverFailure() != ServerFailure.Network }?.let { onRefused(it) }
        }
    }

    /** Sends what waits for [uri] and reads what does not; the first failure, or null. */
    private suspend fun exchange(uri: MediaUri): Exception? = turnOf(uri).withLock {
        val hearts = attempt(uri, "heart") { favoritesOf(uri)?.let { matchLike(it, uri) } }
        val stars = attempt(uri, "stars") { ratingsOf(uri)?.let { matchRating(it, uri) } }
        hearts ?: stars
    }

    private suspend fun attempt(uri: MediaUri, what: String, block: suspend () -> Unit): Exception? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log?.fork(what, mapOf("item" to uri.toString()))?.log(Logger.Level.WARN, "the source did not take or tell the $what", e)
        e
    }

    private suspend fun matchLike(source: FavoriteCapability, uri: MediaUri) {
        val key = keyOf(uri)
        val mark = kept.get(key)
        if (mark.likeWaiting && !source.mayKeepNone) {
            source.setFavorite(uri, mark.liked)
            kept.likeSent(key, mark.liked)
            if (!mark.liked) taken?.heartTaken(uri)
            return heard.update { it.copy(likes = it.likes + key) }
        }
        val there = source.isFavorite(uri) ?: return
        if (mark.likeWaiting) {
            if (there != mark.liked) source.setFavorite(uri, mark.liked)
            kept.likeSent(key, mark.liked)
            if (!mark.liked) taken?.heartTaken(uri)
        } else {
            if (mark.liked && !there) taken?.heartTaken(uri)
            kept.likeRead(key, there)
        }
        heard.update { it.copy(likes = it.likes + key) }
    }

    private suspend fun matchRating(source: RatingCapability, uri: MediaUri) {
        val key = keyOf(uri)
        val mark = kept.get(key)
        if (mark.ratingWaiting) {
            source.setRating(uri, mark.rating)
            kept.ratingSent(key, mark.rating)
            if (mark.rating == 0) taken?.starsTaken(uri)
        } else {
            val there = source.rating(uri) ?: 0
            if (mark.rating > 0 && there == 0) taken?.starsTaken(uri)
            kept.ratingRead(key, there)
        }
        heard.update { it.copy(ratings = it.ratings + key) }
    }

    private suspend fun sendWaiting() {
        val waiting = kept.all().mapNotNull { (key, mark) -> uriOf(key)?.takeIf { waits(it, mark) } }
        for (songs in waiting.groupBy { it.sourceType to it.instanceId }.values) {
            var unsent = 0
            for (uri in songs.shuffled()) {
                val failure = exchange(uri)
                if (failure?.serverFailure() == ServerFailure.Network) break
                if (waits(uri, kept.get(keyOf(uri))) && ++unsent == MAX_UNSENT) break
            }
        }
    }

    private fun waits(uri: MediaUri, mark: ItemMark): Boolean =
        mark.likeWaiting && favoritesOf(uri) != null || mark.ratingWaiting && ratingsOf(uri) != null

    private fun favoritesOf(uri: MediaUri) = sources.offer<FavoriteCapability>(uri)?.takeIf { uri.entityType in it.favoriteTypes }

    private fun ratingsOf(uri: MediaUri) = sources.offer<RatingCapability>(uri)?.takeIf { uri.entityType in it.ratedTypes }

    /** One exchange at a time per source, so an answer never undoes a change sent meanwhile. */
    private fun turnOf(uri: MediaUri): Mutex {
        val source = "${uri.sourceType}/${uri.instanceId}"
        return turns.updateAndGet { if (source in it) it else it + (source to Mutex()) }.getValue(source)
    }

    companion object {
        private const val SETTLE_MS = 5_000L
        private const val RETRY_MS = 10 * 60_000L

        /** Marks a source may leave unsent in a row, as while signed out, before the next round is waited for. */
        private const val MAX_UNSENT = 3

        private const val SERVER_KEY = "srv:"
        private const val YOUTUBE_KEY = "yt:"
        private const val FILE_KEY = "uri:"

        /** The stored key of [uri]'s mark: fixed, never changed. */
        fun keyOf(uri: MediaUri): String = when {
            uri.entityType != MediaEntityType.Track -> uri.toString()
            uri.sourceType == ServerSource.SOURCE_TYPE -> "$SERVER_KEY${uri.instanceId}:${uri.entityId}"
            uri.sourceType == YouTubeSource.SOURCE_TYPE -> YOUTUBE_KEY + uri.entityId
            uri.sourceType == LocalSource.FILE_TYPE -> FILE_KEY + uri.entityId
            else -> uri.toString()
        }

        /** The video a [keyOf] key names; null for anything else. */
        fun videoIdOf(key: String): String? = key.takeIf { it.startsWith(YOUTUBE_KEY) }?.removePrefix(YOUTUBE_KEY)?.takeIf { it.isNotEmpty() }

        /** What a [keyOf] key names. */
        fun uriOf(key: String): MediaUri? = when {
            key.startsWith(SERVER_KEY) -> {
                val (instance, id) = key.removePrefix(SERVER_KEY).let { it.substringBefore(':') to it.substringAfter(':', "") }
                if (instance.isEmpty() || id.isEmpty()) null else MediaUri(ServerSource.SOURCE_TYPE, instance, MediaEntityType.Track, id)
            }
            key.startsWith(YOUTUBE_KEY) -> key.removePrefix(YOUTUBE_KEY).takeIf { it.isNotEmpty() }?.let(YouTubeSource::trackUri)
            key.startsWith(FILE_KEY) -> LocalSource.fileUri(key.removePrefix(FILE_KEY))
            else -> MediaUri.parse(key)
        }
    }
}

/** What the marks kept give a heart to. */
internal fun Map<String, ItemMark>.likedUris(): List<MediaUri> = mapNotNull { (key, mark) -> if (mark.liked) SourceMarks.uriOf(key) else null }
