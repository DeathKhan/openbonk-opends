// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

/** A focus change alone cannot say that the other display has become free. */
final class OpenDsPanelFocus {
    private boolean top, held;
    void top(boolean active) { top=active; }
    void lostWhileResumed() { if(!top) held=true; }
    void released() { held=false; }
    boolean held() { return held; }
    boolean canRequest(boolean resumed, boolean playing, boolean waiting, boolean reserved) {
        return held && top && resumed && playing && !waiting && !reserved;
    }
}
