// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.view.Display;

public final class OpenDsDisplayFinderTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        int duoFlags = OpenDsDisplayFinder.FLAG_TRUSTED | Display.FLAG_PRESENTATION;
        check(OpenDsDisplayFinder.isRetroidDuoPanel(2, "Built-in Screen#2", duoFlags),
            "Should match Retroid Pocket Duo Lite Plus panel");
        check(!OpenDsDisplayFinder.isRetroidDuoPanel(0, "Built-in Screen#2", duoFlags),
            "Must reject default display");
        check(!OpenDsDisplayFinder.isRetroidDuoPanel(2, "Built-in Screen#2", duoFlags | Display.FLAG_PRIVATE),
            "Must reject private displays");
        check(OpenDsDisplayFinder.isAynThorPanel(2, "Screen-2", Display.FLAG_PRESENTATION),
            "Should match AYN Thor panel");
        check(OpenDsDisplayFinder.scoreDisplay(2, "Built-in Screen#2", duoFlags, true) == 100,
            "Duo panel should get highest priority score");
        check(OpenDsDisplayFinder.scoreDisplay(2, "Screen-2", Display.FLAG_PRESENTATION, true) == 90,
            "Thor panel should score 90");
        check(OpenDsDisplayFinder.scoreDisplay(2, "Built-in Screen#2", duoFlags, false) == 0,
            "Invalid display must score 0");
        System.out.println("OpenDsDisplayFinderTest: ALL PASSED");
    }
}
