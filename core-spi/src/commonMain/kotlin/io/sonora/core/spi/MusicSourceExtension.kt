package io.sonora.core.spi

/**
 * One configured instance of a music source (a Navidrome account, the device library, YouTube).
 * [id] is the instance id its [io.sonora.core.model.MediaUri]s carry, [sourceType] their source type.
 */
interface MusicSourceExtension {
    val id: String
    val sourceType: String

    /** The user-given or server-reported name of this instance, never a UI label. */
    val displayName: String
    val capabilities: Set<SourceCapability>
}

inline fun <reified T : SourceCapability> MusicSourceExtension.capability(): T? = capabilities.firstNotNullOfOrNull { it as? T }

inline fun <reified T : SourceCapability> MusicSourceExtension.has(): Boolean = capabilities.any { it is T }
