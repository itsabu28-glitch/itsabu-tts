#ifndef TINYASR_H
#define TINYASR_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/**
 * C API declarations matching https://github.com/dkaraush/tinyasr (`include/tinyasr.h`).
 * GitHub Actions overwrites this file with the exact `tinyasr/include/tinyasr.h` from
 * the checked-out commit before compiling `tinyasr_jni.c`.
 *
 * Audio input: mono float PCM at 16 kHz, values normalized in [-1.0, 1.0].
 * JSON event array returned by `tinyasr_session_push` and `tinyasr_session_finish`:
 *   {"type":"commit","words":[{"text":"Hello,","start":0.52,"end":0.9}, ...]}
 *   {"type":"replace","words":[...]}
 *   {"type":"partial","open":[...],"tail":[...]}
 *   {"type":"language","lang":"uz"}
 *   {"type":"eou","at":3.1,"p":0.93}
 * Returned strings are owned by the session and valid only until the next call.
 */

typedef struct tinyasr_models tinyasr_models;
typedef struct tinyasr_session tinyasr_session;

/** Version of the library (API and model format compatibility). */
uint32_t tinyasr_version(void);

/**
 * Load ASR (.tzf) and Silero VAD (.onnx) models from memory buffers.
 * Returns NULL on error and writes a UTF-8 description into `err` (if non-NULL).
 */
tinyasr_models *tinyasr_load(
    const uint8_t *asr,
    size_t asr_len,
    const uint8_t *vad,
    size_t vad_len,
    char *err,
    size_t err_len
);

/** Free loaded models. Safe to pass NULL. */
void tinyasr_free(tinyasr_models *m);

/** Configure worker thread count for inference. Safe to pass NULL. */
void tinyasr_set_threads(tinyasr_models *m, uint32_t threads);

/** Return number of languages supported by the loaded model pack. */
uint32_t tinyasr_lang_count(const tinyasr_models *m);

/** Return language code string for index `i` (borrowed pointer), or NULL. */
const char *tinyasr_lang(const tinyasr_models *m, uint32_t i);

/**
 * Create a new streaming recognition session.
 * `langs` and `start_lang` may be NULL. `clock` returns monotonic time in seconds.
 */
tinyasr_session *tinyasr_session_new(
    const tinyasr_models *m,
    const char *langs,
    const char *start_lang,
    double (*clock)(void),
    uint32_t beam,
    int low_cpu
);

/** Push mono 16 kHz float PCM samples in [-1, 1]; returns borrowed JSON string. */
const char *tinyasr_session_push(
    tinyasr_session *s,
    const float *pcm,
    size_t n
);

/** Flush remaining audio and finalize session; returns borrowed JSON string. */
const char *tinyasr_session_finish(tinyasr_session *s);

/** Free a recognition session. Safe to pass NULL. */
void tinyasr_session_free(tinyasr_session *s);

#ifdef __cplusplus
}
#endif

#endif /* TINYASR_H */
