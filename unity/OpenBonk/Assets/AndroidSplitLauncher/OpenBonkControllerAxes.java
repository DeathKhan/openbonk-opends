package com.megabonk.launcher;

import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;

/**
 * Works out which Android axes are a controller's right stick and triggers.
 *
 * Android reports Z, RX, RY and RZ from -1 to 1 whatever they are attached to,
 * so the range cannot tell a stick from a trigger. Pads without their own key
 * layout keep the Linux axis codes: Xbox-style ones put the right stick on
 * RX/RY and the triggers on Z/RZ, resting at -1.
 */
final class OpenBonkControllerAxes {
    static final int NONE = -1;
    // NONE when the controller has no right stick.
    final int lookX, lookY;
    // Whether they are the player's own choice, so its recorded directions apply.
    final boolean chosen;
    // Centered axes that act as triggers. Dedicated trigger axes need no entry.
    private final int leftTrigger, rightTrigger;
    // Nothing connected says which axes exist, so read whichever pair moves.
    private final boolean unknown;

    private OpenBonkControllerAxes(int lookX, int lookY, boolean chosen, int leftTrigger, int rightTrigger, boolean unknown) {
        this.lookX = lookX; this.lookY = lookY; this.chosen = chosen;
        this.leftTrigger = leftTrigger; this.rightTrigger = rightTrigger;
        this.unknown = unknown;
    }

    /** chosenX and chosenY are the player's own choice in the launcher; NONE means automatic. */
    static OpenBonkControllerAxes resolve(InputDevice source, int chosenX, int chosenY) {
        InputDevice device = described(source);
        boolean z = has(device, MotionEvent.AXIS_Z) && has(device, MotionEvent.AXIS_RZ);
        boolean r = has(device, MotionEvent.AXIS_RX) && has(device, MotionEvent.AXIS_RY);
        boolean triggers = has(device, MotionEvent.AXIS_LTRIGGER) || has(device, MotionEvent.AXIS_RTRIGGER)
            || has(device, MotionEvent.AXIS_BRAKE) || has(device, MotionEvent.AXIS_GAS);
        boolean chosen = chosenX != NONE && chosenY != NONE
            && (device == null || has(device, chosenX) && has(device, chosenY));
        int x = NONE, y = NONE;
        if (chosen) { x = chosenX; y = chosenY; }
        else if (z && (!r || stickOnZ(device, triggers))) { x = MotionEvent.AXIS_Z; y = MotionEvent.AXIS_RZ; }
        else if (r) { x = MotionEvent.AXIS_RX; y = MotionEvent.AXIS_RY; }
        // Of these four axes, the two that are not the stick are the triggers.
        int[] others = new int[4];
        int count = 0;
        if (z && r && !triggers)
            for (int axis : new int[]{MotionEvent.AXIS_Z, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY, MotionEvent.AXIS_RZ})
                if (axis != x && axis != y) others[count++] = axis;
        boolean pair = count == 2;
        return new OpenBonkControllerAxes(x, y, chosen, pair ? others[0] : NONE, pair ? others[1] : NONE, device == null && !chosen);
    }

    // With both pairs present, only one of them is the stick.
    private static boolean stickOnZ(InputDevice device, boolean triggers) {
        // Linux gives a stick a flat zone and leaves an Xbox trigger without one.
        boolean flatZ = flat(device, MotionEvent.AXIS_Z) > 0 && flat(device, MotionEvent.AXIS_RZ) > 0;
        boolean flatR = flat(device, MotionEvent.AXIS_RX) > 0 && flat(device, MotionEvent.AXIS_RY) > 0;
        if (flatZ != flatR) return flatZ;
        // Z/RZ is Android's convention once the triggers have axes of their own. It is
        // also the generic HID one, and only that driver numbers a pad's third button C.
        return triggers || device.hasKeys(KeyEvent.KEYCODE_BUTTON_C)[0];
    }

    // Some handhelds pass their controller through a virtual device that lists no
    // axes. Describe those events with the controller that is really connected.
    private static InputDevice described(InputDevice source) {
        if (describes(source)) return source;
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice device = InputDevice.getDevice(id);
            if (describes(device)) return device;
        }
        return null;
    }
    private static boolean describes(InputDevice device) {
        return has(device, MotionEvent.AXIS_X) && has(device, MotionEvent.AXIS_Y);
    }
    private static boolean has(InputDevice device, int axis) { return range(device, axis) != null; }
    private static float flat(InputDevice device, int axis) { return range(device, axis).getFlat(); }
    static InputDevice.MotionRange range(InputDevice device, int axis) {
        if (device != null) for (InputDevice.MotionRange range : device.getMotionRanges())
            if (range.getAxis() == axis && (range.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) return range;
        return null;
    }

    boolean hasLook() { return unknown || lookX != NONE; }
    float lookX(MotionEvent event) { return look(event, lookX, MotionEvent.AXIS_Z, MotionEvent.AXIS_RX); }
    float lookY(MotionEvent event) { return look(event, lookY, MotionEvent.AXIS_RZ, MotionEvent.AXIS_RY); }
    private float look(MotionEvent event, int axis, int z, int r) {
        if (!unknown) return axis == NONE ? 0 : event.getAxisValue(axis);
        boolean onZ = travel(event, MotionEvent.AXIS_Z, MotionEvent.AXIS_RZ) >= travel(event, MotionEvent.AXIS_RX, MotionEvent.AXIS_RY);
        return event.getAxisValue(onZ ? z : r);
    }
    private static float travel(MotionEvent event, int x, int y) {
        return Math.abs(event.getAxisValue(x)) + Math.abs(event.getAxisValue(y));
    }

    float leftTrigger(MotionEvent event) {
        return Math.max(centered(event, leftTrigger),
            Math.max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE)));
    }
    float rightTrigger(MotionEvent event) {
        return Math.max(centered(event, rightTrigger),
            Math.max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS)));
    }
    // Android reports 0, not -1, until such a trigger is first touched. Counting only
    // the upper half of its travel keeps an untouched trigger released.
    private static float centered(MotionEvent event, int axis) {
        return axis == NONE ? 0 : Math.max(0, Math.min(1, event.getAxisValue(axis) * 2));
    }
}
