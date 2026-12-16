package io.sonora.ui.nowplaying

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.sonora.core.design.ShowcaseFact
import io.sonora.core.spi.server.MusicServer
import io.ymusic.player.AudioStreamInfo
import io.ymusic.player.PlayableItem
import io.ymusic.ui.PlaybackCoordinator
import io.ymusic.ui.ShowcaseFactsPill
import io.ymusic.ui.label
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.audio_bit_depth
import io.ymusic.ui.resources.audio_spatial
import io.ymusic.ui.resources.connect_this_device
import org.jetbrains.compose.resources.stringResource

/** Year-free facts the player knows: the stream's codec, rate, depth and channels, and where the song plays from. */
@Composable
internal fun NowPlayingFacts(coordinator: PlaybackCoordinator, current: PlayableItem?) {
    val server by coordinator.autoDj.server.collectAsStateWithLifecycle()
    val stream by coordinator.player.audioStream.collectAsStateWithLifecycle()
    val facts = when (current) {
        null -> emptyList()
        is PlayableItem.YtMedia -> listOf(ShowcaseFact("YouTube"))
        is PlayableItem.LocalMedia -> streamFacts(stream, current.uri) +
            ShowcaseFact(sourceName(server, current) ?: stringResource(Res.string.connect_this_device))
        else -> emptyList()
    }
    ShowcaseFactsPill(facts, MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun streamFacts(stream: AudioStreamInfo?, uri: String): List<ShowcaseFact> {
    if (stream == null) return listOfNotNull(formatOf(uri)?.let(::ShowcaseFact))
    return listOfNotNull(
        (stream.codec ?: formatOf(uri))?.let(::ShowcaseFact),
        stream.sampleRateHz?.takeIf { it > 0 }?.let { ShowcaseFact("${kiloHertz(it)} kHz") },
        stream.bitDepth?.let { ShowcaseFact(stringResource(Res.string.audio_bit_depth, it)) },
        stream.channels?.let(::surround)?.let(::ShowcaseFact),
        if (stream.spatialized) ShowcaseFact(stringResource(Res.string.audio_spatial)) else null,
    )
}

private fun kiloHertz(hz: Int): String {
    val tenths = (hz + 50) / 100
    return if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
}

private fun surround(channels: Int): String? = when (channels) {
    6 -> "5.1"
    8 -> "7.1"
    10 -> "7.1.2"
    12 -> "7.1.4"
    else -> null
}

private fun sourceName(server: MusicServer?, item: PlayableItem.LocalMedia): String? =
    server?.takeIf { it.songIdOf(item.uri) != null }?.account?.let { it.name.ifBlank { it.kind.label } }

private fun formatOf(uri: String): String? =
    uri.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").uppercase().takeIf { it in AudioFormats }

private val AudioFormats = setOf("MP3", "FLAC", "M4A", "AAC", "OGG", "OPUS", "WAV", "ALAC", "AIFF", "WMA", "APE", "DSF")
