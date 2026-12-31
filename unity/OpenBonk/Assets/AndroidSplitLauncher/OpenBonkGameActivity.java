package com.megabonk.launcher;

import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.hardware.input.InputManager;
import android.os.Bundle;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeProvider;

import com.unity3d.player.UnityPlayerGameActivity;

import java.util.HashMap;
import java.util.Map;

public final class OpenBonkGameActivity extends UnityPlayerGameActivity {
    private static final int NO_DEVICE = Integer.MIN_VALUE;
    private boolean menuReady;
    // UI thread writes; UnityMain reads a coherent snapshot once per frame.
    private final Object inputLock = new Object();
    private float stickX, stickY, lookX, lookY, hatX, hatY, leftTrigger, rightTrigger, mouseX, mouseY;
    private boolean controllerAxes, controllerLookAxes;
    // Kept apart because a handheld can send its sticks and buttons from two devices.
    private int stickDevice = NO_DEVICE, buttonDevice = NO_DEVICE;
    private int mouseButtons, controllerRevision, controllerButtons;
    private boolean dpadLeft, dpadRight, dpadUp, dpadDown, pointerCaptured;
    private boolean captureWanted, captureRequested;
    private final Map<Integer, OpenBonkControllerAxes> axes = new HashMap<>();
    private int chosenLookX = OpenBonkControllerAxes.NONE, chosenLookY = OpenBonkControllerAxes.NONE;
    private boolean invertLookX, invertLookY;
    private View playFocus;
    private InputManager inputManager;
    private final InputManager.InputDeviceListener devices = new InputManager.InputDeviceListener() {
        public void onInputDeviceAdded(int id) { synchronized (inputLock) { axes.clear(); } }
        public void onInputDeviceChanged(int id) { onInputDeviceRemoved(id); }
        public void onInputDeviceRemoved(int id) {
            synchronized (inputLock) {
                controllerRevision++;
                axes.clear();
                if (id == stickDevice) clearSticks();
                if (id == buttonDevice) clearButtons();
            }
        }
    };

    public dev.opends.OpenDsHost openDs;

    @Override protected void onResume() {
        super.onResume();
        openDs.resume();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        openDs = new dev.opends.OpenDsHost(this);
        inputManager = (InputManager)getSystemService(INPUT_SERVICE);
        if (inputManager != null) inputManager.registerInputDeviceListener(devices, null);
        playFocus = createPlayFocus();
        addContentView(playFocus, new ViewGroup.LayoutParams(1, 1));
    }

    private void clearController() {
        synchronized (inputLock) {
            controllerRevision++;
            clearSticks();
            clearButtons();
        }
    }

    private void clearSticks() {
        stickX = stickY = lookX = lookY = hatX = hatY = leftTrigger = rightTrigger = 0;
        controllerAxes = controllerLookAxes = false;
        stickDevice = NO_DEVICE;
    }

    private void clearButtons() {
        controllerButtons = 0;
        dpadLeft = dpadRight = dpadUp = dpadDown = false;
        buttonDevice = NO_DEVICE;
    }

