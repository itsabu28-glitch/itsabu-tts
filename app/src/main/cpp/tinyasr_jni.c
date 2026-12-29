#include <jni.h>
#include <android/log.h>
#include <pthread.h>
#include <stddef.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>
#include <time.h>

#include "tinyasr.h"

#define LOG_TAG "TinyAsrJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static pthread_mutex_t g_tinyasr_mutex = PTHREAD_MUTEX_INITIALIZER;

static double monotonic_clock_seconds(void) {
    struct timespec ts;
    if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0) {
        return 0.0;
    }
    return (double)ts.tv_sec + ((double)ts.tv_nsec / 1000000000.0);
}

static void throw_java_exception(JNIEnv *env, const char *class_name, const char *message) {
    if (env == NULL) {
        return;
    }
    if ((*env)->ExceptionCheck(env)) {
        return;
    }
    jclass ex_class = (*env)->FindClass(env, class_name);
    if (ex_class == NULL) {
        (*env)->ExceptionClear(env);
        ex_class = (*env)->FindClass(env, "java/lang/RuntimeException");
    }
    if (ex_class != NULL) {
        (*env)->ThrowNew(env, ex_class, message ? message : "Unknown tinyasr JNI error");
        (*env)->DeleteLocalRef(env, ex_class);
    }
}

/*
 * Copies a standard UTF-8 C string returned by tinyasr into a Java String safely.
 * Using String(byte[], "UTF-8") avoids ART aborts on 4-byte UTF-8 sequences that
 * JNI NewStringUTF (Modified UTF-8) cannot represent directly.
 */
static jstring copy_utf8_to_jstring(JNIEnv *env, const char *cstr) {
    if (env == NULL) {
        return NULL;
    }
    if (cstr == NULL || cstr[0] == '\0') {
        return (*env)->NewStringUTF(env, "");
    }

    size_t len = strlen(cstr);
    jbyteArray bytes = (*env)->NewByteArray(env, (jsize)len);
    if (bytes == NULL) {
        return (*env)->NewStringUTF(env, "");
    }
    (*env)->SetByteArrayRegion(env, bytes, 0, (jsize)len, (const jbyte *)cstr);

    jclass string_cls = (*env)->FindClass(env, "java/lang/String");
    jstring charset = (*env)->NewStringUTF(env, "UTF-8");
    jmethodID ctor = NULL;
    if (string_cls != NULL && charset != NULL) {
        ctor = (*env)->GetMethodID(env, string_cls, "<init>", "([BLjava/lang/String;)V");
    }

    jstring result = NULL;
    if (ctor != NULL) {
        result = (jstring)(*env)->NewObject(env, string_cls, ctor, bytes, charset);
    }

    if ((*env)->ExceptionCheck(env) || result == NULL) {
        (*env)->ExceptionClear(env);
        result = (*env)->NewStringUTF(env, cstr);
    }

    if (charset != NULL) (*env)->DeleteLocalRef(env, charset);
    if (string_cls != NULL) (*env)->DeleteLocalRef(env, string_cls);
    (*env)->DeleteLocalRef(env, bytes);
    return result ? result : (*env)->NewStringUTF(env, "");
}

JNIEXPORT jint JNICALL
Java_com_example_engine_TinyAsrEngine_nativeVersion(JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    return (jint)tinyasr_version();
}

