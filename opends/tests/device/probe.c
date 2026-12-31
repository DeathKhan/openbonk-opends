// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <stdint.h>
#include "opends.h"
#include <assert.h>
#include <stdlib.h>

enum { SIDE=256 };
static uint32_t pixels[SIDE*SIDE];
static uint32_t rgba(uint32_t v) {
    return ((v&255)<<16) | (v&0xff00) | ((v>>16)&255);
}
static void box(int x,int y,int w,int h,int colour) {
    for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++)
        if((unsigned)i<SIDE && (unsigned)j<SIDE) pixels[(SIDE-1-j)*SIDE+i]=rgba(colour);
}
static unsigned hash(unsigned x) {x^=x>>16; x*=0x7feb352d; x^=x>>15; x*=0x846ca68b; return x^(x>>16);}
// A deterministic test landscape. It is compiled into the disposable probe only.
static void terrain(void) {
    for(int y=0;y<SIDE;y++) for(int x=0;x<SIDE;x++){
        int water=x-169-y/6-abs(y-110)/4+abs(y-165)/3;
        int trail=abs(x-137+(y-116)/3-abs(y-120)/2+abs(y-71)/2);
        int branch=abs(y-125-abs(x-124)/3);
        int family=hash(y/7*132+x/7)%3;
        int colour=family==0?0x1d3734:family==1?0x1c3432:0x1d3532;
        if((hash(y*123+x)%103)<4)colour=0x33544a;
        if(trail<7 || (branch<6 && x<122))colour=(hash(y*23+x)%8==0)?0x5b5540:0x48483a;
        if(water>=-2)colour=water<0?0x466155:water<4?0x265252:0x183843;
        if(water>6 && hash(y*108+x/4)%61==0)colour=0x356169;
        box(x,y,1,1,colour);
    }
    for(int j=0;j<24;j++)for(int i=0;i<22;i++) {
        unsigned seed=hash(73*i+571*j);
        int x=12*i+(seed&7),y=j*11+((seed>>4)&7);
        if((x-120)*(x-120)+(y-115)*(y-115)<2600 || (seed%9)<3 ||
          abs(y-125-abs(x-124)/3)<10 || x>174+y/6 || abs(x-137+(y-116)/3-abs(y-120)/2+abs(y-71)/2)<14)continue;
        box(x-4,y+4,10,3,0x102722);box(x-1,y+1,3,6,0x503b2b);
        for(int k=0;k<3;k++){
            int row=y+2-3*k,wide=5-k;
            for(int r=0;r<4;r++){
                int w=wide-r;
                box(x-w-1,row-r,2*w+3,2,0x0d231f);
                box(x-w,row-r,w+1,1,0x326349);
                box(x+1,row-r,w,1,0x214a37);
            }
            box(x-2,row-2,2,1,0x4f8358);
        }
    }
    for(int y=0;y<3;y++)for(int x=0;x<4;x++) {
        if(x==2 && y==0) continue;
        box(70+8*x,95+5*y,8,6,0x152120);box(70+8*x,95+5*y,7,4,0x435652);
        box(70+8*x,95+5*y,6,1,0x6a7b6d);
    }
}
JNIEXPORT void JNICALL Java_dev_opends_smoke_Probe_frame(JNIEnv* env,jclass cls,jobject host,
                                                         jboolean overview,jfloat x,jfloat z,jboolean pattern){
    static int initialized;
    if(!initialized){
        uint8_t fog[4]={1,1,1,1};OdsPoint p={2,1,1};OdsTarget t;
        assert(opends_version()==1 && opends_survey(fog,2,10,0,0,0,&p,1,&t,1)==1 && t.id==1);
        if(pattern)for(int i=0;i<SIDE*SIDE;i++)pixels[i]=i/SIDE<SIDE/2?0x902315:0x45a6f0;
        else terrain();
        initialized=1;
    }
    jmethodID m=(*env)->GetMethodID(env,(*env)->GetObjectClass(env,host),"submitFrame","(JIIFFFFFFFZ)V");
    (*env)->CallVoidMethod(env,host,m,(jlong)(uintptr_t)pixels,SIDE,SIDE,overview?0.f:90.f,overview?0.f:x,
          overview?0.f:z,overview?64.f:50.f,90.f,x,z,overview);
}
