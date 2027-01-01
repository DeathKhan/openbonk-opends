// SPDX-License-Identifier: GPL-3.0-or-later
#include "opends.h"
#include <math.h>
#include <assert.h>
#include <stdio.h>
int main(void) {
    assert(opends_version() == OPENDS_ABI);
    uint8_t fog[16] = {0};
    OdsPoint points[] = {{0, 9, 1}, {1, 0, 2}, {-1, 0, 3}, {NAN, 0, 4}, {0, -6, 5}};
    OdsTarget out[4];
    #define scan(n) opends_survey(fog, 4, 20, 0, 0, 90, points, 5, out, n)
    assert(scan(4) == 0);
    fog[14] = fog[10] = fog[9] = 255;
    assert(scan(4) == 3);
    // ARM64 can fuse the radian conversion and heading subtraction into one rounding.
    assert(out[0].id == 2 && fabsf(out[0].bearing) < 0.0001f && out[0].distance == 1);
    assert(out[1].id == 3 && fabsf(fabsf(out[1].bearing) - 180) < 0.0001f);
    assert(out[2].id == 1 && fabsf(out[2].bearing + 90) < 0.0001f);
    assert(scan(1) == 1 && out[0].id == 2);
    assert(scan(0) == -1);
    assert(!opends_explored(fog, 4, 20, 10, 0));
    assert(!opends_explored(fog, 4, 0, 0, 0));
    assert(!opends_explored(fog, 4, 20, NAN, 0));
    assert(!opends_explored(NULL, 4, 20, 0, 0));
    uint8_t tiny[] = {255, 0, 0, 0};
    assert(opends_explored(tiny, 2, 20, -10, -10)); // Clamp along the edge
    assert(opends_explored(tiny, 2, 20, 0, -5));    // Half visible
    assert(!opends_explored(tiny, 2, 20, 0, 0));    // One quarter visible
    assert(!opends_explored(tiny, 2, 20, 9.9f, 9.9f));
    tiny[0]=89;
    assert(!opends_explored(tiny, 1, 20, 0, 0));
    tiny[0]=90;
    assert(opends_explored(tiny, 1, 20, 0, 0));
    puts("OpenDS survey, heading, interpolated exploration and bounds passed");
}
