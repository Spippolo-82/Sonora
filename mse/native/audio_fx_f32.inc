/* Sonora: the effects of audio_fx.c on float samples. Included at the end of that file, whose helpers it uses;
 * inside, samples keep the s16 scale those are written for. */
#define AFX_F32_SCALE 32768.f

static void wide_set(double c[5], double b0, double b1, double b2, double a0, double a1, double a2)
{
    c[0] = b0 / a0;
    c[1] = b1 / a0;
    c[2] = b2 / a0;
    c[3] = a1 / a0;
    c[4] = a2 / a0;
}

/* The same responses as bq_peak and bq_lowshelf in rebuild(). The state is kept unless the rate changed. */
static void wide_rebuild(AudioFx *fx)
{
    AfxWide *w = &fx->wide;
    double fs = fx->rate > 0 ? fx->rate : 48000;
    int i;
    if (w->rate == fx->rate && w->bass_db == fx->bass_db && memcmp(w->bands, fx->bands, sizeof(w->bands)) == 0)
        return;
    if (w->rate != fx->rate)
        memset(w->z, 0, sizeof(w->z));
    w->rate = fx->rate;
    w->bass_db = fx->bass_db;
    memcpy(w->bands, fx->bands, sizeof(w->bands));
    for (i = 0; i <= AFX_BANDS; i++) {
        double db = i < AFX_BANDS ? fx->bands[i] : fx->bass_db;
        double hz = i < AFX_BANDS ? k_hz[i] : AFX_BASS_HZ;
        double a = pow(10.0, db / 40.0);
        double w0 = 2.0 * 3.14159265358979323846 * hz / fs;
        double c = cos(w0), s = sin(w0);
        if (fabs(db) < 0.05 || (i < AFX_BANDS && hz >= fs * 0.48)) {
            wide_set(w->coef[i], 1, 0, 0, 1, 0, 0);
        } else if (i < AFX_BANDS) {
            double alpha = s / (2.0 * 1.4);
            wide_set(w->coef[i], 1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a);
        } else {
            double sq = sqrt(2.0 * a) * s;
            wide_set(w->coef[i], a * ((a + 1) - (a - 1) * c + sq), 2 * a * ((a - 1) - (a + 1) * c),
                     a * ((a + 1) - (a - 1) * c - sq), (a + 1) + (a - 1) * c + sq,
                     -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - sq);
        }
    }
}

static double wide_tick(AfxWide *w, int ch, double x)
{
    int i;
    for (i = 0; i <= AFX_BANDS; i++) {
        const double *c = w->coef[i];
        double *z = w->z[i][ch];
        double y = c[0] * x + z[0];
        z[0] = c[1] * x - c[3] * y + z[1];
        z[1] = c[2] * x - c[4] * y;
        x = y;
    }
    return x;
}

void audio_fx_color_f32(AudioFx *fx, float *pcm, int frames, int ch)
{
    int i, c, nch, widen;
    if (!fx || !pcm || frames <= 0)
        return;
    nch = ch < 1 ? 1 : (ch > 2 ? 2 : ch);
    pthread_mutex_lock(&fx->mu);
    if (fx->color_on) {
        wide_rebuild(fx);
        widen = nch > 1 && fabsf(fx->width - 1.f) >= 0.02f;
        for (i = 0; i < frames; i++) {
            float l = (float)wide_tick(&fx->wide, 0, (double)pcm[i * nch] * AFX_F32_SCALE * fx->pre);
            float r = nch > 1 ? (float)wide_tick(&fx->wide, 1, (double)pcm[i * nch + 1] * AFX_F32_SCALE * fx->pre) : l;
            float peak, target;
            if (widen) {
                float mid = 0.5f * (l + r);
                float side = 0.5f * (l - r) * fx->width;
                l = mid + side;
                r = mid - side;
            }
            peak = fmaxf(fabsf(l), nch > 1 ? fabsf(r) : 0.f);
            target = peak > AFX_LIMIT ? AFX_LIMIT / peak : 1.f;
            if (target < fx->lim_gain)
                fx->lim_gain = target;
            else
                fx->lim_gain += (target - fx->lim_gain) * fx->lim_release;
            pcm[i * nch] = l * fx->lim_gain / AFX_F32_SCALE;
            if (nch > 1)
                pcm[i * nch + 1] = r * fx->lim_gain / AFX_F32_SCALE;
        }
        /* Denormals left by a song's silence would slow every later sample down. */
        for (i = 0; i <= AFX_BANDS; i++) {
            for (c = 0; c < 4; c++) {
                double *z = &fx->wide.z[i][c / 2][c % 2];
                if (fabs(*z) < 1e-18)
                    *z = 0;
            }
        }
    }
    for (i = 0; i < frames; i++) {
        float l = pcm[i * nch];
        float r = nch > 1 ? pcm[i * nch + 1] : l;
        fx->vis[fx->vis_w] = 0.5f * (l + r);
        fx->vis_w = (fx->vis_w + 1) & (AFX_VIS_CAP - 1);
        if (fx->vis_n < AFX_VIS_CAP)
            fx->vis_n++;
    }
    pthread_mutex_unlock(&fx->mu);
}

