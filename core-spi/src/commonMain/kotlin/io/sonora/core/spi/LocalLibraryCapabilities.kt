package io.sonora.core.spi

import io.sonora.core.model.MediaEntityType
import io.sonora.core.model.MediaUri
import kotlin.reflect.KClass

/** The device library's one instance: its [MediaUri]s are `sonora://local/default/<entityType>/<entityId>`. */
object LocalSource {
    const val SOURCE_TYPE = "local"
    const val INSTANCE_ID = "default"

    /** The source type of a song known by its file or stream address, as playback and the play history name it. */
    const val FILE_TYPE = "device"

    /** The address [address] plays from as a [MediaUri]; null for an empty one, which no [MediaUri] can carry. */
    fun fileUri(address: String): MediaUri? =
        address.takeIf { it.isNotEmpty() }?.let { MediaUri(FILE_TYPE, INSTANCE_ID, MediaEntityType.Track, it) }

    /** What the heart and stars of the device's album or artist called [name] are kept under, however it is capitalized. */
    fun markUri(type: MediaEntityType, name: String?): MediaUri? =
        name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { MediaUri(SOURCE_TYPE, INSTANCE_ID, type, it) }

    fun trackUri(itemId: Long): MediaUri = MediaUri(SOURCE_TYPE, INSTANCE_ID, MediaEntityType.Track, itemId.toString())
}

/** How a library scan ended. */
sealed interface LibraryScanResult {
    data class Done(val scanned: Int, val added: Int, val updated: Int, val removed: Int, val failed: Int) : LibraryScanResult

    /** A rescan of every library root found none to rescan. */
    data object NoFolders : LibraryScanResult

    /** The metadata extractor (ffmpeg) is missing from this install. */
    data object ExtractorMissing : LibraryScanResult
}

interface LibraryScanCapability : SourceCapability {
    /** Re-scans [folderUri] and its children in place, or every library root when null. */
    suspend fun rescan(folderUri: String?, onProgress: (scanned: Int) -> Unit): LibraryScanResult?
}

interface FileDeletionCapability : SourceCapability {
    /** Deletes the track's file from storage; its library row is the caller's. Throws on failure. */
    suspend fun deleteFromDisk(track: MediaUri)
}

/** Hands a source's own store to screens not yet moved onto the canonical capabilities. */
interface BackingStoreCapability : SourceCapability {
    fun <T : Any> backingStore(type: KClass<T>): T?
}

fun <T : Any> SourceRegistry.backingStore(type: KClass<T>): T? =
    activeSources.value.firstNotNullOfOrNull { it.capability<BackingStoreCapability>()?.backingStore(type) }
