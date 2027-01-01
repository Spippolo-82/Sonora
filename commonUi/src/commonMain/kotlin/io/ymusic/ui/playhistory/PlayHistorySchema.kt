package io.ymusic.ui.playhistory

import app.cash.sqldelight.db.AfterVersion
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema

/**
 * Watch-time tables are accumulators; [yt_video_metadata] is a display snapshot for the YouTube
 * chart (legacy split: YtPlayHistoryDb vs YtVideoMetadataDb). [play_again] holds whole saved queues
 * ([PlayAgainStore]). [listen_log] has one row per listen, with its time ([ListenLog]); rows of either may come from a linked device.
 * [item_marks] holds the heart and stars of every item, and whether its source still has to be told ([ItemMarks]).
 * [mark_file] tells the device files among them by what they hold ([MarkFiles]).
 * [folder_track] and [folder_playlist] index the music of network folders ([io.ymusic.ui.files.FolderIndex]).
 * [screen_cache] keeps the last content of a screen's shelves, shown at once while they refresh ([ScreenCache]).
 * [imported_watch_time] is how much of a row's watch time came from another app.
 */
object PlayHistorySchema : SqlSchema<QueryResult.Value<Unit>> {
    override val version: Long get() = 15

    override fun create(driver: SqlDriver): QueryResult.Value<Unit> {
        driver.exec(
            """
            CREATE TABLE local_play_history (
                code TEXT PRIMARY KEY NOT NULL,
                watch_time INTEGER NOT NULL,
                tracked_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        driver.exec("CREATE INDEX local_play_history_watch_time ON local_play_history(watch_time)")
        driver.exec("CREATE INDEX local_play_history_tracked_at ON local_play_history(tracked_at)")
        createYtHistory(driver)
        createYtMetadata(driver)
        createPlayAgain(driver)
        addPlayAgainStrip(driver)
        addPlayAgainSource(driver)
        createListenLog(driver)
        addDevices(driver)
        createScreenCache(driver)
        addPlayAgainLabel(driver)
        createMixedPlaylists(driver)
        createItemMarks(driver)
        createFolderIndex(driver)
        createImportedWatchTime(driver)
        addMarksWaiting(driver)
        createMarkFiles(driver)
        return QueryResult.Unit
    }

    override fun migrate(
        driver: SqlDriver,
        oldVersion: Long,
        newVersion: Long,
        vararg callbacks: AfterVersion,
    ): QueryResult.Value<Unit> {
        if (oldVersion < 2) {
            createYtMetadata(driver)
            driver.exec(
                """
                INSERT INTO yt_video_metadata(
                    video_id, title, artist, thumbnail_url, duration, duration_ms, last_updated
                )
                SELECT video_id, title, artist, thumbnail_url, duration, duration_ms, tracked_at
                FROM yt_play_history
                WHERE live = 0
                """.trimIndent(),
            )
            driver.exec(
                """
                CREATE TABLE yt_play_history_new (
                    video_id TEXT PRIMARY KEY NOT NULL,
                    watch_time INTEGER NOT NULL,
                    tracked_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            driver.exec(
                """
                INSERT INTO yt_play_history_new(video_id, watch_time, tracked_at)
                SELECT video_id, watch_time, tracked_at FROM yt_play_history
                """.trimIndent(),
            )
            driver.exec("DROP TABLE yt_play_history")
            driver.exec("ALTER TABLE yt_play_history_new RENAME TO yt_play_history")
            driver.exec("CREATE INDEX yt_play_history_watch_time ON yt_play_history(watch_time)")
            driver.exec("CREATE INDEX yt_play_history_tracked_at ON yt_play_history(tracked_at)")
        }
        if (oldVersion < 3) {
            createPlayAgain(driver)
        }
        if (oldVersion < 4) {
            addPlayAgainStrip(driver)
        }
        if (oldVersion < 5) {
            addPlayAgainSource(driver)
        }
        if (oldVersion < 6) {
            createListenLog(driver)
        }
        if (oldVersion < 7) {
            addDevices(driver)
        }
        if (oldVersion < 8) {
            createScreenCache(driver)
        }
        if (oldVersion < 9) {
            addPlayAgainLabel(driver)
        }
        if (oldVersion < 10) {
            createMixedPlaylists(driver)
        }
        if (oldVersion < 11) {
            createItemMarks(driver)
        }
        if (oldVersion < 12) {
            createFolderIndex(driver)
        }
        if (oldVersion < 13) {
            createImportedWatchTime(driver)
        }
        if (oldVersion < 14) {
            addMarksWaiting(driver)
        }
        if (oldVersion < 15) {
            createMarkFiles(driver)
        }
        return QueryResult.Unit
    }

    private fun createMixedPlaylists(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE mixed_playlist (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                items TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    private fun createItemMarks(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE IF NOT EXISTS item_marks (
                key TEXT PRIMARY KEY NOT NULL,
                liked INTEGER NOT NULL,
                rating INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    /** The marks already here were kept because their source took none, so they wait to be sent. */
    private fun addMarksWaiting(driver: SqlDriver) {
        val added = driver.executeQuery(null, "PRAGMA table_info(item_marks)", { cursor ->
            var found = false
            while (cursor.next().value) found = found || cursor.getString(1) == "like_waiting"
            QueryResult.Value(found)
        }, 0).value
        if (added) return
        driver.exec("ALTER TABLE item_marks ADD COLUMN like_waiting INTEGER NOT NULL DEFAULT 0")
        driver.exec("ALTER TABLE item_marks ADD COLUMN rating_waiting INTEGER NOT NULL DEFAULT 0")
        driver.exec("UPDATE item_marks SET like_waiting = liked, rating_waiting = CASE WHEN rating > 0 THEN 1 ELSE 0 END")
    }

    private fun createMarkFiles(driver: SqlDriver) {
        driver.exec("CREATE TABLE IF NOT EXISTS mark_file (key TEXT PRIMARY KEY NOT NULL, code TEXT NOT NULL)")
    }

    private fun createFolderIndex(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE IF NOT EXISTS folder_track (
                account_id TEXT NOT NULL,
                path TEXT NOT NULL,
                size INTEGER NOT NULL,
                modified INTEGER NOT NULL,
                added_at INTEGER NOT NULL,
                tags TEXT NOT NULL,
                starred INTEGER NOT NULL DEFAULT 0,
                rating INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (account_id, path)
            )
            """.trimIndent(),
        )
        driver.exec(
            """
            CREATE TABLE IF NOT EXISTS folder_playlist (
                account_id TEXT NOT NULL,
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                paths TEXT NOT NULL,
                updated_at INTEGER NOT NULL,
                PRIMARY KEY (account_id, id)
            )
            """.trimIndent(),
        )
    }

    private fun createScreenCache(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE screen_cache (
                key TEXT PRIMARY KEY NOT NULL,
                value TEXT NOT NULL,
                saved_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    private fun createYtHistory(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE yt_play_history (
                video_id TEXT PRIMARY KEY NOT NULL,
                watch_time INTEGER NOT NULL,
                tracked_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        driver.exec("CREATE INDEX yt_play_history_watch_time ON yt_play_history(watch_time)")
        driver.exec("CREATE INDEX yt_play_history_tracked_at ON yt_play_history(tracked_at)")
    }

    private fun createYtMetadata(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE yt_video_metadata (
                video_id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                artist TEXT,
                thumbnail_url TEXT,
                duration TEXT,
                duration_ms INTEGER,
                last_updated INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        driver.exec("CREATE INDEX yt_video_metadata_last_updated ON yt_video_metadata(last_updated)")
    }

    private fun createPlayAgain(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE play_again (
                queue_id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                thumbnail_url TEXT,
                queue_index INTEGER NOT NULL,
                queue_size INTEGER NOT NULL,
                position_ms INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                items TEXT NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        driver.exec("CREATE INDEX play_again_updated_at ON play_again(updated_at)")
    }

    private fun addPlayAgainStrip(driver: SqlDriver) {
        driver.exec("ALTER TABLE play_again ADD COLUMN subtitle TEXT")
        driver.exec("ALTER TABLE play_again ADD COLUMN strip_start INTEGER NOT NULL DEFAULT 0")
        driver.exec("ALTER TABLE play_again ADD COLUMN strip_thumbs TEXT NOT NULL DEFAULT ''")
    }

    private fun createListenLog(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE listen_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                at INTEGER NOT NULL,
                listened_ms INTEGER NOT NULL,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT,
                album TEXT,
                art TEXT,
                item TEXT
            )
            """.trimIndent(),
        )
        driver.exec("CREATE INDEX listen_log_at ON listen_log(at)")
    }

    /** Rows copied from a linked device carry its id and name; [listen_log] keeps the row id it had there. */
    private fun addDevices(driver: SqlDriver) {
        driver.exec("ALTER TABLE listen_log ADD COLUMN device_id TEXT")
        driver.exec("ALTER TABLE listen_log ADD COLUMN device_name TEXT")
        driver.exec("ALTER TABLE listen_log ADD COLUMN remote_id INTEGER")
        driver.exec("CREATE UNIQUE INDEX listen_log_remote ON listen_log(device_id, remote_id)")
        driver.exec("ALTER TABLE play_again ADD COLUMN device_id TEXT")
        driver.exec("ALTER TABLE play_again ADD COLUMN device_name TEXT")
    }

    private fun addPlayAgainSource(driver: SqlDriver) {
        driver.exec("ALTER TABLE play_again ADD COLUMN source_token TEXT")
    }

    private fun createImportedWatchTime(driver: SqlDriver) {
        driver.exec(
            """
            CREATE TABLE IF NOT EXISTS imported_watch_time (
                history TEXT NOT NULL,
                id TEXT NOT NULL,
                watch_time INTEGER NOT NULL,
                PRIMARY KEY (history, id)
            )
            """.trimIndent(),
        )
    }

    private fun addPlayAgainLabel(driver: SqlDriver) {
        driver.exec("ALTER TABLE play_again ADD COLUMN label TEXT")
        driver.exec("ALTER TABLE play_again ADD COLUMN sources TEXT")
    }
}

private fun SqlDriver.exec(sql: String) {
    execute(null, sql, 0)
}
