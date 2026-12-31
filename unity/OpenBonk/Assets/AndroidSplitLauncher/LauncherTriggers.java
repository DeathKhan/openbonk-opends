package com.megabonk.launcher;

/** A controller can report a single squeeze as both a key and a stream of axis samples. */
final class LauncherTriggers {
    private int keys, axes;

    private int update(int before) {
        int pressed = (keys | axes) & ~before;
        return pressed == 1 ? -1 : pressed == 2 ? 1 : 0;
    }

    int key(boolean right, boolean down) {
        int before = keys | axes;
        int mask = right ? 2 : 1;
        keys = down ? keys | mask : keys & ~mask;
        return update(before);
    }

    int motion(float left, float right) {
        int before = keys | axes;
        axes = (left >= ((axes & 1) == 0 ? .60f : .25f) ? 1 : 0)
             | (right >= ((axes & 2) == 0 ? .60f : .25f) ? 2 : 0);
        return update(before);
    }

    static int next(int current, int change, int count) {
        return Math.floorMod(current + change, count);
    }
}
