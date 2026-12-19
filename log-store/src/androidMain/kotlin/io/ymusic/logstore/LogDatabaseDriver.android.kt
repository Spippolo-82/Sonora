package io.ymusic.logstore

import android.content.Context
import android.database.SQLException
import android.util.Log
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
                try {
                    db.execSQL("PRAGMA synchronous=NORMAL")
                } catch (e: SQLException) {
                    // The log cannot log its own trouble; the database works without the pragma.
                    Log.w("LogStore", "logs.db keeps its default sync mode", e)
                }
            }
        },
    )
