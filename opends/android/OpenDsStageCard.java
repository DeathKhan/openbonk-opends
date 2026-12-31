// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.TextUtils;
import android.widget.Button;

/** Fixed artwork and text positions keep the three stage choices aligned. */
final class OpenDsStageCard extends Button {
    private final OpenDsSkin skin;
    private final OpenDsIcons icons;
    private final String key, name;
    private final boolean locked;
    private final Rect bounds=new Rect();
    private final RectF art=new RectF();
    private final Paint bitmapPaint=new Paint();

    OpenDsStageCard(Context context,OpenDsSkin skin,OpenDsIcons icons,String key,String name,boolean locked) {
        super(context);
        this.skin=skin;this.icons=icons;this.key=key;this.name=name;this.locked=locked;
    }
    @Override protected void onDraw(Canvas canvas) {
        android.text.TextPaint paint=getPaint();
        float size=paint.getTextSize();
        int color=paint.getColor();
        paint.setTextSize(size*18f/28f);
        paint.getTextBounds("Locked",0,6,bounds);
        float statusBaseline=getHeight()-skin.dp(12)-bounds.bottom;
        float nameBottom=statusBaseline+bounds.top-skin.dp(9);
        paint.setTextSize(size);
        paint.getTextBounds("Stage",0,5,bounds);
        float nameBaseline=nameBottom-bounds.bottom;
        float nameTop=nameBaseline+bounds.top;
        float iconSize=Math.max(skin.dp(24),Math.min(skin.dp(56),nameTop-skin.dp(24)));
        float cx=getWidth()*.5f,top=skin.dp(12);
        art.set(cx-iconSize/2,top,cx+iconSize/2,top+iconSize);
        Bitmap bitmap=icons.live(key);
        if(bitmap!=null && !bitmap.isRecycled())canvas.drawBitmap(bitmap,null,art,bitmapPaint);
        String label=TextUtils.ellipsize(name,paint,Math.max(1,getWidth()-skin.dp(20)),TextUtils.TruncateAt.END).toString();
        paint.setColor(isSelected()?OpenDsSkin.GOLD:getCurrentTextColor());
        canvas.drawText(label,cx-paint.measureText(label)/2,nameBaseline,paint);
        if(locked) {
            paint.setTextSize(size*18f/28f);paint.setColor(OpenDsSkin.MUTED);
            canvas.drawText("Locked",cx-paint.measureText("Locked")/2,statusBaseline,paint);
        }
        paint.setTextSize(size);paint.setColor(color);
    }
}
