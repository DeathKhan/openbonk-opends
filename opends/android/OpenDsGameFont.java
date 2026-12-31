// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.Typeface;

/** Author-distributed Alagard is available from first launch, before game import. */
public final class OpenDsGameFont {
    public static Typeface load(Context app) {
        try { return Typeface.createFromAsset(app.getAssets(),"opends/alagard.ttf"); }
        catch (RuntimeException missing) { return null; }
    }
    private OpenDsGameFont() {}
}
