// SPDX-License-Identifier: GPL-3.0-or-later
// Test-only callbacks for an isolated Android view, with no game process attached.
#include <jni.h>
#define CALLBACK(name) Java_dev_thor_Bonk_##name
JNIEXPORT void JNICALL CALLBACK(clouds)(JNIEnv *env, jclass cls, jobject noise) {}
JNIEXPORT jboolean JNICALL CALLBACK(explored)(JNIEnv *env, jclass cls, jfloat x, jfloat z) { return JNI_TRUE; }
JNIEXPORT jstring JNICALL CALLBACK(landmark)(JNIEnv *env, jclass cls, jfloat x, jfloat z, jfloat max) { return (*env)->NewStringUTF(env, ""); }
JNIEXPORT jfloatArray JNICALL CALLBACK(survey)(JNIEnv *env, jclass cls, jboolean a, jboolean b) { return (*env)->NewFloatArray(env,0); }
