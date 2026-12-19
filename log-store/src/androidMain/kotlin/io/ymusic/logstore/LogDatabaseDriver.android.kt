package io.ymusic.logstore

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import io.ymusic.logstore.db.LogDatabase

/** The Android driver for [LogStore], schema created or migrated as needed. */
fun androidLogDatabaseDriver(context: Context, name: String = "logs.db"): SqlDriver =
    AndroidSqliteDriver(
        schema = LogDatabase.Schema,
        context = context,
        name = name,
        callback = object : AndroidSqliteDriver.Callback(LogDatabase.Schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                db.enableWriteAheadLogging()
            }

            // A commit without a sync: a power cut may lose the last lines, never the file.
            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                db.execSQL("PRAGMA synchronous=NORMAL")
            }
        },
    )
