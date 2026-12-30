// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif
#define OPENDS_ABI 1
#define OPENDS_MAX_POINTS 256
typedef struct { float x, z; int32_t id; } OdsPoint;
typedef struct { float distance, bearing; int32_t id; } OdsTarget;

int32_t opends_version(void);
int32_t opends_explored(const uint8_t *fog, int32_t side, float world, float x, float z);
// Return up to capacity discovered landmarks, nearest first. Heading is clockwise from north.
int32_t opends_survey(const uint8_t *fog, int32_t side, float world, float x, float z,
                      float heading, const OdsPoint *points, int32_t count,
                      OdsTarget *output, int32_t capacity);
#ifdef __cplusplus
}
#endif
