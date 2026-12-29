package com.megabonk.launcher;

import android.view.MotionEvent;

/** Learns which axes a right stick uses: the player pushes it right, lets go, then pushes it down. */
final class LauncherStickDetector {
    // The left stick, the D-pad and dedicated trigger axes are never the right stick.
    private static final int[] AXES = new int[23];
    static {
        int[] named = {MotionEvent.AXIS_Z, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ,
            MotionEvent.AXIS_THROTTLE, MotionEvent.AXIS_RUDDER, MotionEvent.AXIS_WHEEL};
        System.arraycopy(named, 0, AXES, 0, named.length);
        for (int i = 0; i < 16; i++) AXES[named.length + i] = MotionEvent.AXIS_GENERIC_1 + i;
    }
    private static final float MOVED = .6f, RELEASED = .3f;
    private final float[] rest = new float[AXES.length];
    private int device;
    private boolean started, released;
    int x = OpenBonkControllerAxes.NONE, y = OpenBonkControllerAxes.NONE;
    boolean invertX, invertY;

    boolean done() { return y != OpenBonkControllerAxes.NONE; }

    /** Returns whether this movement completed a step. */
    boolean sample(MotionEvent event) {
        if (done()) return false;
        if (!started || device != event.getDeviceId()) {
            // Movement counts from where each axis was first seen: triggers can rest at -1.
            started = true;
            device = event.getDeviceId();
            x = OpenBonkControllerAxes.NONE;
            for (int i = 0; i < AXES.length; i++) rest[i] = event.getAxisValue(AXES[i]);
            return false;
        }
        int moved = -1;
        float most = MOVED;
        for (int i = 0; i < AXES.length; i++) {
            float value = event.getAxisValue(AXES[i]);
            // A quick push can already be under way in the first event.
            if (Math.abs(value) < Math.abs(rest[i])) rest[i] = value;
            float distance = Math.abs(value - rest[i]);
            if (AXES[i] == x) {
                if (distance <= RELEASED) released = true;
            } else if (distance >= most) {
                most = distance;
                moved = i;
            }
        }
        if (moved < 0 || (x != OpenBonkControllerAxes.NONE && !released)) return false;
        // Android counts right and down as positive.
        boolean inverted = event.getAxisValue(AXES[moved]) < rest[moved];
        if (x == OpenBonkControllerAxes.NONE) { x = AXES[moved]; invertX = inverted; released = false; }
        else { y = AXES[moved]; invertY = inverted; }
        return true;
    }
}
