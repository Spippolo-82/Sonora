package io.sonora.player

import io.ymusic.player.LocalPlayer
import io.ymusic.player.LocalPlayerContext

/**
 * Sonora's own engine for device and server songs, beside the one `createLocalPlayer` builds. [silences] feeds its
 * smart fades, [parametricEq] its parametric equalizer.
 */
fun createSonoraLocalPlayer(context: LocalPlayerContext, silences: SilenceEdges?, parametricEq: ParametricEqControl? = null): LocalPlayer =
    SonoraLocalPlayer(context.androidContext.applicationContext, context.videoContainer, silences, parametricEq)
