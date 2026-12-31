// SPDX-License-Identifier: Apache-2.0
package org.dualkit.talk;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.database.ContentObserver;
import android.os.*;
import android.provider.Settings;

import java.util.Objects;

/**
 * Companion controls for one activity. Call attach during onCreate on the main thread.
 * Registration follows resume/pause and is released automatically at destruction.
 * Keep native controls available even when a panel is present.
 */
public final class DualKitTalk implements AutoCloseable {
    public enum Action {
        FULLSCREEN(1), PLAY_PAUSE(2), SEARCH(3), EXIT_FULLSCREEN(4);
        final int id;
        Action(int id) { this.id = id; }
    }

    /** WAITING includes a connected host that has not yet verified the foreground app. */
    public enum State { UNAVAILABLE, WAITING, HIDDEN, VISIBLE }

    /** The app's display preference for the current activity, including while its panel is covered. */
    public enum CompanionMode {
        UNAVAILABLE(0), TOP_ONLY(1), BOTH_SCREENS(2);
        final int id;
        CompanionMode(int id) { this.id = id; }
    }

    public interface Listener {
        void onAction(Action action);
        /** Only VISIBLE supplies an occupied display ID. All other states report -1. */
        default void onPanel(State state, int displayId) {}
        /** Apply the selected mode and report it back with setCompanionMode. */
        default void onCompanionModeRequested(CompanionMode mode, int displayId) {}
    }

    private static final String SERVICE = "org.dualkit.action.PANEL_V1";
    private static final int REGISTER = 1, UNREGISTER = 2, PANEL = 3, CLICK = 4, REQUEST_MODE = 5;
    private final Activity activity;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Action first, second;
    private boolean companion;
    private CompanionMode mode = CompanionMode.UNAVAILABLE;
    private int companionDisplay = -1;

    /** Allow an explicit switcher tap to return the lower display to this activity. */
    public void setCompanionPanel(boolean enabled) {
        setCompanion(enabled, CompanionMode.UNAVAILABLE, -1);
    }

    /** Offer top-only and two-screen layouts in the switcher for this secondary display. */
    public void setCompanionMode(CompanionMode mode, int displayId) {
        Objects.requireNonNull(mode);
        if (mode != CompanionMode.UNAVAILABLE && displayId < 1)
            throw new IllegalArgumentException("Choose a secondary display");
        setCompanion(mode == CompanionMode.BOTH_SCREENS, mode,
                mode == CompanionMode.UNAVAILABLE ? -1 : displayId);
    }

    private void setCompanion(boolean enabled, CompanionMode next, int screen) {
        checkMain();
        if (closed) throw new IllegalStateException("Talk is closed");
        if (companion == enabled && mode == next && companionDisplay == screen) return;
        companion = enabled;
        mode = next;
        companionDisplay = screen;
        if (connection != null) connection.send(REGISTER);
    }
    private Connection connection;
    private boolean active, closed;
    private State state;
    private int display = -1;

    private final ContentObserver keyboard = new ContentObserver(main) {
        @Override public void onChange(boolean self) {
            if (active) connect();
        }
    };

