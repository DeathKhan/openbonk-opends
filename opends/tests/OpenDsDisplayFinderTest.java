// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.view.Display;

public final class OpenDsDisplayFinderTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    public static void main(String[] args) {
        check(OpenDsHost.canPresent(true, true, false, 2, -1, 0), "No panel host required");
        check(!OpenDsHost.canPresent(true, true, false, 2, 2, 0), "Yield the occupied screen");
        check(OpenDsHost.canPresent(true, true, false, 2, 3, 0), "Ignore unrelated panels");
        check(!OpenDsHost.canPresent(true, true, false, 2, -1, 2), "Never cover the game");
        check(!OpenDsHost.canPresent(true, true, true, 2, -1, 0), "Wait for panel ownership");
        check(!OpenDsHost.canPresent(false, true, false, 2, -1, 0), "Release when paused");
        check(!OpenDsHost.canPresent(true, false, false, 2, -1, 0), "Release after a run");
        OpenDsPanelFocus focus=new OpenDsPanelFocus();
        focus.top(false); focus.top(true); focus.lostWhileResumed();
        check(!focus.held(), "Transient loss can recover before the check");
        focus.top(false); focus.lostWhileResumed();
        check(focus.held() && !focus.canRequest(true,true,false,false),"Other app is still primary");
        focus.top(true);
        check(focus.held() && focus.canRequest(true,true,false,false),"Return requires a deliberate press");
        check(!focus.canRequest(true,true,false,true),"Cannot override an occupied panel");
        check(!focus.canRequest(true,true,true,false),"Cannot override an ownership check");
        check(!focus.canRequest(false,true,false,false),"No return action in the background");
        focus.released();
        check(!focus.held() && !focus.canRequest(true,true,false,false),"Confirmed release clears the hold");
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

        // Cardinal compass angle checks (0=top, 90=right, 180=bottom, 270=left)
        for(int i=0;i<4;i++)for(int step=-720;step<=720;step++) {
            float heading=step*.5f;
            float pos=OpenDsPresentation.cardinalScreenAngle(i,heading);
            check(pos>=0 && pos<360 && Math.abs((pos+heading-i*90f)%360f)<.001f,
                "Compass follows fractional headings across north");
        }
        check(OpenDsPresentation.cardinalScreenAngle(0, 0f) == 0f, "N at top when facing N");
        check(OpenDsPresentation.cardinalScreenAngle(1, 0f) == 90f, "E at right when facing N");
        check(OpenDsPresentation.cardinalScreenAngle(3, 270f) == 0f, "W at top when facing W");
        check(OpenDsPresentation.cardinalScreenAngle(0, 270f) == 90f, "N at right when facing W");
        check(OpenDsPresentation.cardinalScreenAngle(1, 270f) == 180f, "E at bottom when facing W");
        check(OpenDsPresentation.cardinalScreenAngle(2, 270f) == 270f, "S at left when facing W");

        System.out.println("OpenDsDisplayFinderTest: ALL PASSED");
    }
}
