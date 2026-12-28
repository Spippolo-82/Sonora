#ifndef SONORA_AUDIO_FX_F32_H
#define SONORA_AUDIO_FX_F32_H

#include "audio_fx.h"

#ifdef __cplusplus
extern "C" {
#endif

/* The ten bands and the bass shelf in double precision: in single, the low ones add noise around -60 dB at 96 kHz,
 * above what 24-bit songs hold. Rebuilt when the settings they were made for change. */
typedef struct {
    int rate;
    float bands[AFX_BANDS];
    float bass_db;
    double coef[AFX_BANDS + 1][5];
    double z[AFX_BANDS + 1][2][2];
} AfxWide;

/* audio_fx_color and audio_fx_stretch on float samples in -1..1, over the same handle and settings.
 * The volume is left out: here it belongs to the player. */
void audio_fx_color_f32(AudioFx *fx, float *pcm, int frames, int ch);
int audio_fx_stretch_f32(AudioFx *fx, const float *in, int in_frames, float *out, int out_cap, int ch);

#ifdef __cplusplus
}
#endif

#endif
