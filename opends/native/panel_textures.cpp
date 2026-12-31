// SPDX-License-Identifier: GPL-3.0-or-later
#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include "Decode.hpp"

extern "C" JNIEXPORT jintArray JNICALL
Java_dev_opends_OpenDsNative_decodePanelTexture(JNIEnv *env, jclass, jbyteArray input, jint side) {
    if (!input || (side != 32 && side != 64 && side != 256)) return nullptr;
    const int count = side * side;
    if (env->GetArrayLength(input) != count) return nullptr;
    uint64_t *blocks = static_cast<uint64_t *>(malloc(count));
    uint32_t *rgba = static_cast<uint32_t *>(malloc(count * sizeof(uint32_t)));
    if (!blocks || !rgba) { free(blocks); free(rgba); return nullptr; }
    env->GetByteArrayRegion(input, 0, count, reinterpret_cast<jbyte *>(blocks));
    if (env->ExceptionCheck()) { free(blocks); free(rgba); return nullptr; }
    DecodeRGBA(blocks, rgba, side, side);
    free(blocks);
    jintArray pixels = env->NewIntArray(count);
    if (pixels) {
        jint row[256];
        for (int y = 0; y < side; ++y) {
            for (int x = 0; x < side; ++x) {
                uint32_t p = rgba[(side - 1 - y) * side + x];
                row[x] = (p & 0xff00ff00u) | ((p & 0xffu) << 16) | ((p >> 16) & 0xffu);
            }
            env->SetIntArrayRegion(pixels, y * side, side, row);
        }
    }
    free(rgba);
    return pixels;
}
