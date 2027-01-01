// SPDX-License-Identifier: GPL-3.0-or-later
#include <android/bitmap.h>
#ifdef __ARM_NEON
#include <arm_neon.h>
#endif
#include <jni.h>
#include <stdint.h>

/**
 * Vertically flips an RGBA8888 GPU readback buffer into an AndroidBitmap and
 * forces alpha to 0xFF using ARM64 NEON (4 pixels per iteration).
 */
void opends_flip_copy_rgba_neon(const uint32_t *src, uint8_t *dst,
                                int width, int height, int dst_stride) {
#ifdef __ARM_NEON
    const uint32x4_t alpha_mask = vdupq_n_u32(0xFF000000u);
#endif
    for (int y = 0; y < height; y++) {
        const uint32_t *srow = src + (size_t)(height - 1 - y) * (size_t)width;
        uint32_t *drow = (uint32_t *)(dst + (size_t)y * (size_t)dst_stride);
        if (y + 1 < height) {
            __builtin_prefetch(src + (size_t)(height - 2 - y) * (size_t)width, 0, 0);
        }
        int x = 0;
#ifdef __ARM_NEON
        for (; x + 16 <= width; x += 16) {
            uint32x4_t p0 = vld1q_u32(srow + x);
            uint32x4_t p1 = vld1q_u32(srow + x + 4);
            uint32x4_t p2 = vld1q_u32(srow + x + 8);
            uint32x4_t p3 = vld1q_u32(srow + x + 12);
            vst1q_u32(drow + x, vorrq_u32(p0, alpha_mask));
            vst1q_u32(drow + x + 4, vorrq_u32(p1, alpha_mask));
            vst1q_u32(drow + x + 8, vorrq_u32(p2, alpha_mask));
            vst1q_u32(drow + x + 12, vorrq_u32(p3, alpha_mask));
        }
        for (; x + 4 <= width; x += 4) {
            uint32x4_t px = vld1q_u32(srow + x);
            vst1q_u32(drow + x, vorrq_u32(px, alpha_mask));
        }
#endif
        for (; x < width; x++) {
            drow[x] = srow[x] | 0xFF000000u;
        }
    }
}

JNIEXPORT jint JNICALL
Java_dev_opends_OpenDsNative_blitRgbaFlipped(JNIEnv *env, jclass clazz,
                                             jlong src_ptr, jint width, jint height,
                                             jobject bitmap) {
    (void)clazz;
    if (!src_ptr || width <= 0 || height <= 0 || !bitmap) return -1;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return -2;
    }
    if ((int)info.width != width || (int)info.height != height ||
        info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        return -3;
    }

    void *dst = NULL;
    if (AndroidBitmap_lockPixels(env, bitmap, &dst) != ANDROID_BITMAP_RESULT_SUCCESS || !dst) {
        return -4;
    }
    opends_flip_copy_rgba_neon((const uint32_t *)(uintptr_t)src_ptr,
                               (uint8_t *)dst, width, height, (int)info.stride);
    AndroidBitmap_unlockPixels(env, bitmap);
    return 0;
}
