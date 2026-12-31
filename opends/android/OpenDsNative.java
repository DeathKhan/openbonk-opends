// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.graphics.Bitmap;

public final class OpenDsNative {
    static {
        System.loadLibrary("opends");
    }

    private OpenDsNative() {}

    static native int[] decodePanelTexture(byte[] etc2, int side);

    /**
     * Vertically flips RGBA8888 pixels at native pointer srcPtr into bitmap with opaque alpha.
     * Returns 0 on success.
     */
    public static native int blitRgbaFlipped(long srcPtr, int width, int height, Bitmap bitmap);
}
