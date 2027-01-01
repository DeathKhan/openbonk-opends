// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.view.Display;
import java.util.Locale;

/**
 * Finds the built-in secondary touchscreen on dual-screen Android handhelds
 * (Retroid Pocket Duo Lite Plus, AYN Thor, Anbernic RG DS, and generic presentation panels).
 */
public final class OpenDsDisplayFinder {
    // android.view.Display.FLAG_TRUSTED (hidden API constant)
    public static final int FLAG_TRUSTED = 1 << 7;

    private OpenDsDisplayFinder() {}

    /** True on Anbernic RG DS / RK3568 dual-screen Android handhelds (stock Android 14 or GammaOS). */
    public static boolean isAnbernicRgDs() {
        String fingerprint = (
            safe(Build.MANUFACTURER) + " " + safe(Build.BRAND) + " " +
            safe(Build.MODEL) + " " + safe(Build.DEVICE) + " " +
            safe(Build.PRODUCT) + " " + safe(Build.HARDWARE) + " " + safe(Build.BOARD)
        ).toLowerCase(Locale.ROOT);
        if (fingerprint.contains("rg ds") || fingerprint.contains("rg_ds") || fingerprint.contains("rgds")) return true;
        return fingerprint.contains("anbernic") && fingerprint.contains("rk3568");
    }

    private static String safe(String s) { return s == null ? "" : s; }

    public static boolean isRetroidDuoPanel(int displayId, String name, int flags) {
        int required = FLAG_TRUSTED | Display.FLAG_PRESENTATION;
        return displayId != Display.DEFAULT_DISPLAY
            && "Built-in Screen#2".equals(name)
            && (flags & (required | Display.FLAG_PRIVATE)) == required;
    }

    public static boolean isAynThorPanel(int displayId, String name, int flags) {
        return displayId != Display.DEFAULT_DISPLAY
            && "Screen-2".equals(name)
            && (flags & Display.FLAG_PRIVATE) == 0;
    }

    public static boolean isGenericPresentationPanel(int displayId, int flags) {
        return displayId != Display.DEFAULT_DISPLAY
            && (flags & Display.FLAG_PRESENTATION) != 0
            && (flags & Display.FLAG_PRIVATE) == 0;
    }

    /**
     * Returns a priority score (higher is better), or 0 if not a usable secondary display.
     */
    public static int scoreDisplay(int displayId, String name, int flags, boolean valid) {
        if (!valid) return 0;
        if (isRetroidDuoPanel(displayId, name, flags)) return 100;
        if (isAynThorPanel(displayId, name, flags)) return 90;
        if (isGenericPresentationPanel(displayId, flags)) return 50;
        return 0;
    }

    public static Display findSecondaryDisplay(Context context) {
        return findSecondaryDisplay(context, null);
    }

    public static Display findSecondaryDisplay(Context context, String selection) {
        if ("single".equals(selection)) return null;
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) return null;

        Display best = null;
        int bestScore = 0;
        for (Display d : dm.getDisplays()) {
            if (d == null) continue;
            int score = scoreDisplay(d.getDisplayId(), d.getName(), d.getFlags(), d.isValid());
            if (selection != null && !selection.isEmpty() && !"auto".equals(selection)) {
                if (score > 0 && selection.equals(d.getName())) return d;
                continue;
            }
            // Generic presentations may be projectors or remote cast targets. Require opt-in
            // unless we know this device is a built-in dual-screen handheld like Anbernic RG DS.
            int minAutoScore = isAnbernicRgDs() ? 50 : 51;
            if (score >= minAutoScore && score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }
}
