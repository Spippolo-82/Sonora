package io.sonora.core.playback

import io.sonora.core.model.CanonicalTrack
import io.sonora.core.model.Lyrics
import io.sonora.core.spi.LyricsProviderCapability
import io.sonora.core.spi.MusicSourceExtension
import io.sonora.core.spi.SourceCapability
import io.sonora.core.spi.SourceRegistry
import io.ymusic.ui.server.MusicServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The signed-in music server as a source, for what the features ask of it before it is a module of its own. */
private class MusicServerSource(private val server: MusicServer) : MusicSourceExtension, LyricsProviderCapability {
    override val id: String = server.account.instanceId()
    override val sourceType: String = server.account.kind.key
    override val displayName: String = server.account.name.ifEmpty { server.account.baseUrl }
    override val capabilities: Set<SourceCapability> = setOf(this)

    override suspend fun lyrics(track: CanonicalTrack): Lyrics? = server.lyrics(track.uri.entityId)?.let { Lyrics(it, server.account.kind.label) }
}

/** Keeps the signed-in server, and only it, registered in [sources]. */
internal fun registerServerSource(sources: SourceRegistry, server: StateFlow<MusicServer?>, scope: CoroutineScope) {
    scope.launch {
        var registered: String? = null
        server.collect { active ->
            registered?.let(sources::unregister)
            registered = active?.let { MusicServerSource(it) }?.also(sources::register)?.id
        }
    }
}
