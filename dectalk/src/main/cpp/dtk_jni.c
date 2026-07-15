/*
 * dtk_jni — JNI bridge between me.brynify.dectalk.DECtalkSynthesizer and the
 * dtk_shim C surface.
 *
 * PCM is streamed to a Java SampleSink. The DECtalk engine delivers buffers on
 * one of its internal threads, so the callback attaches that thread to the JVM
 * for the duration of each delivery (a few times per second — cheap).
 */
#include <jni.h>
#include <stdlib.h>

#include "dtk_shim.h"

typedef struct {
    JavaVM   *vm;
    jobject   sink;       /* global ref — the callback runs on engine threads */
    jmethodID on_samples; /* void onSamples(short[]) */
} sink_ctx;

static void jni_sample_cb(const int16_t *samples, size_t count, void *vctx)
{
    sink_ctx *c = (sink_ctx *)vctx;
    JNIEnv *env = NULL;
    int attached = 0;

    if ((*c->vm)->GetEnv(c->vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) {
        if ((*c->vm)->AttachCurrentThread(c->vm, &env, NULL) != JNI_OK)
            return;
        attached = 1;
    }

    jshortArray arr = (*env)->NewShortArray(env, (jsize)count);
    if (arr) {
        (*env)->SetShortArrayRegion(env, arr, 0, (jsize)count, samples);
        (*env)->CallVoidMethod(env, c->sink, c->on_samples, arr);
        (*env)->DeleteLocalRef(env, arr);
    }
    if ((*env)->ExceptionCheck(env))
        (*env)->ExceptionClear(env);

    if (attached)
        (*c->vm)->DetachCurrentThread(c->vm);
}

JNIEXPORT jlong JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeCreate(JNIEnv *env, jclass cls,
                                                        jstring dic_dir)
{
    (void)cls;
    const char *dir = dic_dir ? (*env)->GetStringUTFChars(env, dic_dir, NULL) : NULL;
    dtk_engine *e = dtk_create(dir);
    if (dir)
        (*env)->ReleaseStringUTFChars(env, dic_dir, dir);
    return (jlong)(intptr_t)e;
}

JNIEXPORT void JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeDestroy(JNIEnv *env, jclass cls,
                                                         jlong handle)
{
    (void)env; (void)cls;
    dtk_destroy((dtk_engine *)(intptr_t)handle);
}

JNIEXPORT jint JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeSampleRate(JNIEnv *env, jclass cls,
                                                            jlong handle)
{
    (void)env; (void)cls;
    return dtk_sample_rate((dtk_engine *)(intptr_t)handle);
}

JNIEXPORT void JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeSetRate(JNIEnv *env, jclass cls,
                                                         jlong handle, jint wpm)
{
    (void)env; (void)cls;
    dtk_set_rate((dtk_engine *)(intptr_t)handle, wpm);
}

JNIEXPORT void JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeSetSpeaker(JNIEnv *env, jclass cls,
                                                            jlong handle, jint speaker)
{
    (void)env; (void)cls;
    dtk_set_speaker((dtk_engine *)(intptr_t)handle, speaker);
}

JNIEXPORT jint JNICALL
Java_me_brynify_dectalk_DECtalkSynthesizer_nativeSpeak(JNIEnv *env, jclass cls,
                                                       jlong handle, jstring text,
                                                       jobject sink)
{
    (void)cls;
    dtk_engine *e = (dtk_engine *)(intptr_t)handle;
    if (!e || !text || !sink)
        return -1;

    jclass sink_cls = (*env)->GetObjectClass(env, sink);
    sink_ctx ctx;
    ctx.on_samples = (*env)->GetMethodID(env, sink_cls, "onSamples", "([S)V");
    (*env)->DeleteLocalRef(env, sink_cls);
    if (!ctx.on_samples || (*env)->GetJavaVM(env, &ctx.vm) != JNI_OK)
        return -1;
    ctx.sink = (*env)->NewGlobalRef(env, sink);
    if (!ctx.sink)
        return -1;

    const char *utf = (*env)->GetStringUTFChars(env, text, NULL);
    int rc = -1;
    if (utf) {
        rc = dtk_speak(e, utf, jni_sample_cb, &ctx);
        (*env)->ReleaseStringUTFChars(env, text, utf);
    }
    (*env)->DeleteGlobalRef(env, ctx.sink);
    return rc;
}
