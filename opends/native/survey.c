// SPDX-License-Identifier: GPL-3.0-or-later
#include "opends.h"
#include <math.h>
#include <stddef.h>

int32_t opends_version(void) { return OPENDS_ABI; }

int32_t opends_explored(const uint8_t *fog, int32_t side, float world, float x, float z) {
    if (!fog || side < 1 || side > 4096 || !isfinite(world) || world <= 0) return 0;
    float u = x / world + .5f, v = z / world + .5f;
    if (!(u >= 0 && v >= 0 && u < 1 && v < 1)) return 0;
    int col = (int)(u * side), row = (int)(v * side);
    return col < side && row < side && fog[row * side + col] != 0;
}

int32_t opends_survey(const uint8_t *fog, int32_t side, float world, float x, float z,
                      float heading, const OdsPoint *points, int32_t count,
                      OdsTarget *output, int32_t capacity) {
    if (!isfinite(x) || !isfinite(z) || !isfinite(heading) || !points || !output ||
        count < 0 || count > OPENDS_MAX_POINTS || capacity < 1 || capacity > OPENDS_MAX_POINTS) return -1;
    int used = 0;
    for (int i = 0; i < count; ++i) {
        const OdsPoint p = points[i];
        if (!opends_explored(fog, side, world, p.x, p.z)) continue;
        float dx = p.x - x, dz = p.z - z;
        float distance = hypotf(dx, dz);
        if (!isfinite(distance)) continue;
        int pos = used;
        while (pos && output[pos-1].distance > distance) {
            if (pos < capacity) output[pos] = output[pos-1];
            --pos;
        }
        if (pos == capacity) continue;
        float angle = atan2f(dx, dz) * 57.295779513f - heading;
        output[pos] = (OdsTarget){distance, remainderf(angle, 360.f), p.id};
        if (used < capacity) ++used;
    }
    return used;
}
