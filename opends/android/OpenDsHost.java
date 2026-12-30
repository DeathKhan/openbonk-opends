// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Activity;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.WindowManager;
import java.util.concurrent.atomic.AtomicInteger;
import org.dualkit.talk.DualKitTalk;

public final class OpenDsHost implements DisplayManager.DisplayListener, OpenDsPresentation.ActionListener {
    private final Activity game;
    private final DisplayManager screens;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicInteger command = new AtomicInteger();
    private volatile OpenDsPresentation map;
    private boolean foreground, playing, waiting;
    private int reserved = -1;

    public OpenDsHost(Activity activity) {
        game = activity;
        screens = game.getSystemService(DisplayManager.class);
        if (Build.VERSION.SDK_INT >= 29) observePanel();
    }

    private final Runnable fallback = () -> {
        waiting = false;
        reconcile();
    };

    private void observePanel() {
        DualKitTalk.attach(game, new DualKitTalk.Listener() {
            @Override public void onAction(DualKitTalk.Action action) {}
            @Override public void onPanel(DualKitTalk.State state, int id) {
                ui.removeCallbacks(fallback);
                waiting = state == DualKitTalk.State.WAITING;
                reserved = id;
                if (waiting) ui.postDelayed(fallback, 600);
                reconcile();
            }
        });
    }

    public void resume() {
        if (foreground || screens == null) return;
        foreground = true;
        screens.registerDisplayListener(this, ui);
        reconcile();
    }

    public void pause() {
        if (!foreground) return;
        foreground = false;
        screens.unregisterDisplayListener(this);
        ui.removeCallbacks(fallback);
        waiting = false;
        reserved = -1;
        dismiss();
    }

    // Called by Unity when entering or leaving a run.
    public void setPlaying(boolean value) {
        ui.post(() -> { playing = value; reconcile(); });
    }

    static boolean canPresent(boolean active, boolean playing, boolean waiting, int panel, int occupied, int gameId) {
        return active && playing && !waiting && panel > 0 && panel != occupied && panel != gameId;
    }

    private void reconcile() {
        Display target = foreground && playing ? OpenDsDisplayFinder.findSecondaryDisplay(game) : null;
        int current = game.getWindowManager().getDefaultDisplay().getDisplayId();
        if (target == null || game.isFinishing() || game.isDestroyed()
                || !canPresent(foreground, playing, waiting, target.getDisplayId(), reserved, current)) {
            dismiss();
            return;
        }
        if (map != null && map.isShowing() && map.getDisplay().getDisplayId() == target.getDisplayId()) return;
        dismiss();
        OpenDsPresentation next = new OpenDsPresentation(game, target, this);
        next.setOnDismissListener(d -> { if (map == next) { map = null; command.set(0); } });
        try {
            next.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            next.show();
            map = next;
        } catch (WindowManager.InvalidDisplayException | WindowManager.BadTokenException | SecurityException unavailable) {
            // A panel can disappear or become private between discovery and show().
        }
    }

    private void dismiss() {
        OpenDsPresentation old = map;
        map = null;
        command.set(0);
        if (old != null) old.dismiss();
    }

    public boolean wantsFrames() {
        OpenDsPresentation current = map;
        return current != null && current.mapVisible;
    }

    public void publish(String scene, String nearby, String run, String gear, String[] labels, int[] actions) {
        OpenDsPresentation current = map;
        if (current == null) return;
        ui.post(() -> {
            if (map == current) current.pages.update(scene, nearby, run, gear, labels, actions);
        });
    }

    public void onChoice(int token) {
        if (map != null && token > 3) command.compareAndSet(0, token);
    }
    public boolean isPresenting() { return map != null; }
    public int takeCommand() { return command.getAndSet(0); }
    public void onZoomIn() { if (map != null) map.zoomBy(1); }
    public void onZoomOut() { if (map != null) map.zoomBy(-1); }
    public void onTogglePause() { if (map != null) command.set(3); }
    public void onDisplayAdded(int id) { reconcile(); }
    public void onDisplayRemoved(int id) { reconcile(); }
    public void onDisplayChanged(int id) { reconcile(); }

    public void submit(long pixels, int width, int height, float yaw) {
        OpenDsPresentation current = map;
        if (current == null || width <= 0 || height <= 0 || width > 4096 || height > 4096) return;
        if (OpenDsNative.blitRgbaFlipped(pixels, width, height, current.ensureBitmap(width, height)) != 0) return;
        current.setHeadingDegrees(yaw);
        if (current == map) current.presentFrame();
    }
}
