#ifndef MSE_JNI_ENV_H
#define MSE_JNI_ENV_H

#include <jni.h>

/* The calling thread's JNIEnv, or NULL. A native thread is attached on its first call and detached
   when it exits; a thread the JVM already knows is left as it is. */
JNIEnv *mse_jni_env(JavaVM *jvm);

#endif
