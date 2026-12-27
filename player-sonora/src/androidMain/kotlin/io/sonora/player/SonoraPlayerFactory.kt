package io.sonora.player

import io.ymusic.player.LocalPlayer
import io.ymusic.player.LocalPlayerContext
import kmpcommon.log.Logger

/**
 * Sonora's own engine for device and server songs, beside the one `createLocalPlayer` builds. [silences] feeds its
 * smart fades, [parametricEq] its parametric equalizer, [streams] keeps the server songs it plays; [logger] gets how its streams start.
 */
fun createSonoraLocalPlayer(context: LocalPlayerContext, silences: SilenceEdges?, parametricEq: ParametricEqControl? = null, streams: StreamCache? = null, logger: Logger? = null): LocalPlayer =
    SonoraLocalPlayer(context.androidContext.applicationContext, context.videoContainer, silences, parametricEq, streams, logger?.fork("engine-start")?.let(::StartLog))
