package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The heart and the 1-5 stars (0 = none) of one item; [likeWaiting] and [ratingWaiting] while its source has not been
 * told of them.
 */
data class ItemMark(
    val liked: Boolean = false,
    val rating: Int = 0,
    val likeWaiting: Boolean = false,
    val ratingWaiting: Boolean = false,
)

/**
 * The hearts and stars of every item, of whatever source, by item key (`yt:<videoId>`, `uri:<uri>`, …). Read whole
 * once, then served from memory; without a [driver] they last as long as the process.
 */
class ItemMarks(private val driver: SqlDriver?) {
    private val io = playHistoryDispatcher()
    private val all = MutableStateFlow<Map<String, ItemMark>?>(null)
    private val loading = Mutex()
    private val writing = Mutex()

    fun mark(key: String): Flow<ItemMark> = all.onStart { load() }.filterNotNull().map { it[key] ?: ItemMark() }.distinctUntilChanged()

    /** [all] again after every change. */
    fun changes(): Flow<Map<String, ItemMark>> = all.onStart { load() }.filterNotNull()

    suspend fun all(): Map<String, ItemMark> {
        load()
        return all.value.orEmpty()
    }

    suspend fun get(key: String): ItemMark = all()[key] ?: ItemMark()

    suspend fun setLiked(key: String, liked: Boolean) = update(key) { it.copy(liked = liked, likeWaiting = true) }

    suspend fun setRating(key: String, rating: Int) = update(key) { it.copy(rating = rating.coerceIn(0, 5), ratingWaiting = true) }

    /** The source now has the heart [liked]; one changed since still waits. */
    suspend fun likeSent(key: String, liked: Boolean) = update(key) { if (it.liked == liked) it.copy(likeWaiting = false) else it }

    suspend fun ratingSent(key: String, rating: Int) = update(key) { if (it.rating == rating) it.copy(ratingWaiting = false) else it }

    /** What the source says of the heart, taken unless the user's own change still waits to be sent. */
    suspend fun likeRead(key: String, liked: Boolean) = update(key) { if (it.likeWaiting) it else it.copy(liked = liked) }

    suspend fun ratingRead(key: String, rating: Int) = update(key) { if (it.ratingWaiting) it else it.copy(rating = rating.coerceIn(0, 5)) }

    /** Moves the mark kept under [from] to [to], where [to] has none, to be sent to its source. */
    suspend fun move(from: String, to: String) {
        val mark = get(from)
        if (!mark.liked && mark.rating == 0) return
        if (get(to) == ItemMark()) update(to) { mark.copy(likeWaiting = mark.liked, ratingWaiting = mark.rating > 0) }
        update(from) { ItemMark() }
    }

    /** Adds [marks] kept on another device, where there is none here yet. */
    suspend fun adopt(marks: Map<String, ItemMark>) {
        load()
        marks.forEach { (key, mark) -> update(key) { if (it == ItemMark()) mark else it } }
    }

    private suspend fun load() {
        loading.withLock {
            if (all.value != null) return
            all.value = if (driver == null) {
                emptyMap()
            } else {
                withContext(io) {
                    driver.executeQuery(
                        null,
                        "SELECT key, liked, rating, like_waiting, rating_waiting FROM item_marks",
                        { cursor ->
                            val read = HashMap<String, ItemMark>()
                            while (cursor.next().value) {
                                read[cursor.getString(0)!!] =
                                    ItemMark(cursor.getLong(1) == 1L, cursor.getLong(2)!!.toInt(), cursor.getLong(3) == 1L, cursor.getLong(4) == 1L)
                            }
                            QueryResult.Value(read)
                        },
                        0,
                    ).value
                }
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun update(key: String, change: (ItemMark) -> ItemMark) {
        load()
        writing.withLock {
            val before = all.value?.get(key) ?: ItemMark()
            val next = change(before)
            if (next == before) return
            all.value = if (next == ItemMark()) all.value.orEmpty() - key else all.value.orEmpty() + (key to next)
            driver ?: return
            withContext(io) {
                if (next == ItemMark()) {
                    driver.execute(null, "DELETE FROM item_marks WHERE key = ?", 1) { bindString(0, key) }
                } else {
                    driver.execute(
                        null,
                        "INSERT OR REPLACE INTO item_marks(key, liked, rating, updated_at, like_waiting, rating_waiting) VALUES (?, ?, ?, ?, ?, ?)",
                        6,
                    ) {
                        bindString(0, key)
                        bindLong(1, if (next.liked) 1L else 0L)
                        bindLong(2, next.rating.toLong())
                        bindLong(3, Clock.System.now().toEpochMilliseconds())
                        bindLong(4, if (next.likeWaiting) 1L else 0L)
                        bindLong(5, if (next.ratingWaiting) 1L else 0L)
                    }
                }
            }
        }
    }
}