JNIEXPORT jlong JNICALL
Java_com_example_engine_TinyAsrEngine_nativeLoad(
    JNIEnv *env,
    jobject thiz,
    jbyteArray asr_array,
    jbyteArray vad_array,
    jint threads
) {
    (void)thiz;
    if (env == NULL) {
        return 0;
    }
    if (asr_array == NULL) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "ASR model ByteArray is null");
        return 0;
    }
    if (vad_array == NULL) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "VAD model ByteArray is null");
        return 0;
    }

    jsize asr_len = (*env)->GetArrayLength(env, asr_array);
    jsize vad_len = (*env)->GetArrayLength(env, vad_array);
    if (asr_len <= 0) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "ASR model ByteArray is empty");
        return 0;
    }
    if (vad_len <= 0) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "VAD model ByteArray is empty");
        return 0;
    }

    jbyte *asr_bytes = (*env)->GetByteArrayElements(env, asr_array, NULL);
    if (asr_bytes == NULL) {
        throw_java_exception(env, "java/lang/OutOfMemoryError", "Failed to pin ASR ByteArray");
        return 0;
    }

    jbyte *vad_bytes = (*env)->GetByteArrayElements(env, vad_array, NULL);
    if (vad_bytes == NULL) {
        (*env)->ReleaseByteArrayElements(env, asr_array, asr_bytes, JNI_ABORT);
        throw_java_exception(env, "java/lang/OutOfMemoryError", "Failed to pin VAD ByteArray");
        return 0;
    }

    char err_buf[1024];
    memset(err_buf, 0, sizeof(err_buf));

    pthread_mutex_lock(&g_tinyasr_mutex);
    tinyasr_models *models = tinyasr_load(
        (const uint8_t *)asr_bytes,
        (size_t)asr_len,
        (const uint8_t *)vad_bytes,
        (size_t)vad_len,
        err_buf,
        sizeof(err_buf)
    );
    if (models != NULL && threads > 0) {
        tinyasr_set_threads(models, (uint32_t)threads);
    }
    pthread_mutex_unlock(&g_tinyasr_mutex);

    (*env)->ReleaseByteArrayElements(env, vad_array, vad_bytes, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, asr_array, asr_bytes, JNI_ABORT);

    if (models == NULL) {
        const char *msg = (err_buf[0] != '\0') ? err_buf : "tinyasr_load returned NULL with no error message";
        LOGE("tinyasr_load failed: %s", msg);
        throw_java_exception(env, "java/lang/IllegalStateException", msg);
        return 0;
    }

    uint32_t lang_count = tinyasr_lang_count(models);
    LOGI("tinyasr_load succeeded (version=%u, languages=%u, threads=%d)",
         tinyasr_version(), lang_count, (int)threads);
    return (jlong)(uintptr_t)models;
}

JNIEXPORT void JNICALL
Java_com_example_engine_TinyAsrEngine_nativeFree(
    JNIEnv *env,
    jobject thiz,
    jlong handle
) {
    (void)env;
    (void)thiz;
    if (handle == 0) {
        return;
    }
    pthread_mutex_lock(&g_tinyasr_mutex);
    tinyasr_models *models = (tinyasr_models *)(uintptr_t)handle;
    tinyasr_free(models);
    pthread_mutex_unlock(&g_tinyasr_mutex);
}

JNIEXPORT jint JNICALL
Java_com_example_engine_TinyAsrEngine_nativeLanguageCount(
    JNIEnv *env,
    jobject thiz,
    jlong handle
) {
    (void)thiz;
    if (handle == 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr models handle is 0 (not loaded)");
        return 0;
    }
    const tinyasr_models *models = (const tinyasr_models *)(uintptr_t)handle;
    return (jint)tinyasr_lang_count(models);
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_TinyAsrEngine_nativeLanguage(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jint index
) {
    (void)thiz;
    if (handle == 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr models handle is 0 (not loaded)");
        return NULL;
    }
    if (index < 0) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "Language index must be >= 0");
        return NULL;
    }
    const tinyasr_models *models = (const tinyasr_models *)(uintptr_t)handle;
    const char *lang = tinyasr_lang(models, (uint32_t)index);
    return copy_utf8_to_jstring(env, lang);
}

