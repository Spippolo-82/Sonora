package io.sonora.mse

import java.nio.ByteBuffer

/**
 * The effects of an [io.ymusic.mse.AudioFxNative] handle on float PCM (`audio_fx_f32.inc`): its settings are set there.
 * The buffers are direct; the output is written from their start.
 */
object AudioFxFloat {
    @JvmStatic external fun stretch(
        handle: Long,
        inBuf: ByteBuffer,
        inPos: Int,
        inFrames: Int,
        outBuf: ByteBuffer,
        outCap: Int,
        ch: Int,
    ): Int

    @JvmStatic external fun color(handle: Long, buf: ByteBuffer, frames: Int, ch: Int)
}
