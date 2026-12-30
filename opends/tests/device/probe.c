// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <stdint.h>
#include "opends.h"
#include <assert.h>
JNIEXPORT void JNICALL Java_dev_opends_smoke_Probe_frame(JNIEnv* env,jclass cls,jobject host){
 uint32_t pixels[33*33];
 uint8_t fog[4]={1,1,1,1};OdsPoint p={2,1,1};OdsTarget t;
 assert(opends_version()==1 && opends_survey(fog,2,10,0,0,0,&p,1,&t,1)==1 && t.id==1);
 for(int i=0;i<33*33;i++) pixels[i]=i/33<16?0x902315:0x45a6f0;
 jmethodID m=(*env)->GetMethodID(env,(*env)->GetObjectClass(env,host),"submit","(JIIF)V");
 (*env)->CallVoidMethod(env,host,m,(jlong)(uintptr_t)pixels,33,33,90.f);
}