    private final Application.ActivityLifecycleCallbacks lifecycle = new Application.ActivityLifecycleCallbacks() {
        public void onActivityResumed(Activity a) {
            if (closed || active) return;
            active = true;
            a.getContentResolver().registerContentObserver(
                    Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD), false, keyboard);
            connect();
        }
        public void onActivityPaused(Activity a) { stop(); }
        public void onActivityDestroyed(Activity a) { close(); }
        public void onActivityCreated(Activity a, Bundle b) {}
        public void onActivityStarted(Activity a) {}
        public void onActivityStopped(Activity a) {}
        public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    };

    private DualKitTalk(Activity activity, Listener listener) {
        this.activity = Objects.requireNonNull(activity);
        this.listener = Objects.requireNonNull(listener);
        activity.registerActivityLifecycleCallbacks(lifecycle);
    }

    /** Attach once during onCreate. Pass no actions for display notifications alone. */
    public static DualKitTalk attach(Activity activity, Listener listener, Action... actions) {
        checkMain();
        validate(actions);
        DualKitTalk talk = new DualKitTalk(activity, listener);
        talk.setActions(actions);
        return talk;
    }

    private static void checkMain() {
        if (Looper.myLooper() != Looper.getMainLooper()) throw new IllegalStateException("Use the main thread");
    }

    private static void validate(Action[] actions) {
        if (actions.length > 2) throw new IllegalArgumentException("At most two panel actions");
        for (Action action : actions) Objects.requireNonNull(action);
    }

    /** Replace both slots in priority order. Duplicates collapse into one slot. */
    public void setActions(Action... actions) {
        checkMain();
        if (closed) throw new IllegalStateException("Talk is closed");
        validate(actions);
        Action a = actions.length > 0 ? actions[0] : null;
        Action b = actions.length > 1 && actions[1] != a ? actions[1] : null;
        if (first == a && second == b) return;
        first = a;
        second = b;
        if (connection != null) connection.send(REGISTER);
    }

    private void publish(State next, int id) {
        if (state == next && display == id) return;
        state = next;
        display = id;
        listener.onPanel(next, id);
    }

    private void connect() {
        release();
        ComponentName ime = null;
        try {
            String setting = Settings.Secure.getString(activity.getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (setting != null) ime = ComponentName.unflattenFromString(setting);
        } catch (SecurityException ignored) {}
        if (ime != null) {
            Connection candidate = new Connection();
            connection = candidate;
            boolean bound = false;
            try {
                bound = activity.bindService(new Intent(SERVICE).setPackage(ime.getPackageName()),
                        candidate, Context.BIND_AUTO_CREATE);
            } catch (SecurityException | IllegalArgumentException ignored) {}
            if (bound) {
                publish(State.WAITING, -1);
                return;
            }
            release();
        }
        publish(State.UNAVAILABLE, -1);
    }

    private final class Connection implements ServiceConnection {
        Messenger remote, reply;

        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (connection != this) return;
            Messenger channel = new Messenger(binder);
            remote = channel;
            reply = new Messenger(new Handler(Looper.getMainLooper(), msg -> {
                if (connection != this || remote != channel || !active) return true;
                if (msg.what == PANEL && (msg.arg1 == -1 || msg.arg1 > 0)) {
                    publish(msg.arg1 > 0 ? State.VISIBLE : State.HIDDEN, msg.arg1);
                } else if (msg.what == REQUEST_MODE && mode != CompanionMode.UNAVAILABLE
                        && companionDisplay == msg.arg2 && interactive()) {
                    if (msg.arg1 == CompanionMode.TOP_ONLY.id)
                        listener.onCompanionModeRequested(CompanionMode.TOP_ONLY, msg.arg2);
                    else if (msg.arg1 == CompanionMode.BOTH_SCREENS.id)
                        listener.onCompanionModeRequested(CompanionMode.BOTH_SCREENS, msg.arg2);
                } else if (msg.what == CLICK && state == State.VISIBLE && activity.hasWindowFocus() && interactive()) {
                    if (first != null && msg.arg1 == first.id) listener.onAction(first);
                    else if (second != null && msg.arg1 == second.id) listener.onAction(second);
                }
                return true;
            }));
            send(REGISTER);
        }

        void send(int type) {
            if (remote == null) return;
            Message msg = Message.obtain(null, type, first == null ? 0 : first.id, second == null ? 0 : second.id);
            // Legacy hosts ignore unknown slot IDs. Only layout listeners opt in.
            if (type == REGISTER && companion && first == null && second == null) msg.arg2 = -1;
            if (type == REGISTER && mode != CompanionMode.UNAVAILABLE) {
                msg.getData().putInt("companionMode", mode.id);
                msg.getData().putInt("companionDisplay", companionDisplay);
            }
            msg.replyTo = reply;
            try { remote.send(msg); }
            catch (RemoteException dead) { onServiceDisconnected(null); }
        }

        @Override public void onServiceDisconnected(ComponentName name) {
            remote = reply = null;
            if (connection == this) publish(State.WAITING, -1);
        }
        @Override public void onBindingDied(ComponentName name) {
            if (connection == this) connect();
        }
        @Override public void onNullBinding(ComponentName name) {
            if (connection != this) return;
            release();
            publish(State.UNAVAILABLE, -1);
        }
    }

    private boolean interactive() {
        return !activity.isFinishing() && !activity.isDestroyed()
                && activity.getSystemService(PowerManager.class).isInteractive()
                && !activity.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }

    private void release() {
        Connection old = connection;
        connection = null;
        if (old == null) return;
        old.send(UNREGISTER);
        old.remote = old.reply = null;
        try { activity.unbindService(old); }
        catch (IllegalArgumentException ignored) {} // Some Android versions never register failed binds.
    }

    private void stop() {
        if (!active) return;
        active = false;
        activity.getContentResolver().unregisterContentObserver(keyboard);
        release();
        state = null;
        display = -1;
    }

    /** Optional early teardown. A closed client cannot be reused. */
    @Override public void close() {
        checkMain();
        if (closed) return;
        closed = true;
        stop();
        activity.unregisterActivityLifecycleCallbacks(lifecycle);
    }
}
