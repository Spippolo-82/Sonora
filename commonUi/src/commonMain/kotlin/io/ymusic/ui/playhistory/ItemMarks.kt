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

/** The heart and the 1-5 stars (0 = none) of one item. */
data class ItemMark(val liked: Boolean = false, val rating: Int = 0)

/**
 * Hearts and stars kept on this device, by item key (`yt:<videoId>`, `uri:<uri>`, …): for the items whose source
 * keeps none of its own. Read whole once, then served from memory.
 */
class ItemMarks(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()
    private val all = MutableStateFlow<Map<String, ItemMark>?>(null)
    private val loading = Mutex()
    private val writing = Mutex()

    fun mark(key: String): Flow<ItemMark> = all.onStart { load() }.filterNotNull().map { it[key] ?: ItemMark() }.distinctUntilChanged()

    suspend fun all(): Map<String, ItemMark> {
        load()
        return all.value.orEmpty()
    }

    suspend fun setLiked(key: String, liked: Boolean) = update(key) { it.copy(liked = liked) }

    suspend fun setRating(key: String, rating: Int) = update(key) { it.copy(rating = rating.coerceIn(0, 5)) }

    private suspend fun load() {
        loading.withLock {
            if (all.value != null) return
            all.value = withContext(io) {
                driver.executeQuery(
                    null,
                    "SELECT key, liked, rating FROM item_marks",
                    { cursor ->
                        val read = HashMap<String, ItemMark>()
                        while (cursor.next().value) {
                            read[cursor.getString(0)!!] = ItemMark(cursor.getLong(1) == 1L, cursor.getLong(2)!!.toInt())
                        }
                        QueryResult.Value(read)
                    },
                    0,
                ).value
            }
        }
    }

    @OptIn(ExperimentalTime::class)
    private suspend fun update(key: String, change: (ItemMark) -> ItemMark) {
        load()
        writing.withLock {
            val next = change(all.value?.get(key) ?: ItemMark())
            all.value = all.value.orEmpty() + (key to next)
            withContext(io) {
                if (next == ItemMark()) {
                    driver.execute(null, "DELETE FROM item_marks WHERE key = ?", 1) { bindString(0, key) }
                } else {
                    driver.execute(null, "INSERT OR REPLACE INTO item_marks(key, liked, rating, updated_at) VALUES (?, ?, ?, ?)", 4) {
                        bindString(0, key)
                        bindLong(1, if (next.liked) 1L else 0L)
                        bindLong(2, next.rating.toLong())
                        bindLong(3, Clock.System.now().toEpochMilliseconds())
                    }
                }
            }
        }
    }
}
