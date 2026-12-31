// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Pair each captured button release with its own controller, even after Select is released. */
final class OpenDsPadState {
    private final Set<Integer> held=new HashSet<>();
    private final Map<Integer, Set<Integer>> pressed=new HashMap<>();

    void select(int device,boolean down) {
        if (down) held.add(device); else held.remove(device);
    }
    boolean active(int device) { return held.contains(device); }
    void capture(int device,int key) {
        pressed.computeIfAbsent(device,unused->new HashSet<>()).add(key);
    }
    boolean captured(int device,int key) {
        Set<Integer> keys=pressed.get(device);
        return keys!=null && keys.contains(key);
    }
    boolean release(int device,int key) {
        Set<Integer> keys=pressed.get(device);
        if (keys==null || !keys.remove(key)) return false;
        if (keys.isEmpty()) pressed.remove(device);
        return true;
    }
    void clear() { held.clear(); pressed.clear(); }
}
