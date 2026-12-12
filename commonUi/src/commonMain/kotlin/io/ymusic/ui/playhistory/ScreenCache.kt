package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.withContext
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The last content of a screen's shelves by key, as text, kept on disk and in memory. */
class ScreenCache(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()

    @Volatile
    private var memory: Map<String, String> = emptyMap()

    /** What [key] held last; from memory when this process already read or wrote it. */
    fun peek(key: String): String? = memory[key]

    suspend fun read(key: String): String? = memory[key] ?: withContext(io) {
        driver.executeQuery(
            null,
            "SELECT value FROM screen_cache WHERE key = ?",
            { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getString(0) else null) },
            1,
        ) { bindString(0, key) }.value
    }?.also { remember(key, it) }

    @OptIn(ExperimentalTime::class)
    suspend fun write(key: String, value: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        if (memory[key] == value) {
            withContext(io) {
                driver.execute(null, "UPDATE screen_cache SET saved_at = ? WHERE key = ?", 2) {
                    bindLong(0, now)
                    bindString(1, key)
                }
            }
            return
        }
        remember(key, value)
        withContext(io) {
            driver.execute(null, "INSERT OR REPLACE INTO screen_cache(key, value, saved_at) VALUES (?, ?, ?)", 3) {
                bindString(0, key)
                bindString(1, value)
                bindLong(2, now)
            }
        }
    }

    /** When [key] was last saved, in epoch ms; null when it holds nothing. */
    suspend fun savedAt(key: String): Long? = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT saved_at FROM screen_cache WHERE key = ?",
            { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null) },
            1,
        ) { bindString(0, key) }.value
    }

    suspend fun remove(key: String) {
        memory = memory - key
        withContext(io) {
            driver.execute(null, "DELETE FROM screen_cache WHERE key = ?", 1) { bindString(0, key) }
        }
    }

    private fun remember(key: String, value: String) {
        memory = memory + (key to value)
    }
}
