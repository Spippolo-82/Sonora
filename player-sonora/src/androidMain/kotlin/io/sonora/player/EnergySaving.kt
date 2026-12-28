@file:androidx.annotation.OptIn(UnstableApi::class)

package io.sonora.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import io.sonora.player.ChipTrackSelector.Processor

/**
 * Hands the songs to the audio chip while the user keeps the energy saver on, the screen is off and they play at
 * their own speed, which the chip cannot change. Main thread only, as the player.
 */
internal class EnergySaving(
    private val context: Context,
    private val selector: ChipTrackSelector,
    private val player: ExoPlayer,
    private val feature: SilenceEdges,
    private val log: ((String) -> Unit)?,
) {
    private var on: Boolean? = null
    private var ownSpeed = true
    private var screenOff = !(context.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            screenOff = intent.action == Intent.ACTION_SCREEN_OFF
            apply(now = false)
        }
    }

    init {
        context.registerReceiver(
            screen,
            IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON) },
        )
        player.addAudioOffloadListener(object : ExoPlayer.AudioOffloadListener {
            override fun onSleepingForOffloadChanged(isSleepingForOffload: Boolean) = report()
        })
        player.addListener(object : Player.Listener {
            override fun onIsLoadingChanged(isLoading: Boolean) = report()
        })
    }

    fun set(on: Boolean) {
        if (this.on == on) return
        this.on = on
        log?.invoke(if (on) "energy saver: on" else "energy saver: off")
        apply(now = !on)
    }

    fun setSpeed(own: Boolean) {
        if (ownSpeed == own) return
        ownSpeed = own
        apply(now = !own)
    }

    /** Nothing is heard right now, so the song at hand may change decoder too. */
    fun resuming() = apply(now = true)

    private fun apply(now: Boolean) = selector.use(
        when {
            on != true -> Processor.SaverOff
            !ownSpeed -> Processor.Speed
            !screenOff -> Processor.ScreenOn
            else -> null
        },
        now,
    )

    /** While a song's data still comes in from the network, the processor stays awake to take it. */
    private fun report() {
        feature.chipPlaying.value = player.isSleepingForOffload && !player.isLoading
    }

    fun release() {
        context.unregisterReceiver(screen)
        feature.chipPlaying.value = false
    }
}
