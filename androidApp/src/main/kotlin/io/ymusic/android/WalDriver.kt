package io.ymusic.android

import android.content.Context
import android.database.SQLException
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlSchema
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import kmpcommon.log.Logger

/**
 * An app database in WAL with `synchronous=NORMAL`: a commit appends without a sync,
 * so a power cut may lose the last writes, never the file.
 */
internal fun walDriver(schema: SqlSchema<QueryResult.Value<Unit>>, context: Context, name: String, logger: Logger): SqlDriver =
    AndroidSqliteDriver(
        schema = schema,
        context = context,
        name = name,
        callback = object : AndroidSqliteDriver.Callback(schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                db.enableWriteAheadLogging()
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                try {
                    db.execSQL("PRAGMA synchronous=NORMAL")
                } catch (e: SQLException) {
                    logger.fork("database").log(Logger.Level.WARN, "$name keeps its default sync mode", e)
                }
            }
        },
    )
