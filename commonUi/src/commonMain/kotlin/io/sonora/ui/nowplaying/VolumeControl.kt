package io.sonora.ui.nowplaying

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.ymusic.player.Player
import io.ymusic.ui.DesignColors
import io.ymusic.ui.SliderA11y
import io.ymusic.ui.SlimSeekBar
import io.ymusic.ui.icons.Symbols
import io.ymusic.ui.resources.Res
import io.ymusic.ui.resources.sound_volume
import org.jetbrains.compose.resources.stringResource

/** The player's own volume: its icon and a slider. */
@Composable
internal fun VolumeControl(player: Player, modifier: Modifier = Modifier) {
    val config by player.config.collectAsStateWithLifecycle()
    val volume = config.volume
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when {
                volume <= 0f -> Symbols.AutoMirrored.Filled.VolumeOff
                volume < 0.5f -> Symbols.AutoMirrored.Filled.VolumeDown
                else -> Symbols.AutoMirrored.Filled.VolumeUp
            },
            null,
            Modifier.padding(horizontal = 4.dp).size(20.dp),
            tint = DesignColors.InkMuted,
        )
        SlimSeekBar(
            fraction = volume,
            enabled = true,
            onSeek = { player.volume = it },
            onScrub = { fraction -> if (fraction != null) player.volume = fraction },
            trackColor = DesignColors.OutlineSoft,
            modifier = Modifier.width(120.dp),
            barHeight = 24.dp,
            a11y = SliderA11y(null, stringResource(Res.string.sound_volume, (volume * 100).toInt()), VOLUME_KEY_STEP),
            expressive = true,
            expressiveTrack = 8.dp,
        )
    }
}

private const val VOLUME_KEY_STEP = 0.05f