static int fifo_to_f32(float *src, int *src_n, float *out, int out_cap, int nch)
{
    int n = *src_n < out_cap ? *src_n : out_cap;
    int i;
    for (i = 0; i < n * nch; i++)
        out[i] = src[i] / AFX_F32_SCALE;
    consume(src, src_n, n, nch);
    return n;
}

static int stretch_f32_unlocked(AudioFx *fx, const float *in, int in_frames, float *out, int out_cap, int nch)
{
    float pitch = clampf(fx->pitch, 0.5f, 2.f);
    float tempo = fx->speed / pitch;
    int do_rate = fabsf(pitch - 1.f) >= 0.005f;
    int do_tempo = fabsf(tempo - 1.f) >= 0.005f;
    int path = !do_rate && !do_tempo ? 0 : !do_tempo ? 1 : !do_rate ? 2 : pitch > 1.f ? 3 : 4;
    int i, win, cand;
    if (path == 0 && fx->path != 0)
        stretch_to_plain(fx, nch);
    if (path == 0 && fx->in_n == 0) {
        int n = in_frames < out_cap ? in_frames : out_cap;
        if (in && n > 0)
            memcpy(out, in, (size_t)n * (size_t)nch * sizeof(float));
        return n;
    }
    if (in && in_frames > 0) {
        if (ensure_buf(&fx->inbuf, &fx->in_cap, fx->in_n + in_frames + 8, nch) != 0)
            return 0;
        for (i = 0; i < in_frames * nch; i++)
            fx->inbuf[fx->in_n * nch + i] = in[i] * AFX_F32_SCALE;
        fx->in_n += in_frames;
    }
    if (path == 0)
        return fifo_to_f32(fx->inbuf, &fx->in_n, out, out_cap, nch);
    if (path != fx->path) {
        ws_settle(fx, nch);
        fx->fir_cut = 0;
        memset(fx->fir_z, 0, sizeof(fx->fir_z));
        fx->path = path;
    }
    ws_params(fx, &win, &cand);
    if (path == 2 || path == 3) {
        if (ensure_buf(&fx->mid, &fx->mid_cap, fx->mid_n + win * 2, nch) != 0)
            return 0;
        wsola(fx, fx->inbuf, &fx->in_n, tempo, fx->mid, &fx->mid_n, fx->mid_cap, nch);
        if (path == 2)
            return fifo_to_f32(fx->mid, &fx->mid_n, out, out_cap, nch);
    }
    if (path == 4) {
        rate_xfer(fx, fx->inbuf, &fx->in_n, &fx->in_frac, &fx->mid, &fx->mid_n, &fx->mid_cap, pitch, nch, 1);
        if (ensure_buf(&fx->xf, &fx->xf_cap, fx->xf_n + win * 2, nch) != 0)
            return 0;
        wsola(fx, fx->mid, &fx->mid_n, tempo, fx->xf, &fx->xf_n, fx->xf_cap, nch);
        return fifo_to_f32(fx->xf, &fx->xf_n, out, out_cap, nch);
    }
    /* The transposer comes last: xf, which these two paths leave empty, takes its output. */
    if (path == 1)
        rate_xfer(fx, fx->inbuf, &fx->in_n, &fx->in_frac, &fx->xf, &fx->xf_n, &fx->xf_cap, pitch, nch, 1);
    else
        rate_xfer(fx, fx->mid, &fx->mid_n, &fx->mid_frac, &fx->xf, &fx->xf_n, &fx->xf_cap, pitch, nch, 1);
    return fifo_to_f32(fx->xf, &fx->xf_n, out, out_cap, nch);
}

int audio_fx_stretch_f32(AudioFx *fx, const float *in, int in_frames, float *out, int out_cap, int ch)
{
    int produced;
    if (!fx || !out || out_cap <= 0)
        return 0;
    pthread_mutex_lock(&fx->mu);
    produced = stretch_f32_unlocked(fx, in, in_frames, out, out_cap, ch < 2 ? 1 : 2);
    pthread_mutex_unlock(&fx->mu);
    return produced;
}
