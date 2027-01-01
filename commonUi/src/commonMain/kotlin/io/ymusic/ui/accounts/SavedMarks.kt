package io.ymusic.ui.accounts

import io.sonora.core.marks.SourceMarks
import io.sonora.core.spi.server.ServerAccount
import io.sonora.core.spi.server.ServerKind
import io.sonora.core.spi.server.ServerSource
import io.ymusic.ui.AppGraph
import io.ymusic.ui.playhistory.ItemMark
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import projectcommon.json.stringOrNull

/** The heart and stars kept under [key] ([SourceMarks.keyOf]); [file] tells a device song's file by what it holds. */
data class SavedMark(val key: String, val mark: ItemMark, val file: String? = null)

internal fun List<SavedMark>.toJson(): JsonArray = buildJsonArray {
    forEach { saved ->
        addJsonObject {
            put("key", saved.key)
            if (saved.mark.liked) put("liked", true)
            if (saved.mark.rating > 0) put("rating", saved.mark.rating)
            if (saved.mark.likeWaiting) put("likeWaiting", true)
            if (saved.mark.ratingWaiting) put("ratingWaiting", true)
            saved.file?.let { put("file", it) }
        }
    }
}

internal fun savedMarkOf(o: JsonObject): SavedMark? {
    fun flag(name: String) = (o[name] as? JsonPrimitive)?.booleanOrNull == true
    val rating = (o["rating"] as? JsonPrimitive)?.intOrNull?.coerceIn(0, 5) ?: 0
    return SavedMark(
        o.stringOrNull("key") ?: return null,
        ItemMark(flag("liked"), rating, flag("likeWaiting"), flag("ratingWaiting")),
        o.stringOrNull("file"),
    )
}

/** Every heart and star kept here. */
internal suspend fun savedMarks(graph: AppGraph): List<SavedMark> {
    val files = graph.fileMarks?.codes().orEmpty()
    return graph.marks.all().filterValues { it.liked || it.rating > 0 }.map { (key, mark) -> SavedMark(key, mark, files[key]) }
}

/**
 * Adds [marks] from another device to those here, which stay as they are. [sent] are the servers as that device names
 * them: a mark of one goes to the same server here, one of a server not here is left out.
 */
internal suspend fun importMarks(graph: AppGraph, marks: List<SavedMark>, sent: List<ServerAccount>) {
    if (marks.isEmpty()) return
    val here = graph.servers.storedAccounts()
    val servers = sent.filter { it.id.isNotEmpty() }.associate { from ->
        from.id to here.firstOrNull { it.kind == from.kind && it.baseUrl == from.baseUrl && it.username == from.username }
    }
    val files = HashMap<String, String>()
    val adopted = marks.mapNotNull { saved ->
        val uri = SourceMarks.uriOf(saved.key) ?: return@mapNotNull null
        if (uri.sourceType == ServerSource.SOURCE_TYPE) {
            val server = servers[uri.instanceId] ?: here.firstOrNull { it.id == uri.instanceId } ?: return@mapNotNull null
            val key = SourceMarks.keyOf(uri.copy(instanceId = ServerSource.instanceId(server)))
            // A folder's hearts live in this device's index of it, so the folder here has yet to hear of them.
            val mark = if (server.kind != ServerKind.WebDav) saved.mark else saved.mark.copy(likeWaiting = saved.mark.liked, ratingWaiting = saved.mark.rating > 0)
            key to mark
        } else {
            saved.file?.let { files[saved.key] = it }
            saved.key to saved.mark
        }
    }
    graph.marks.adopt(adopted.toMap())
    graph.fileMarks?.adopt(files)
}
