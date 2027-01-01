package io.ymusic.ui.playhistory

import app.cash.sqldelight.TransacterImpl
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import io.ymusic.dynamicengine.yt.YtFeedItem
import io.ymusic.dynamicengine.yt.YtThumb
import io.ymusic.mediastore.model.MediaStoreItem
import io.ymusic.ui.files.FolderIndex
import io.ymusic.ui.youtubeThumbUrl
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** A watch-history row to merge: [id] is a playlist code or a video id, [trackedAt] its last play (epoch millis). */
data class WatchRecord(val id: String, val watchTimeMs: Long, val trackedAt: Long)

/** How a ranked video shows in the YouTube chart. */
data class VideoCard(val videoId: String, val title: String, val artist: String?, val duration: String?, val durationMs: Long?)

/**
 * Watch-time ranking for Library Recent play / Top tracks and Discover Top tracks.
 *
 * Local rows are keyed by [MediaStoreItem.playlistCode] so a move/rescan that keeps the file still
 * ranks. YouTube watch time is keyed by video id; display fields live in yt_video_metadata and are
 * filled only from a YouTube play (a tagged local file can rank without a card until then).
 */
class PlayHistoryStore(
    private val driver: SqlDriver,
    private val retain: Int = DEFAULT_RETAIN,
    private val metadataQuota: Int = METADATA_QUOTA,
) {
    private val io = playHistoryDispatcher()

    /** "Play again" saved queues — same database file. */
    val playAgain = PlayAgainStore(driver)

    /** The database and its one thread, for the playlists feature's mixed playlists — same database file. */
    val sharedDriver: SqlDriver get() = driver
    val sharedDispatcher: CoroutineDispatcher get() = io

    /** Every listen with its time, for the listening overview — same database file. */
    val listens = ListenLog(driver)

    /** Hearts and stars kept on this device — same database file. */
    val marks = ItemMarks(driver)

    /** Which files the device songs among [marks] are — same database file. */
    val markFiles = MarkFiles(driver)

    /** The songs of the user's network folders — same database file. */
    val folderIndex = FolderIndex(driver)

    /** The last content of a screen's shelves — same database file. */
    val screenCache = ScreenCache(driver)

    private var historyCleaned = false
    private var metadataSaves = 0

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val changes: Flow<Unit> = _changes.asSharedFlow()

    suspend fun trackLocal(code: String, watchTimeMs: Long) {
        require(watchTimeMs >= 0)
        if (watchTimeMs == 0L || code.isEmpty()) return
        withContext(io) {
            cleanupHistoryIfNeeded()
            upsertWatchTime("local_play_history", "code", code, watchTimeMs)
        }
        _changes.tryEmit(Unit)
    }

    suspend fun trackYoutube(videoId: String, watchTimeMs: Long) {
        require(watchTimeMs >= 0)
        if (watchTimeMs == 0L || videoId.isEmpty()) return
        withContext(io) {
            cleanupHistoryIfNeeded()
            upsertWatchTime("yt_play_history", "video_id", videoId, watchTimeMs)
        }
        _changes.tryEmit(Unit)
    }

    /** Snapshot for the Discover chart. Live streams are skipped; a thin card only inserts if missing. */
    suspend fun saveYoutubeMetadata(
        videoId: String,
        title: String,
        artist: String? = null,
        thumbnailUrl: String? = null,
        duration: String? = null,
        durationMs: Long? = null,
        live: Boolean = false,
    ) {
        if (live || videoId.isEmpty() || title.isEmpty()) return
        withContext(io) {
            val ts = now()
            val replace = durationMs != null && durationMs > 0
            if (replace) {
                // INSERT OR IGNORE + UPDATE, not an upsert: ON CONFLICT … DO UPDATE needs SQLite 3.24 (Android 11+).
                driver.execute(
                    null,
                    """
                    INSERT OR IGNORE INTO yt_video_metadata(
                        video_id, title, artist, thumbnail_url, duration, duration_ms, last_updated
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """.trimIndent(),
                    7,
                ) {
                    bindString(0, videoId)
                    bindString(1, title)
                    bindString(2, artist)
                    bindString(3, thumbnailUrl)
                    bindString(4, duration)
                    bindLong(5, durationMs)
                    bindLong(6, ts)
                }
                driver.execute(
                    null,
                    """
                    UPDATE yt_video_metadata SET
                        title = ?, artist = ?, thumbnail_url = ?, duration = ?, duration_ms = ?, last_updated = ?
                    WHERE video_id = ?
                    """.trimIndent(),
                    7,
                ) {
                    bindString(0, title)
                    bindString(1, artist)
                    bindString(2, thumbnailUrl)
                    bindString(3, duration)
                    bindLong(4, durationMs)
                    bindLong(5, ts)
                    bindString(6, videoId)
                }
            } else {
                val updated = driver.execute(
                    null,
                    "UPDATE yt_video_metadata SET last_updated = ? WHERE video_id = ?",
                    2,
                ) {
                    bindLong(0, ts)
                    bindString(1, videoId)
                }.value
                if (updated == 0L) {
                    driver.execute(
                        null,
                        """
                        INSERT INTO yt_video_metadata(
                            video_id, title, artist, thumbnail_url, duration, duration_ms, last_updated
                        ) VALUES (?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent(),
                        7,
                    ) {
                        bindString(0, videoId)
                        bindString(1, title)
                        bindString(2, artist)
                        bindString(3, thumbnailUrl)
                        bindString(4, duration)
                        bindLong(5, durationMs)
                        bindLong(6, ts)
                    }
                }
            }
            metadataSaves++
            if (metadataSaves == 1 || metadataSaves % METADATA_CLEANUP_EVERY == 0) {
                cleanupMetadata()
            }
        }
        _changes.tryEmit(Unit)
    }

    /**
     * Adds another app's watch time to this one's; the later play of the two stands. What a song already brought is on
     * record (imported_watch_time), so merging again adds only what that app has counted since. [cards] only fill in
     * videos without one.
     */
    suspend fun merge(local: List<WatchRecord>, youtube: List<WatchRecord>, cards: List<VideoCard>) {
        withContext(io) {
            object : TransacterImpl(driver) {}.transaction {
                combined(local).forEach { mergeWatchTime("local_play_history", "code", it) }
                combined(youtube).forEach { mergeWatchTime("yt_play_history", "video_id", it) }
                val playedAt = youtube.associate { it.id to it.trackedAt }
                cards.forEach { insertCard(it, playedAt[it.videoId] ?: 0L) }
                cleanupTable("local_play_history", "code", "tracked_at", retain)
                cleanupTable("yt_play_history", "video_id", "tracked_at", retain)
            }
        }
        _changes.tryEmit(Unit)
    }

    suspend fun localTopChart(limit: Int = retain): List<String> = withContext(io) {
        queryIds(
            "SELECT code FROM local_play_history ORDER BY watch_time DESC, tracked_at DESC LIMIT ?",
            limit,
        )
    }

    suspend fun localRecent(limit: Int = retain): List<String> = withContext(io) {
        queryIds(
            "SELECT code FROM local_play_history ORDER BY tracked_at DESC LIMIT ?",
            limit,
        )
    }

    /** Every local song's listening time and last play, by [MediaStoreItem.playlistCode]. */
    suspend fun localStats(): Map<String, LocalPlayStat> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT code, watch_time, tracked_at FROM local_play_history",
            { cursor ->
                val out = HashMap<String, LocalPlayStat>()
                while (cursor.next().value) out[cursor.getString(0)!!] = LocalPlayStat(cursor.getLong(1) ?: 0L, cursor.getLong(2) ?: 0L)
                QueryResult.Value(out)
            },
            0,
        ).value
    }

    /** Songs listened to the most that have not played for [idleDays] days. */
    suspend fun localRediscover(idleDays: Int = 30, limit: Int = 100): List<String> = withContext(io) {
        driver.executeQuery(
            null,
            "SELECT code FROM local_play_history WHERE tracked_at < ? ORDER BY watch_time DESC LIMIT ?",
            { cursor ->
                val out = mutableListOf<String>()
                while (cursor.next().value) out += cursor.getString(0)!!
                QueryResult.Value(out)
            },
            2,
        ) {
            bindLong(0, now() - idleDays * 86_400_000L)
            bindLong(1, limit.toLong())
        }.value
    }

    suspend fun deleteLocal(code: String) {
        if (code.isEmpty()) return
        withContext(io) {
            driver.execute(null, "DELETE FROM local_play_history WHERE code = ?", 1) {
                bindString(0, code)
            }
        }
        _changes.tryEmit(Unit)
    }

    suspend fun deleteYoutube(videoId: String) {
        if (videoId.isEmpty()) return
        withContext(io) {
            driver.execute(null, "DELETE FROM yt_play_history WHERE video_id = ?", 1) {
                bindString(0, videoId)
            }
        }
        _changes.tryEmit(Unit)
    }

    suspend fun youtubeTopChart(limit: Int = retain): List<YtFeedItem> = withContext(io) {
        val ids = queryIds(
            "SELECT video_id FROM yt_play_history ORDER BY watch_time DESC, tracked_at DESC LIMIT ?",
            limit,
        )
        val byId = cardsOf(ids)
        ids.mapNotNull { byId[it] }
    }

    /** The videos kept under [ids], by id; the ones without a card are left out. */
    suspend fun videoCards(ids: List<String>): Map<String, YtFeedItem> = withContext(io) {
        ids.chunked(MAX_QUERY_IDS).fold(emptyMap()) { found, some -> found + cardsOf(some) }
    }

    /** Keeps [cards] for videos that have none. */
    suspend fun keepCards(cards: List<VideoCard>) = withContext(io) { cards.forEach { insertCard(it, now()) } }

    private fun cardsOf(ids: List<String>): Map<String, YtFeedItem> {
        if (ids.isEmpty()) return emptyMap()
        val placeholders = ids.joinToString(",") { "?" }
        return driver.executeQuery(
            null,
            """
            SELECT video_id, title, artist, thumbnail_url, duration, duration_ms
            FROM yt_video_metadata
            WHERE video_id IN ($placeholders)
            """.trimIndent(),
            { cursor ->
                val map = mutableMapOf<String, YtFeedItem>()
                while (cursor.next().value) {
                    val videoId = cursor.getString(0)!!
                    val thumb = cursor.getString(3)
                    map[videoId] = YtFeedItem(
                        kind = YtFeedItem.KIND_VIDEO,
                        id = videoId,
                        title = cursor.getString(1)!!,
                        subtitleLine1 = cursor.getString(2),
                        channelTitle = cursor.getString(2),
                        thumbs = listOf(YtThumb(thumb ?: youtubeThumbUrl(videoId))),
                        duration = cursor.getString(4),
                        durationMs = cursor.getLong(5),
                    )
                }
                QueryResult.Value(map)
            },
            ids.size,
        ) {
            ids.forEachIndexed { i, id -> bindString(i, id) }
        }.value
    }

    @OptIn(ExperimentalTime::class)
    private fun now(): Long = Clock.System.now().toEpochMilliseconds()

    private fun upsertWatchTime(table: String, idColumn: String, id: String, watchTimeMs: Long) {
        val ts = now()
        // INSERT OR IGNORE + UPDATE, not an upsert: ON CONFLICT … DO UPDATE needs SQLite 3.24 (Android 11+).
        driver.execute(null, "INSERT OR IGNORE INTO $table($idColumn, watch_time, tracked_at) VALUES (?, 0, ?)", 2) {
            bindString(0, id)
            bindLong(1, ts)
        }
        driver.execute(
            null,
            "UPDATE $table SET watch_time = watch_time + ?, tracked_at = ? WHERE $idColumn = ?",
            3,
        ) {
            bindLong(0, watchTimeMs)
            bindLong(1, ts)
            bindString(2, id)
        }
    }

    /** One record per id, the most watched [retain] of them. */
    private fun combined(records: List<WatchRecord>): List<WatchRecord> = records.groupBy { it.id }
        .map { (id, same) -> WatchRecord(id, same.sumOf { it.watchTimeMs }, same.maxOf { it.trackedAt }) }
        .sortedByDescending { it.watchTimeMs }
        .take(retain)

    private fun mergeWatchTime(table: String, idColumn: String, record: WatchRecord) {
        val added = record.watchTimeMs - importedWatchTime(table, record.id)
        if (added <= 0) return
        driver.execute(null, "INSERT OR IGNORE INTO $table($idColumn, watch_time, tracked_at) VALUES (?, 0, 0)", 1) {
            bindString(0, record.id)
        }
        driver.execute(
            null,
            "UPDATE $table SET watch_time = watch_time + ?, tracked_at = MAX(tracked_at, ?) WHERE $idColumn = ?",
            3,
        ) {
            bindLong(0, added)
            bindLong(1, record.trackedAt)
            bindString(2, record.id)
        }
        driver.execute(null, "INSERT OR REPLACE INTO imported_watch_time(history, id, watch_time) VALUES (?, ?, ?)", 3) {
            bindString(0, table)
            bindString(1, record.id)
            bindLong(2, record.watchTimeMs)
        }
    }

    private fun importedWatchTime(table: String, id: String): Long = driver.executeQuery(
        null,
        "SELECT watch_time FROM imported_watch_time WHERE history = ? AND id = ?",
        { cursor -> QueryResult.Value(if (cursor.next().value) cursor.getLong(0)!! else 0L) },
        2,
    ) {
        bindString(0, table)
        bindString(1, id)
    }.value

    private fun insertCard(card: VideoCard, updatedAt: Long) {
        driver.execute(
            null,
            """
            INSERT OR IGNORE INTO yt_video_metadata(
                video_id, title, artist, thumbnail_url, duration, duration_ms, last_updated
            ) VALUES (?, ?, ?, NULL, ?, ?, ?)
            """.trimIndent(),
            6,
        ) {
            bindString(0, card.videoId)
            bindString(1, card.title)
            bindString(2, card.artist)
            bindString(3, card.duration)
            bindLong(4, card.durationMs)
            bindLong(5, updatedAt)
        }
    }

    private fun queryIds(sql: String, limit: Int): List<String> =
        driver.executeQuery(
            null,
            sql,
            { cursor ->
                val out = mutableListOf<String>()
                while (cursor.next().value) {
                    out += cursor.getString(0)!!
                }
                QueryResult.Value(out)
            },
            1,
        ) { bindLong(0, limit.toLong()) }.value

    private fun cleanupHistoryIfNeeded() {
        if (historyCleaned) return
        historyCleaned = true
        cleanupTable("local_play_history", "code", "tracked_at", retain)
        cleanupTable("yt_play_history", "video_id", "tracked_at", retain)
    }

    /** Drops the rows past [keep], never an imported one: it is older than all played here, so it would go first. */
    private fun cleanupTable(table: String, idColumn: String, orderColumn: String, keep: Int) {
        driver.execute(
            null,
            """
            DELETE FROM $table
            WHERE $idColumn IN (
                SELECT $idColumn FROM $table ORDER BY $orderColumn DESC LIMIT 999 OFFSET ?
            ) AND $idColumn NOT IN (SELECT id FROM imported_watch_time WHERE history = ?)
            """.trimIndent(),
            2,
        ) {
            bindLong(0, keep.toLong())
            bindString(1, table)
        }
    }

    /** Drops the cards past [metadataQuota], never one of a ranked video or one with stars: their lists can't show a video without its card. */
    private fun cleanupMetadata() {
        driver.execute(
            null,
            """
            DELETE FROM yt_video_metadata
            WHERE video_id IN (
                SELECT video_id FROM yt_video_metadata ORDER BY last_updated DESC LIMIT 999 OFFSET ?
            ) AND video_id NOT IN (SELECT video_id FROM yt_play_history)
            AND 'yt:' || video_id NOT IN (SELECT key FROM item_marks WHERE rating > 0)
            """.trimIndent(),
            1,
        ) { bindLong(0, metadataQuota.toLong()) }
    }

    companion object {
        const val DEFAULT_RETAIN = 200
        const val METADATA_QUOTA = 100
        private const val METADATA_CLEANUP_EVERY = 10

        /** SQLite's oldest limit on the values of one query. */
        private const val MAX_QUERY_IDS = 900
    }
}

/** One local song's total listening time and when it last played (epoch millis). */
class LocalPlayStat(val watchTimeMs: Long, val lastPlayedAt: Long)

/** [codes] order (chart / recency) mapped onto the current library; missing files drop out. */
fun mediaItemsByPlayHistoryCodes(
    library: List<MediaStoreItem>,
    codes: List<String>,
): List<MediaStoreItem> {
    val map = library.associateBy { it.playlistCode }
    return codes.mapNotNull { map[it] }
}
