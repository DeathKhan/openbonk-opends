// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

/** Reserve the whole ink rectangle outside the compass rim, including on diagonal bearings. */
final class OpenDsCompass {
    static final float RIM = .793f, STROKE = .030f, LABEL = .139f;
    static final float LABEL_CENTRE = .925f, GAP = .057f, EDGE = .012f;
    static float scale(float halfPanel, float width, float height) {
        float halfDiagonal = (float)Math.hypot(width, height) * .5f;
        float clearance = halfPanel * Math.min(1 - EDGE - LABEL_CENTRE,
                LABEL_CENTRE - RIM - STROKE / 2 - GAP);
        return halfDiagonal <= 0 ? 1 : Math.min(1,clearance / halfDiagonal);
    }
    // Keep the number on the marker's outline. Near the rim use the inner
    // side so neither the compass sprite nor the circular clip can hide it.
    static double badgeAngle(float dx, float dy, float offset, float safeRadius) {
        float q=offset*.70710678f, a=dx+q, b=dy-q;
        return a*a+b*b<=safeRadius*safeRadius ? -Math.PI/4 : Math.atan2(-dy,-dx);
    }
    private OpenDsCompass() {}
}
