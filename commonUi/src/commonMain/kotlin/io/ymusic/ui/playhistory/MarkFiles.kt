package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.withContext

/** What each device file with a heart or stars holds, by the key of its mark: a code that outlives the file's address. */
class MarkFiles(private val driver: SqlDriver) {
    private val io = playHistoryDispatcher()

    suspend fun all(): Map<String, String> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT key, code FROM mark_file",
            { cursor ->
                val read = HashMap<String, String>()
                while (cursor.next().value) read[cursor.getString(0)!!] = cursor.getString(1)!!
                QueryResult.Value(read)
            },
            0,
        ).value
    }

    suspend fun put(key: String, code: String) {
        withContext(io) {
            driver.execute(null, "INSERT OR REPLACE INTO mark_file(key, code) VALUES (?, ?)", 2) {
                bindString(0, key)
                bindString(1, code)
            }
        }
    }

    suspend fun remove(key: String) {
        withContext(io) { driver.execute(null, "DELETE FROM mark_file WHERE key = ?", 1) { bindString(0, key) } }
    }
}