JNIEXPORT jlong JNICALL
Java_com_example_engine_TinyAsrEngine_nativeSessionNew(
    JNIEnv *env,
    jobject thiz,
    jlong handle,
    jstring langs,
    jstring start_lang,
    jint beam,
    jboolean low_cpu
) {
    (void)thiz;
    if (handle == 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr models handle is 0 (cannot create session)");
        return 0;
    }

    const char *langs_cstr = NULL;
    const char *start_lang_cstr = NULL;

    if (langs != NULL) {
        langs_cstr = (*env)->GetStringUTFChars(env, langs, NULL);
        if (langs_cstr == NULL) {
            throw_java_exception(env, "java/lang/OutOfMemoryError", "Failed reading langs string");
            return 0;
        }
    }
    if (start_lang != NULL) {
        start_lang_cstr = (*env)->GetStringUTFChars(env, start_lang, NULL);
        if (start_lang_cstr == NULL) {
            if (langs != NULL && langs_cstr != NULL) {
                (*env)->ReleaseStringUTFChars(env, langs, langs_cstr);
            }
            throw_java_exception(env, "java/lang/OutOfMemoryError", "Failed reading startLang string");
            return 0;
        }
    }

    const char *effective_langs = (langs_cstr != NULL && langs_cstr[0] != '\0') ? langs_cstr : NULL;
    const char *effective_start = (start_lang_cstr != NULL && start_lang_cstr[0] != '\0') ? start_lang_cstr : NULL;
    uint32_t beam_value = (beam > 0) ? (uint32_t)beam : 0U;

    pthread_mutex_lock(&g_tinyasr_mutex);
    const tinyasr_models *models = (const tinyasr_models *)(uintptr_t)handle;
    char err_buf[1024] = {0};
    tinyasr_session *session = tinyasr_session_new(
        models,
        effective_start ? effective_start : effective_langs,
        monotonic_clock_seconds,
        beam_value,
        low_cpu ? 1 : 0,
        err_buf,
        sizeof(err_buf)
    );
    pthread_mutex_unlock(&g_tinyasr_mutex);

    if (start_lang != NULL && start_lang_cstr != NULL) {
        (*env)->ReleaseStringUTFChars(env, start_lang, start_lang_cstr);
    }
    if (langs != NULL && langs_cstr != NULL) {
        (*env)->ReleaseStringUTFChars(env, langs, langs_cstr);
    }

    if (session == NULL) {
        LOGE("tinyasr_session_new returned NULL (langs=%s, start_lang=%s)",
             effective_langs ? effective_langs : "auto",
             effective_start ? effective_start : "auto");
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr_session_new returned NULL");
        return 0;
    }

    return (jlong)(uintptr_t)session;
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_TinyAsrEngine_nativePush(
    JNIEnv *env,
    jobject thiz,
    jlong session_handle,
    jfloatArray pcm_array
) {
    (void)thiz;
    if (session_handle == 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr session handle is 0 (cannot push audio)");
        return NULL;
    }
    if (pcm_array == NULL) {
        throw_java_exception(env, "java/lang/IllegalArgumentException", "PCM FloatArray is null");
        return NULL;
    }

    jsize pcm_len = (*env)->GetArrayLength(env, pcm_array);
    if (pcm_len <= 0) {
        return (*env)->NewStringUTF(env, "[]");
    }

    jfloat *pcm_ptr = (*env)->GetFloatArrayElements(env, pcm_array, NULL);
    if (pcm_ptr == NULL) {
        throw_java_exception(env, "java/lang/OutOfMemoryError", "Failed to pin PCM FloatArray");
        return NULL;
    }

    pthread_mutex_lock(&g_tinyasr_mutex);
    tinyasr_session *session = (tinyasr_session *)(uintptr_t)session_handle;
    const char *json = tinyasr_session_push(session, (const float *)pcm_ptr, (size_t)pcm_len);
    /* Copy into Java String while holding the mutex because the pointer is owned by the session. */
    jstring java_json = copy_utf8_to_jstring(env, json);
    pthread_mutex_unlock(&g_tinyasr_mutex);

    (*env)->ReleaseFloatArrayElements(env, pcm_array, pcm_ptr, JNI_ABORT);
    return java_json;
}

JNIEXPORT jstring JNICALL
Java_com_example_engine_TinyAsrEngine_nativeFinish(
    JNIEnv *env,
    jobject thiz,
    jlong session_handle
) {
    (void)thiz;
    if (session_handle == 0) {
        throw_java_exception(env, "java/lang/IllegalStateException", "tinyasr session handle is 0 (cannot finish session)");
        return NULL;
    }

    pthread_mutex_lock(&g_tinyasr_mutex);
    tinyasr_session *session = (tinyasr_session *)(uintptr_t)session_handle;
    const char *json = tinyasr_session_finish(session);
    /* Copy into Java String while holding the mutex because the pointer is owned by the session. */
    jstring java_json = copy_utf8_to_jstring(env, json);
    pthread_mutex_unlock(&g_tinyasr_mutex);

    return java_json;
}

JNIEXPORT void JNICALL
Java_com_example_engine_TinyAsrEngine_nativeSessionFree(
    JNIEnv *env,
    jobject thiz,
    jlong session_handle
) {
    (void)env;
    (void)thiz;
    if (session_handle == 0) {
        return;
    }
    pthread_mutex_lock(&g_tinyasr_mutex);
    tinyasr_session *session = (tinyasr_session *)(uintptr_t)session_handle;
    tinyasr_session_free(session);
    pthread_mutex_unlock(&g_tinyasr_mutex);
}
