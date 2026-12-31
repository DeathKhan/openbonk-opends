// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.TextView;

/** Shared type and nine-part, pixel-aligned surfaces. No bitmap borders stretched over the text. */
final class OpenDsSkin {
    static final int BACK=0xff172425, INK=0xff091210, PAPER=0xfffffcf5, MUTED=0xffacc3b9,
            GOLD=0xffffd17a, BRONZE=0xff896f54, TRIM=0xffc1a275;
    static final int NORMAL=0, NAV=1, ACTION=2, LEAVE=3, INSET=4, EDGE=5, LARGE=6, PRIMARY=7, OFFER=8, LOADING=10;
    private static final int MENU_HIGHLIGHT=0xff368679;
    final Typeface type;
    final OpenDsGameArt art;
    final float density,scale;
    OpenDsSkin(Context context,Typeface gameFont) {
        art=new OpenDsGameArt(context);
        density=context.getResources().getDisplayMetrics().density;
        // Alagard uses a taller cap height than the fallback. Match their visible size.
        scale=gameFont==null ? 1 : .81f;
        if(gameFont!=null){type=gameFont;return;}
        Typeface t;
        try { t=Typeface.createFromAsset(context.getAssets(),"opends/jersey-10.ttf"); }
        catch (RuntimeException e) { t=Typeface.DEFAULT_BOLD; }
        type=t;
    }
    int dp(float value) {return Math.round(density*value);}
    void size(TextView v,float sp) {v.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp*scale);}
    void font(TextView v, float sp, int color) {
        v.setTypeface(type);
        v.setIncludeFontPadding(false);
        size(v,sp);
        v.setTextColor(color);
        v.setShadowLayer(1,0,dp(1.4f),0xff07110e);
    }
    Face surface(int role) {return surface(role,0);}
    Face surface(int role,int color) {return new Face(role,Math.max(1,dp(1)),color);}
    void style(Button b, int role) {
        b.setBackground(surface(role));
        b.setDefaultFocusHighlightEnabled(false);
        b.setElevation(0);b.setStateListAnimator(null);
        b.setMinWidth(0);b.setMinimumWidth(0);
        b.setMinimumHeight(0);b.setMinHeight(dp(48));
        b.setGravity(Gravity.CENTER);b.setAllCaps(false);
        b.setPadding(dp(10),dp(7),dp(10),dp(9));
        b.setCompoundDrawablePadding(dp(7));
        font(b,role==LARGE || role==PRIMARY || role==LEAVE ? 29 : 24,PAPER);
        b.setTextColor(new android.content.res.ColorStateList(
            new int[][]{{-android.R.attr.state_enabled},{android.R.attr.state_selected},{}},
            new int[]{0xff92a7a0,0xfffff3bb,PAPER}));
    }

    Drawable offerArt(int color) {
        android.graphics.drawable.GradientDrawable base=new android.graphics.drawable.GradientDrawable();
        base.setColor(color);
        if(art.shine==null || art.vignette==null) {
            base.setColor((color&0x00ffffff)|0x39000000);
            base.setStroke(dp(1),color);
            return base;
        }
        // Unity's icon container draws the two texture layers below the
        // item, with the outer two source pixels left in the rarity color.
        android.graphics.drawable.BitmapDrawable shine=new android.graphics.drawable.BitmapDrawable(art.shine);
        shine.setFilterBitmap(false);
        shine.setAlpha(102);
        android.graphics.drawable.BitmapDrawable shade=new android.graphics.drawable.BitmapDrawable(art.vignette);
        shade.setColorFilter(Color.BLACK,PorterDuff.Mode.SRC_IN);
        shade.setAlpha(204);
        android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(
                new Drawable[]{base,shine,shade});
        int inset=Math.max(1,dp(1));
        layers.setLayerInset(2,inset,inset,inset,inset);
        return layers;
    }

    final class Face extends Drawable {
        private final Paint paint=new Paint();
        final int role;
        private final int pixel;
        private boolean selected,pressed,disabled,activated,menuFocus;
        private final int faceColor;
        Face(int role,int pixel,int color) { this.role=role;this.pixel=pixel;faceColor=color; }
        @Override public boolean isStateful() {return role!=EDGE && role!=INSET && role!=LOADING;}
        @Override protected boolean onStateChange(int[] attrs) {
            boolean s=false,p=false,d=true,a=false;
            for(int attr:attrs) {
                if(attr==android.R.attr.state_enabled)d=false;
                if(attr==android.R.attr.state_selected)s=true;
                if(attr==android.R.attr.state_pressed)p=true;
                if(attr==android.R.attr.state_activated)a=true;
            }
            if(s==selected && p==pressed && d==disabled && a==activated)return false;
            selected=s;pressed=p;disabled=d;activated=a;
            invalidateSelf();return true;
        }
        void showMenuFocus() {menuFocus=true;invalidateSelf();}
        private Bitmap sampledFace;
        private int paperColor;
        private int focusTint(int otherwise,Bitmap texture) {
            if(!menuFocus || !activated || disabled)return otherwise;
            int target=pressed?0xff2a7066:MENU_HIGHLIGHT;
            if(texture==null)return target;
            if(sampledFace!=texture) {
                sampledFace=texture;
                paperColor=texture.getPixel(texture.getWidth()/2,texture.getHeight()/2);
            }
            if(Color.alpha(paperColor)<128)return target;
            // The simple button's paper is darker than the ornate button's.
            // Match their visible interiors while preserving the baked shading.
            return Color.rgb(tintChannel(Color.red(target),Color.red(paperColor)),
                    tintChannel(Color.green(target),Color.green(paperColor)),
                    tintChannel(Color.blue(target),Color.blue(paperColor)));
        }
        private int tintChannel(int target,int paper) {return paper>0?Math.min(255,(target*255+paper/2)/paper):target;}
        private void rect(Canvas c,float l,float t,float r,float b,int color) {
            paint.setColor(color);c.drawRect(l,t,r,b,paint);
        }
        // Called by the panel after it has drawn all siblings. A button's own
        // display list clips at its border, which would cut off these brackets.
        void drawFocusOutside(Canvas c,Rect bounds,float travel) {
            boolean framed=art.border!=null && (role==LARGE || role==PRIMARY || role==LEAVE || role==OFFER);
            int gap=dp(framed?3:1.5f), stroke=Math.max(2,dp(2));
            float outside=gap+stroke+dp(3)*travel;
            float arm=Math.min(dp(menuFocus?14:12),Math.min(bounds.width(),bounds.height())*.28f);
            for (int i=0; i<4; i++) {
                boolean left=(i&1)==0, top=(i&2)==0;
                c.save();
                c.translate(left?bounds.left-outside:bounds.right+outside,top?bounds.top-outside:bounds.bottom+outside);
                c.scale(left?1:-1,top?1:-1);
                rect(c,0,0,arm,stroke,0xfffff4c9);
                rect(c,0,stroke,stroke,arm,0xfffff4c9);
                c.restore();
            }
        }
        private PorterDuffColorFilter tint;
        private int previous;
        private ColorFilter filter(int color) {
            if(tint==null || color!=previous) {
                previous=color;
                tint=new PorterDuffColorFilter(color,PorterDuff.Mode.MULTIPLY);
            }
            return tint;
        }
        private boolean gameSurface(Canvas c,int w,int h) {
            if (role==LOADING) {
                rect(c,0,0,w,h,BACK);
                art.nine(c,art.border,w,h,20,dp(22),null);
                return true;
            }
            if (role==EDGE || role==INSET) {
                if (art.border==null) return false;
                if(faceColor!=0 && art.offer!=null)art.nine(c,art.offer,w,h,15,dp(15),filter(faceColor));
                else rect(c,0,0,w,h,role==EDGE?BACK:faceColor!=0?faceColor:0xff1b302d);
                art.nine(c,art.border,w,h,20,dp(role==EDGE?22:16),null);
                return true;
            }
            boolean ornate=role==LARGE || role==LEAVE || role==PRIMARY || role==OFFER;
            if (role==OFFER && art.offer==null) return false;
            Bitmap face=ornate ? art.action : art.button;
            if (face==null) return false;
            int tint=role==LEAVE?0xff96473d:role==PRIMARY?0xff4271b0:role==ACTION?MENU_HIGHLIGHT:
                    ornate?0xff365250:0xff355250;
            if (selected) tint=0xff236772;
            if (role==OFFER) tint=0xff302e2e;
            if (faceColor!=0) tint=faceColor;
            if (disabled) tint=faceColor==0?0xff363634:(0xff000000|((faceColor & 0x00fefefe) >> 1));
            if (pressed) tint=0xff23565d;
            tint=focusTint(tint,role==OFFER?art.offer:face);
            if (role==OFFER && art.offer!=null) {
                art.nine(c,art.offer,w,h,15,dp(15),filter(tint));
                art.nine(c,art.border,w,h,20,dp(18),null);
            } else if (ornate) {
                art.nine(c,face,w,h,20,dp(18),filter(tint));
                art.nine(c,art.border,w,h,20,dp(18),null);
            } else art.nine(c,face,w,h,7,dp(9),filter(tint));
            return true;
        }
        @Override public void draw(Canvas c) {
            Rect b=getBounds();int w=b.width(), h=b.height(), a=pixel;
            if(w<a*10 || h<a*10) return;
            c.save();c.translate(b.left,b.top);
            if(gameSurface(c,w,h)){c.restore();return;}
            // Keep controls usable if the player supplies a different asset layout.
            // A missing texture must never flash a different ornamental frame.
            int fill=role==EDGE?BACK:role==INSET?0xff1b302d:role==LEAVE?0xff884338:
                    role==PRIMARY?0xff4279b7:role==ACTION?0xff24645f:0xff293f3c;
            if(faceColor!=0)fill=faceColor;
            if(selected)fill=0xff236772;
            if(pressed)fill=0xff18505a;
            if(disabled && role!=EDGE && role!=INSET)fill=0xff222c2b;
            fill=focusTint(fill,null);
            rect(c,0,0,w,h,fill);
            if (art.border!=null && (role==LARGE || role==LEAVE || role==PRIMARY || role==OFFER))
                art.nine(c,art.border,w,h,20,dp(18),null);
            c.restore();
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() {return PixelFormat.TRANSLUCENT;}
    }
}
