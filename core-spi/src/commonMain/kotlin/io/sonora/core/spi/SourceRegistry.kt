package io.sonora.core.spi

import io.sonora.core.model.MediaUri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SourceRegistry {
    private val sources = MutableStateFlow<List<MusicSourceExtension>>(emptyList())

    val activeSources: StateFlow<List<MusicSourceExtension>> = sources.asStateFlow()

    /** Adds [source], replacing the instance with the same source type and id in its place. */
    fun register(source: MusicSourceExtension) = sources.update { list ->
        val at = list.indexOfFirst { it.sourceType == source.sourceType && it.id == source.id }
        if (at < 0) list + source else list.toMutableList().also { it[at] = source }
    }

    fun unregister(sourceType: String, id: String) =
        sources.update { list -> list.filterNot { it.sourceType == sourceType && it.id == id } }

    /** Instance ids are unique only within a source type: `local` and `youtube` both have `default`. */
    operator fun get(sourceType: String, id: String): MusicSourceExtension? =
        sources.value.firstOrNull { it.sourceType == sourceType && it.id == id }

    /** The source [uri] belongs to; a song known by its file is the device library's. */
    fun sourceFor(uri: MediaUri): MusicSourceExtension? =
        get(if (uri.sourceType == LocalSource.FILE_TYPE) LocalSource.SOURCE_TYPE else uri.sourceType, uri.instanceId)

    /** The capability [T] of the source [uri] belongs to, null when that source does not offer it. */
    inline fun <reified T : SourceCapability> offer(uri: MediaUri): T? = sourceFor(uri)?.capability<T>()

    inline fun <reified T : SourceCapability> sourcesWith(): List<MusicSourceExtension> = activeSources.value.filter { it.has<T>() }
}
