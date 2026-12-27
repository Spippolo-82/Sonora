package io.ymusic.ui

/** What a part of the app's own storage holds, as Settings › Storage groups it. */
enum class StorageCategory {
    PlayerCache,
    StreamCache,
    Images,
    WebCache,
    Library,
    History,
    Downloads,
    Logs,
    AppParts,
    Updates,
    Other,
}

class StorageUsage(val category: StorageCategory, val bytes: Long, val files: Int)
