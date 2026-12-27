#include "mse_jni_env.h"

#include <pthread.h>

static pthread_once_t g_detach_once = PTHREAD_ONCE_INIT;
static pthread_key_t g_detach_key;
static int g_detach_key_ok;

static void detach_thread(void *jvm)
{
    (*(JavaVM *)jvm)->DetachCurrentThread((JavaVM *)jvm);
}

static void make_detach_key(void)
{
    g_detach_key_ok = pthread_key_create(&g_detach_key, detach_thread) == 0;
}

JNIEnv *mse_jni_env(JavaVM *jvm)
{
    JNIEnv *env = NULL;
    if (!jvm)
        return NULL;
    if ((*jvm)->GetEnv(jvm, (void **)&env, JNI_VERSION_1_6) == JNI_OK && env)
        return env;
#ifdef __ANDROID__
    if ((*jvm)->AttachCurrentThread(jvm, &env, NULL) != JNI_OK)
#else
    if ((*jvm)->AttachCurrentThread(jvm, (void **)&env, NULL) != JNI_OK)
#endif
        return NULL;
    pthread_once(&g_detach_once, make_detach_key);
    if (g_detach_key_ok)
        pthread_setspecific(g_detach_key, jvm);
    return env;
}
