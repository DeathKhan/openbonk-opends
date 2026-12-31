// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.graphics.*;

/** Static compass metalwork and reusable map brushes. All coordinates are in the map view. */
final class OpenDsDial {
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pixels=new Paint();
    private final Paint badges=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint routeLine=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final OpenDsIcons icons;
    private Bitmap gameRing;
    void setBorder(Bitmap image) {
        gameRing=image;
        vignette=metal=null;
    }
    private final Paint rimPaint=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rimBounds=new RectF();
    private final RectF marker=new RectF();
    private final float[] badgeX=new float[OpenDsRoute.LIMIT], badgeY=new float[OpenDsRoute.LIMIT];
    private int visibleBadges;
    private final Path point=new Path();
    private Shader metal, vignette;
    private float unit,r,centerX,centerY;
    private int iconSize;
    private static final String[] NUM={"1","2","3","4","5","6"};
    OpenDsDial(OpenDsSkin skin,OpenDsIcons icons) {
        this.icons=icons;
        gameRing=skin.art.ring;
        badges.setTypeface(skin.type);badges.setTextAlign(Paint.Align.CENTER);
        routeLine.setColor(0xddffce75);routeLine.setStrokeCap(Paint.Cap.ROUND);
    }
    void size(float cx,float cy,float u) {
        unit=u; r=u*OpenDsCompass.RIM; centerX=cx; centerY=cy;
        if(gameRing==null) metal=new LinearGradient(cx-r*.6f,cy-r,cx+r*.55f,cy+r,
                new int[]{0xffe5cc9f,0xff927558,0xff604d3d,0xffb09370},new float[]{0,.43f,.64f,1},Shader.TileMode.CLAMP);
        if(gameRing==null) vignette=new RadialGradient(cx,cy,r,new int[]{0,0,0x22010409,0x9c010508},
                new float[]{0,.6f,.85f,1},Shader.TileMode.CLAMP);
        point.rewind();point.moveTo(-u*.087f,-r+.004f*u);
        point.lineTo(0,-r-.062f*u);point.lineTo(u*.087f,-r+.004f*u);point.close();
        iconSize=Math.max(16,Math.round(.113f*u));
        routeLine.setStrokeWidth(Math.max(1,u*.008f));
        routeLine.setPathEffect(new DashPathEffect(new float[]{u*.009f,u*.024f},0));
    }
    void shade(Canvas c,float x,float y) {
        if (vignette==null) return;
        brush.setShader(vignette);brush.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,brush);
        brush.setShader(null);
    }
    void line(Canvas c,float x,float y,float a,float b,float scale) {
        // End outside the two icons so even a short leg keeps both sprites readable.
        float length=(float)Math.hypot(a-x,b-y), margin=unit*.080f*scale;
        if (length<=2*margin) return;
        float dx=(a-x)*margin/length, dy=(b-y)*margin/length;
        c.drawLine(x+dx,y+dy,a-dx,b-dy,routeLine);
    }
    void ring(Canvas c,float x,float y,float heading) {
        if (gameRing!=null) {
            // There are 112 px from the centre to the circular edge in the 256 px game texture.
            float half=r*128f/112f;
            rimBounds.set(x-half,y-half,x+half,y+half);
            c.save();
            c.rotate(-heading,x,y);
            c.drawBitmap(gameRing,null,rimBounds,rimPaint);
            c.restore();
            return;
        }
        brush.setStyle(Paint.Style.STROKE);
        brush.setStrokeWidth(unit*.046f);brush.setColor(0xff070e10);c.drawCircle(x,y,r,brush);
        brush.setStrokeWidth(unit*.032f);brush.setShader(metal);c.drawCircle(x,y,r,brush);
        brush.setShader(null);
        brush.setStrokeWidth(unit*.006f);brush.setColor(0x80ffdfb3);c.drawCircle(x,y,r-.008f*unit,brush);
        c.save();c.translate(x,y);c.rotate(-heading);
        for(int n=0;n<32;n++){
            if(n%8==0){
                brush.setStyle(Paint.Style.FILL_AND_STROKE);brush.setStrokeWidth(unit*.018f);
                brush.setColor(0xff081411);c.drawPath(point,brush);
                brush.setStyle(Paint.Style.FILL);brush.setColor(n==0?0xffdbad67:0xff96795e);c.drawPath(point,brush);
                brush.setColor(n==0?0xff844323:0xff493b30);c.drawCircle(0,-r-unit*.018f,unit*.014f,brush);
                brush.setColor(n==0?0xffffe297:0xffd7bc8b);c.drawCircle(0,-r-unit*.021f,unit*.009f,brush);
            }else{
                brush.setColor(0x9f332a21);brush.setStrokeWidth(unit*.006f);
                c.drawLine(0,-r-unit*.013f,0,-r+unit*(n%4==0?.012f:.001f),brush);
            }
            c.rotate(11.25f);
        }
        c.restore();
    }
    void pin(Canvas c,float x,float y,String kind,float scale,int stop,boolean overview,float zoom) {
        int color=stop==0 ? OpenDsSkin.GOLD : stop<0 ? OpenDsSkin.PAPER : 0xff8bb7af;
        float radius=unit*.076f*(overview ? scale : Math.max(scale,zoom));
        if (overview) {
            float half=iconSize*scale*.5f;
            marker.set(x-half,y-half,x+half,y+half);
            c.drawBitmap(icons.symbol(kind),null,marker,pixels);
        }
        if (!overview || stop>=0) {
            // Outline the native sprite. Keep the centre transparent, even when zoomed.
            brush.setStyle(Paint.Style.STROKE);
            brush.setStrokeWidth(unit*.016f);
            brush.setColor(OpenDsSkin.INK);
            c.drawCircle(x,y,radius,brush);
            brush.setStrokeWidth(unit*.008f);
            brush.setColor(color);
            c.drawCircle(x,y,radius,brush);
        }
        if (stop>=0 && stop<NUM.length) {
            float dx=x-centerX,dy=y-centerY;
            if (dx*dx+dy*dy>r*r) return;
            double angle=OpenDsCompass.badgeAngle(dx,dy,radius,r-unit*(.048f*scale+.02f));
            badgeX[stop]=x+radius*(float)Math.cos(angle);
            badgeY[stop]=y+radius*(float)Math.sin(angle);
            visibleBadges|=1<<stop;
        }
    }
    // The game's rim contains a dark vignette. Keep route numbers above it.
    void drawBadges(Canvas c,float scale) {
        for(int stop=NUM.length-1;stop>=0;stop--) {
            if ((visibleBadges & (1<<stop))==0) continue;
            float a=badgeX[stop], b=badgeY[stop];
            brush.setStyle(Paint.Style.FILL);
            brush.setColor(OpenDsSkin.INK);
            c.drawCircle(a,b,unit*.048f*scale,brush);
            brush.setColor(stop==0?OpenDsSkin.GOLD:OpenDsSkin.PAPER);
            c.drawCircle(a,b,unit*.041f*scale,brush);
            badges.setTextSize(unit*.077f*scale);
            badges.setColor(OpenDsSkin.INK);
            c.drawText(NUM[stop],a,b+unit*.023f*scale,badges);
        }
        visibleBadges=0;
    }
}
