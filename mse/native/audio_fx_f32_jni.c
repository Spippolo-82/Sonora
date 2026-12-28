#include "audio_fx_f32.h"

#include <jni.h>
#include <stdint.h>

JNIEXPORT jint JNICALL
Java_io_sonora_mse_AudioFxFloat_stretch(
    JNIEnv *env,
    jclass cls,
    jlong handle,
    jobject in_buf,
    jint in_pos,
    jint in_frames,
    jobject out_buf,
    jint out_cap,
    jint ch)
{
    uint8_t *in_base;
    float *out;
    (void)cls;
    if (!handle || !in_buf || !out_buf || in_frames < 0 || out_cap <= 0 || in_pos < 0)
        return 0;
    in_base = (uint8_t *)(*env)->GetDirectBufferAddress(env, in_buf);
    out = (float *)(*env)->GetDirectBufferAddress(env, out_buf);
    if (!in_base || !out)
        return 0;
    return audio_fx_stretch_f32(
        (AudioFx *)(intptr_t)handle, (const float *)(in_base + in_pos), in_frames, out, out_cap, ch);
}

JNIEXPORT void JNICALL
Java_io_sonora_mse_AudioFxFloat_color(JNIEnv *env, jclass cls, jlong handle, jobject buf, jint frames, jint ch)
{
    float *pcm;
    (void)cls;
    if (!handle || !buf || frames <= 0)
        return;
    pcm = (float *)(*env)->GetDirectBufferAddress(env, buf);
    if (pcm)
        audio_fx_color_f32((AudioFx *)(intptr_t)handle, pcm, frames, ch);
}
