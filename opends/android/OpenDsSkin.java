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
    static final int NORMAL=0, NAV=1, ACTION=2, LEAVE=3, INSET=4, EDGE=5, LARGE=6, PRIMARY=7, OFFER=8, PLAY=9;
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
        font(b,role==LARGE || role==PLAY || role==PRIMARY || role==LEAVE ? 29 : 24,PAPER);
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
        private boolean selected,pressed,disabled,focused;
        private final int faceColor;
        Face(int role,int pixel,int color) { this.role=role;this.pixel=pixel;faceColor=color; }
        @Override public boolean isStateful() {return role!=EDGE && role!=INSET;}
        @Override protected boolean onStateChange(int[] attrs) {
            boolean s=false,p=false,d=true,f=false;
            for(int attr:attrs) {
                if(attr==android.R.attr.state_enabled)d=false;
                if(attr==android.R.attr.state_selected)s=true;
                if(attr==android.R.attr.state_pressed)p=true;
                if(attr==android.R.attr.state_focused || attr==android.R.attr.state_activated)f=true;
            }
            if(s==selected && p==pressed && d==disabled && f==focused)return false;
            selected=s;pressed=p;disabled=d;focused=f;
            invalidateSelf();return true;
        }
        private void rect(Canvas c,float l,float t,float r,float b,int color) {
            paint.setColor(color);c.drawRect(l,t,r,b,paint);
        }
        private void slab(Canvas c,int w,int h,int x,int y,int z,int cut,int color) {
            int a=pixel;
            rect(c,x+cut,y,w-x-cut,h-z,color);
            rect(c,x+a,y+a,w-x-a,h-z-a,color);
            rect(c,x,y+cut,w-x,h-z-cut,color);
        }
        private void corner(Canvas c,int x,int y,int dx,int dy) {
            c.save();c.translate(x,y);c.scale(dx*pixel,dy*pixel);
            rect(c,1,1,9,9,INK);rect(c,2,2,8,8,BRONZE);
            rect(c,2,2,8,3,TRIM);rect(c,2,2,3,8,TRIM);
            rect(c,4,4,7,7,INK);rect(c,4,4,6,6,GOLD);
            c.restore();
        }
        private void focusCorners(Canvas c,int w,int h) {
            if(!focused || disabled)return;
            float inset=pixel, arm=Math.min(12*pixel, Math.min(w,h)*.25f), stroke=2*pixel;
            for (int i=0; i<4; i++) {
                boolean left=(i&1)==0, top=(i&2)==0;
                c.save();
                c.translate(left?0:w,top?0:h);
                c.scale(left?1:-1,top?1:-1);
                rect(c,inset,inset,inset+arm,inset+stroke,0xfffff4c9);
                rect(c,inset,inset+stroke,inset+stroke,inset+arm,0xfffff4c9);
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
            if (role==EDGE || role==INSET) {
                if (art.border==null) return false;
                if(faceColor!=0 && art.offer!=null)art.nine(c,art.offer,w,h,15,dp(15),filter(faceColor));
                else rect(c,0,0,w,h,role==EDGE?BACK:faceColor!=0?faceColor:0xff1b302d);
                art.nine(c,art.border,w,h,20,dp(role==EDGE?22:16),null);
                return true;
            }
            boolean ornate=role==LARGE || role==LEAVE || role==PRIMARY || role==OFFER || role==PLAY;
            Bitmap face=ornate ? art.action : art.button;
            if (face==null) return false;
            int tint=role==LEAVE?0xff96473d:role==PRIMARY?0xff4271b0:(role==ACTION || role==PLAY)?0xff368679:
                    ornate?0xff365250:0xff355250;
            if (selected) tint=0xff236772;
            if (role==OFFER) tint=0xff302e2e;
            if (faceColor!=0) tint=faceColor;
            if (disabled) tint=faceColor==0?0xff363634:(0xff000000|((faceColor & 0x00fefefe) >> 1));
            if (pressed) tint=0xff23565d;
            if (role==OFFER && art.offer!=null) {
                art.nine(c,art.offer,w,h,15,dp(15),filter(tint));
                art.nine(c,art.border,w,h,20,dp(18),null);
            } else if (ornate) {
                art.nine(c,face,w,h,20,dp(18),filter(tint));
                art.nine(c,art.border,w,h,20,dp(18),null);
            } else art.nine(c,face,w,h,7,dp(9),filter(tint));
            focusCorners(c,w,h);
            return true;
        }
        @Override public void draw(Canvas c) {
            Rect b=getBounds();int w=b.width(), h=b.height(), a=pixel;
            if(w<a*10 || h<a*10) return;
            c.save();c.translate(b.left,b.top);
            if(gameSurface(c,w,h)){c.restore();return;}
            if(role==EDGE || role==INSET) {
                int face=role==EDGE?BACK:faceColor!=0?faceColor:0xff1b302d;
                rect(c,0,0,w,h,INK);slab(c,w,h,a,a,a,3*a,role==EDGE?TRIM:0xff635e4d);
                slab(c,w,h,2*a,2*a,2*a,2*a,role==EDGE?0xff655644:face);
                slab(c,w,h,3*a,3*a,3*a,a,face);
            } else {
                int color=role==LEAVE?0xff884338:role==NAV?0xff22434a:
                        role==PRIMARY?0xff4279b7:role==LARGE?0xff304d49:(role==ACTION || role==PLAY)?0xff24645f:0xff293f3c;
                if(selected)color=0xff236772;
                if(faceColor!=0)color=faceColor;
                if(disabled)color=0xff222c2b;
                if(pressed)color=0xff18505a;
                int y=pressed?2*a:0;
                int shadow=pressed?2*a:4*a;
                slab(c,w,h,0,y,0,5*a,0xff070f0e);
                slab(c,w,h,a,y+a,a,4*a,0xff101c1b);
                slab(c,w,h,a,y+a,shadow,4*a,selected?0xff62b3b0:
                    (role==LARGE || role==PLAY)?0xffa08b6b:role==LEAVE?0xffb26a57:disabled?0xff38413e:0xff49625a);
                slab(c,w,h,2*a,y+2*a,shadow+a,3*a,color);
                if (!disabled&&!pressed)rect(c,5*a,2*a,w-5*a,3*a,0x24f7ffff);
            }
            if(role==EDGE || role==LARGE || role==LEAVE || role==PLAY || role==PRIMARY || selected) {
                corner(c,0,0,1,1);corner(c,w,0,-1,1);
                corner(c,w,h,-1,-1);corner(c,0,h,1,-1);
            }
            focusCorners(c,w,h);
            c.restore();
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() {return PixelFormat.TRANSLUCENT;}
    }
}
