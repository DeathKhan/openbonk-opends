// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.*;
import java.io.IOException;
import java.io.InputStream;

/** Textures from the player's own game export. A standalone panel can run without any of them. */
final class OpenDsGameArt {
    Bitmap ring, button, action, border, frame, offer, shine, vignette;
    private final Paint bitmapPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect source=new Rect(), target=new Rect();

    OpenDsGameArt(Context context) {
        ring=load(context,"MinimapBorder");
        button=load(context,"MyButtonNew");
        action=load(context,"MyButton");
        border=load(context,"BorderOnly");
        frame=load(context,"BorderWindow");
        offer=load(context,"MyButtonOverlay");
        shine=load(context,"ShinePixel");
        vignette=load(context,"Vignette2",8);
    }
    boolean accept(String name, Bitmap image) {
        if (name == null || image == null) return false;
        switch (name) {
            case "MinimapBorder": ring = image; return true;
            case "MyButtonNew": button = image; return true;
            case "MyButton": action = image; return true;
            case "BorderOnly": border = image; return true;
            case "BorderWindow": frame = image; return true;
            case "MyButtonOverlay": offer = image; return true;
            case "ShinePixel": shine = image; return true;
            case "Vignette2": vignette = image; return true;
            default: return false;
        }
    }
    private static Bitmap load(Context context,String name) {
        return load(context,name,1);
    }
    private static Bitmap load(Context context,String name,int sample) {
        try (InputStream in=context.getAssets().open("opends/game/"+name+".png")) {
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=sample;
            return BitmapFactory.decodeStream(in,null,options);
        } catch (IOException missing) { return null; }
    }

    // Scale the interior separately so both the pixels and the corner ornaments stay square.
    void nine(Canvas c,Bitmap texture,int width,int height,int edge,int pixels,ColorFilter tint) {
        if(texture==null)return;
        int corner=Math.min(pixels,Math.min(width,height)/2);
        bitmapPaint.setColorFilter(tint);
        int w=texture.getWidth(),h=texture.getHeight();
        for(int y=0;y<3;y++) for(int x=0;x<3;x++) {
            source.set(x==0?0:x==1?edge:w-edge, y==0?0:y==1?edge:h-edge,
                    x==0?edge:x==1?w-edge:w, y==0?edge:y==1?h-edge:h);
            target.set(x==0?0:x==1?corner:width-corner, y==0?0:y==1?corner:height-corner,
                    x==0?corner:x==1?width-corner:width,y==0?corner:y==1?height-corner:height);
            c.drawBitmap(texture,source,target,bitmapPaint);
        }
        bitmapPaint.setColorFilter(null);
    }
}