    private void useButtons(int device) {
        if (buttonDevice != NO_DEVICE && buttonDevice != device) {
            controllerRevision++;
            clearButtons();
        }
        buttonDevice = device;
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (event.isFromSource(InputDevice.SOURCE_JOYSTICK) && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            synchronized (inputLock) {
                stickDevice = event.getDeviceId();
                OpenBonkControllerAxes layout = axes.get(stickDevice);
                if (layout == null) {
                    layout = OpenBonkControllerAxes.resolve(event.getDevice(), chosenLookX, chosenLookY);
                    axes.put(stickDevice, layout);
                }
                stickX = event.getAxisValue(MotionEvent.AXIS_X);
                stickY = -event.getAxisValue(MotionEvent.AXIS_Y);
                controllerLookAxes = layout.hasLook();
                lookX = layout.chosen && invertLookX ? -layout.lookX(event) : layout.lookX(event);
                lookY = layout.chosen && invertLookY ? -layout.lookY(event) : layout.lookY(event);
                leftTrigger = layout.leftTrigger(event);
                rightTrigger = layout.rightTrigger(event);
                controllerAxes = true;
                hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X);
                hatY = -event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                if(openDs!=null && openDs.motion(event,lookX,lookY)) {
                    stickX=stickY=lookX=lookY=hatX=hatY=0;
                    return true;
                }
            }
        }
        // Preserve Unity's button and menu handling.
        return super.dispatchGenericMotionEvent(event);
    }

    /** Right stick axes picked by the player in the launcher, or NONE for automatic. */
    public void setOpenBonkRightStick(int x, int y, boolean invertX, boolean invertY) {
        synchronized (inputLock) {
            chosenLookX = x; chosenLookY = y;
            invertLookX = invertX; invertLookY = invertY;
            axes.clear();
            lookX = lookY = 0;
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean controller = event.isFromSource(InputDevice.SOURCE_GAMEPAD) || event.isFromSource(InputDevice.SOURCE_DPAD)
                || event.isFromSource(InputDevice.SOURCE_JOYSTICK);
        if (controller && openDs != null && openDs.controller(event)) return true;
        if (controller) {
            int button = code == KeyEvent.KEYCODE_BUTTON_A ? 0 : code == KeyEvent.KEYCODE_BUTTON_B ? 1
                : code == KeyEvent.KEYCODE_BUTTON_X ? 2 : code == KeyEvent.KEYCODE_BUTTON_Y ? 3
                : code == KeyEvent.KEYCODE_BUTTON_L1 ? 4 : code == KeyEvent.KEYCODE_BUTTON_R1 ? 5
                : code == KeyEvent.KEYCODE_BUTTON_L2 ? 6 : code == KeyEvent.KEYCODE_BUTTON_R2 ? 7
                : code == KeyEvent.KEYCODE_BUTTON_THUMBL ? 8 : code == KeyEvent.KEYCODE_BUTTON_THUMBR ? 9 : -1;
            if (button >= 0) synchronized (inputLock) {
                useButtons(event.getDeviceId());
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) controllerButtons |= 1 << button;
                else if (event.getAction() == KeyEvent.ACTION_UP) controllerButtons &= ~(1 << button);
            }
            if (code >= KeyEvent.KEYCODE_DPAD_UP && code <= KeyEvent.KEYCODE_DPAD_RIGHT) {
                synchronized (inputLock) {
                    useButtons(event.getDeviceId());
                    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT) dpadLeft = down;
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dpadRight = down;
                    if (code == KeyEvent.KEYCODE_DPAD_UP) dpadUp = down;
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) dpadDown = down;
                }
            }
        }
        // Play keeps its view focused after a run, and typing in a menu leaves the
        // game surface focused. Either can consume physical keys or use them to
        // move the focus, so bypass both for every press and release.
        // Leave IME input, system keys and other focused views on Android's path.
        boolean keyboard = event.isFromSource(InputDevice.SOURCE_KEYBOARD)
                && (event.getFlags() & KeyEvent.FLAG_SOFT_KEYBOARD) == 0 && !event.isSystem()
                && (playFocus != null && playFocus.hasFocus() || mSurfaceView != null && mSurfaceView.hasFocus());
        if (controller || keyboard) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) return super.onKeyDown(code, event);
            if (event.getAction() == KeyEvent.ACTION_UP) return super.onKeyUp(code, event);
        }
        return super.dispatchKeyEvent(event);
    }

    public int getOpenBonkControllerButtons() { synchronized (inputLock) { return controllerButtons; } }

    public int getOpenBonkControllerRevision() { synchronized (inputLock) { return controllerRevision; } }

    public float[] pollOpenBonkInput() {
        synchronized (inputLock) {
            float dx = dpadLeft == dpadRight ? 0 : dpadLeft ? -1 : 1;
            float dy = dpadUp == dpadDown ? 0 : dpadUp ? 1 : -1;
            float[] result = { stickX, stickY, Math.abs(dx) > Math.abs(hatX) ? dx : hatX,
                Math.abs(dy) > Math.abs(hatY) ? dy : hatY, mouseX, mouseY,
                pointerCaptured ? 1 : 0, (mouseButtons & MotionEvent.BUTTON_SECONDARY) != 0 ? 1 : 0,
                lookX, lookY, controllerAxes ? 1 : 0, controllerLookAxes ? 1 : 0, leftTrigger, rightTrigger };
            mouseX = mouseY = 0;
            return result;
        }
    }

    public void setOpenBonkPointerCapture(boolean wanted) {
        runOnUiThread(() -> { captureWanted = wanted; updatePointerCapture(); });
    }

    /**
     * The view that owns focus during a run and receives the captured mouse.
     *
     * Captured events go to the focused view, which GameActivity initially makes its
     * parent layout. Its surface is no better a choice: it is a text editor for the
     * soft keyboard, so with focus there the keyboard app can take physical keys as
     * typing before the game sees them (#81). A plain view accepts no text.
     */
    private View createPlayFocus() {
        View view = new View(this) {
            @Override public void onPointerCaptureChange(boolean captured) {
                super.onPointerCaptureChange(captured);
                synchronized (inputLock) {
                    pointerCaptured = captured;
                    mouseX = mouseY = 0;
                    mouseButtons = 0;
                }
            }

            @Override public boolean onCapturedPointerEvent(MotionEvent event) {
                synchronized (inputLock) {
                    if (!pointerCaptured) return false;
                    if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                        for (int i = 0; i < event.getHistorySize(); i++) {
                            mouseX += event.getHistoricalX(i);
                            mouseY += event.getHistoricalY(i);
                        }
                        mouseX += event.getX(); mouseY += event.getY();
                    }
                    mouseButtons = event.getButtonState();
                }
                return true;
            }
        };
        view.setFocusable(true);
        view.setFocusableInTouchMode(true);
        view.setDefaultFocusHighlightEnabled(false);
        // Without this Android would composite the whole window over the game for one empty pixel.
        view.setWillNotDraw(true);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }

    private void updatePointerCapture() {
        if (playFocus == null) return;
        boolean wanted = captureWanted && hasWindowFocus() && !isFinishing();
        if (wanted == captureRequested) return;
        captureRequested = wanted;
        if (wanted) {
            playFocus.requestFocus();
            playFocus.requestPointerCapture();
        }
        else {
            playFocus.releasePointerCapture();
            synchronized (inputLock) { mouseX = mouseY = 0; mouseButtons = 0; pointerCaptured = false; }
        }
    }

    @Override public void onTopResumedActivityChanged(boolean top) {
        super.onTopResumedActivityChanged(top);
        if (openDs!=null) openDs.topResumed(top);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) clearController();
        updatePointerCapture();
    }

    @Override protected void onPause() {
        openDs.pause();
        captureWanted = false;
        updatePointerCapture();
        clearController();
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (inputManager != null) inputManager.unregisterInputDeviceListener(devices);
        super.onDestroy();
    }

    @Override protected String updateUnityCommandLineArguments(String commandLine) {
        commandLine = dev.opends.OpenDsPlayerArguments.forDevice(Build.MANUFACTURER, Build.MODEL, commandLine);
        // The Redmi 12C (aether) was verified with Unity's Vulkan graphics jobs.
        if (!"Xiaomi".equalsIgnoreCase(Build.MANUFACTURER) || !"aether".equals(Build.DEVICE)
                || !getPackageManager().hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION)) {
            return commandLine;
        }
        if (commandLine != null && (commandLine.contains("-force-gfx-") || commandLine.contains("-force-gles"))) {
            return commandLine;
        }
        final String graphicsJobs = "-force-gfx-jobs native";
        Log.i("OpenBonk", "Enabling native graphics jobs on " + Build.DEVICE);
        return commandLine == null || commandLine.isEmpty() ? graphicsJobs : commandLine + " " + graphicsJobs;
    }

    @Override protected InputEnabledSurfaceView createSurfaceView() {
        return new InputEnabledSurfaceView(this) {
            @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() {
                // Unity's provider can call into scripting before UnityMain has initialized it.
                return menuReady ? super.getAccessibilityNodeProvider() : null;
            }

            @Override public boolean dispatchHoverEvent(MotionEvent event) {
                // Unity's accessibility delegate also runs a native hit test on hover.
                return menuReady && super.dispatchHoverEvent(event);
            }
        };
    }

    void markMenuReady() {
        runOnUiThread(() -> {
            if (menuReady || isFinishing() || isDestroyed()) return;
            menuReady = true;
            mSurfaceView.sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
        });
    }
}
