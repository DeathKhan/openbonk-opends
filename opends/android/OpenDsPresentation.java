// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Presentation;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Android's render thread composites the map. Unity only supplies a bounded pixel copy. */
public final class OpenDsPresentation extends Presentation {
    public interface ActionListener {
        void onTogglePause();
        void onChoice(int token);
        default void onUiSfx(int kind) {}
    }

    private final OpenDsRoute route;
    private final OpenDsHistory history;
    private final ActionListener listener;
    private final AtomicBoolean pending = new AtomicBoolean();
    private volatile Bitmap bitmap;
    private float heading,sourceHeading,coverage=1;
    private float originX,originZ,extent,facing,world,playerX,playerZ;
    private boolean overview;
    private Bitmap fog;
    private final int[] shade = new int[4096];
    void exploration(float size, byte[] cells) {
        world=size;
        if (cells==null) { fog=null; view.invalidate(); return; }
        if (fog==null) fog=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        for(int i=0;i<cells.length;i++) {
            // The game publishes revelation from south to north. Android rows run north to south.
            int a=255-(cells[i]&255);
            shade[(63-i/64)*64+i%64]=(a<<24)|0x0c1014;
        }
        fog.setPixels(shade,0,64,0,0,64,64);
        view.invalidate();
    }
    void combat(float[] positions,String[] labels,int[] stats) {
        view.hud.sample.accept(positions,labels,stats);
        route.boss(view.hud.sample.bosses()>0);
        view.invalidate();
    }
    void clearCombat() {
        view.hud.sample.clear();
        route.boss(false);
        view.invalidate();
    }
    volatile boolean mapVisible, drawn;
    private volatile Bitmap displayed;

    void setBorder(Bitmap image) {
        view.dial.setBorder(image);
        view.invalidate();
    }
    void setSkinArt(String name, Bitmap image) {
        if (skin != null && skin.art.accept(name, image)) {
            if (view != null) invalidateTree(view.getRootView());
        }
    }
    private static void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateTree(g.getChildAt(i));
        }
    }
    void resetMapFrame() {
        bitmap=null;
        displayed=null;
        drawn=false;
        pending.set(false);
        view.postInvalidateOnAnimation();
    }
    boolean hasCurrentFrame() {
        Bitmap current=bitmap;
        return current!=null && current==displayed && mapVisible && drawn;
    }
    final OpenDsIcons icons;
    private final Typeface gameFont;
    private OpenDsSkin skin;
    private MapView view;
    OpenDsPages pages;

    OpenDsPresentation(Context context, Display screen, ActionListener listener,
                      OpenDsRoute route, OpenDsHistory history, Typeface gameFont) {
        this(context,screen,listener,route,history,gameFont,new OpenDsIcons());
    }
    OpenDsPresentation(Context context, Display screen, ActionListener listener,
                       OpenDsRoute route, OpenDsHistory history, Typeface gameFont, OpenDsIcons icons) {
        super(context, screen);
        this.icons=icons;
        this.gameFont=gameFont;
        this.listener = listener;
        this.route = route;
        this.history = history;
    }

    public static float cardinalScreenAngle(int cardinalIndex, float yawDegrees) {
        float deg = (cardinalIndex * 90f - yawDegrees) % 360f;
        return deg < 0f ? deg + 360f : deg;
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(createPanel());
        // The game normally owns input. Let only the build-name editor take IME focus.
        pages.keyboardFocus=editing->{
            Window window=getWindow();
            if(window==null || !isShowing())return;
            if(editing)window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            else window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        };
    }

    // The Arch preview attaches the same view hierarchy to its single display.
    OpenDsPages createPanel() {
        skin=new OpenDsSkin(getContext(),gameFont);
        view = new MapView(getContext());
        pages = new OpenDsPages(getContext(), view, listener, route, history, skin, icons, visible -> {
            mapVisible = visible;
            if (!visible) { drawn = false; pending.set(false); }
        });
        return pages;
    }
    // The linear Unity project reads back raw RGBA bytes. Let Android convert those
    // colors while compositing, instead of treating dark explored cells as sRGB black.
    static Bitmap mapBuffer(int width, int height) {
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888, false,
                ColorSpace.get(ColorSpace.Named.LINEAR_SRGB));
    }

    void submit(long pixels,int w,int h,float angle,float x,float z,float radius,float yaw,
                float px,float pz,boolean wide,float span) {
        if (!mapVisible || !pending.compareAndSet(false, true)) return;
        Bitmap target = bitmap;
        if (target == null || w != target.getWidth() || h != target.getHeight())
            target = mapBuffer(w, h);
        synchronized (target) {
            if (OpenDsNative.blitRgbaFlipped(pixels, w, h, target) != 0) {
                pending.set(false);
                return;
            }
            showFrame(target,angle,x,z,radius,yaw,px,pz,wide,span);
        }
    }

    // Unity holds target's monitor during writes. A replay supplies an immutable snapshot.
    void showFrame(Bitmap target,float angle,float x,float z,float radius,float yaw,
                   float px,float pz,boolean wide) {
        showFrame(target,angle,x,z,radius,yaw,px,pz,wide,1);
    }
    void showFrame(Bitmap target,float angle,float x,float z,float radius,float yaw,
                   float px,float pz,boolean wide,float span) {
        sourceHeading=angle;coverage=span;originX=x;originZ=z;extent=radius;facing=yaw;
        playerX=px;playerZ=pz;overview=wide;
        bitmap=target;
        view.postInvalidateOnAnimation();
    }

    // A second consumer can sample the same vsync as the map, before either view draws.
    float frameZoom() { return view.frameZoom(); }

    final class MapView extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final OpenDsDial dial=new OpenDsDial(skin,icons);
        private final OpenDsCombatHud hud=new OpenDsCombatHud(skin);
        private int banner;
        private final Rect glyphBounds=new Rect();
        private final RectF area = new RectF();
        private final Path circle = new Path(), arrow = new Path(), keepClear = new Path();
        private final String[] directions = {"N","E","S","W"};
        private final Paint letters = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        private final float[] inkX = new float[4], inkY = new float[4];
        private final GestureDetector drag;
        private final ScaleGestureDetector pinch;
        private float cx, cy, radius;
        private boolean scaling;
        private float drawnZoom=1,smoothZoom=1;
        private long previousTime;
        private float requestedZoom=1;
        private String destination = "", destinationName;
        private float destinationSize, destinationUnit;
        private int destinationWidth;
        private int distance, lastId;

        MapView(Context context) {
            super(context);
            setContentDescription("Map. Pinch to zoom, drag to pan, hold to add a waypoint, double tap to recenter.");
            fill.setTextAlign(Paint.Align.CENTER);
            fill.setTypeface(skin.type);
            letters.setShadowLayer(2,1,2,0xff060c0b);
            arrow.moveTo(0,-1); arrow.lineTo(.72f,.82f); arrow.lineTo(0,.46f); arrow.lineTo(-.72f,.82f); arrow.close();
            drag = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                public boolean onDown(MotionEvent e) { return true; }
                public boolean onDoubleTap(MotionEvent e) { route.recenter(); invalidate(); return true; }
                public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                    if (!scaling && radius > 0) { route.pan(-dx/(2*radius), -dy/(2*radius)); invalidate(); }
                    return true;
                }
                public void onLongPress(MotionEvent e) {
                    if (scaling || route.radius<=0 || extent<=0 || radius<=0 ||
                            Math.hypot(e.getX()-cx,e.getY()-cy)>radius) return;
                    // Undo the zoom, pan and camera rotation used by project().
                    float scale=extent/(radius*drawnZoom);
                    float u=(e.getX()-cx-2*radius*route.panX)*scale;
                    float v=(cy+2*radius*route.panY-e.getY())*scale;
                    double angle=Math.toRadians(heading);
                    float wx=originX+(float)(u*Math.cos(angle)+v*Math.sin(angle));
                    float wz=originZ+(float)(v*Math.cos(angle)-u*Math.sin(angle));
                    if (OpenDsRoute.inWorld(wx,wz,world) && route.pin(wx,wz)) {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        invalidate();
                    }
                }
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (route.radius <= 0) return true;
                    float tolerance = 30 * getResources().getDisplayMetrics().density;
                    int hit = 0;
                    boolean found = false;
                    for (OpenDsRoute.Place p : route.known.values()) {
                        if (!route.matches(p) && !route.stops.contains(p.id)) continue;
                        project(p);
                        if (Math.hypot(sx-cx,sy-cy) > radius) continue;
                        float d = (float)Math.hypot(e.getX()-sx,e.getY()-sy);
                        if (d < tolerance) { tolerance=d; hit=p.id; found=true; }
                    }
                    if (found) { route.toggle(hit); invalidate(); }
                    return true;
                }
            });
            pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                public void onScaleEnd(ScaleGestureDetector detector) {
                    if(!route.overview)route.savePreferences();
                }
                public boolean onScale(ScaleGestureDetector detector) {
                    route.zoomTo(route.zoom * detector.getScaleFactor());
                    invalidate(); return true;
                }
            });
        }

        @Override protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            resizeDial(w,h,route.bossBars ? hud.reservedHeight(h) : 0);
        }
        private void resizeDial(int w,int h,int reserved) {
            banner=reserved;
            cx=w*.5f; cy=(h+reserved)*.5f;
            float half=Math.min(w,h-reserved)*.5f;
            Rect ink=glyphBounds;
            dial.size(cx,cy,half);
            letters.setTypeface(skin.type);
            letters.setTextSize(half*OpenDsCompass.LABEL);
            float fit=1;
            for (String glyph : directions) {
                letters.getTextBounds(glyph,0,1,ink);
                fit=Math.min(fit,OpenDsCompass.scale(half,ink.width(),ink.height()));
            }
            letters.setTextSize(letters.getTextSize()*fit);
            for(int i=0;i<4;i++) {
                letters.getTextBounds(directions[i],0,1,ink);
                inkX[i]=ink.exactCenterX();
                inkY[i]=ink.exactCenterY();
            }
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked()==MotionEvent.ACTION_DOWN) scaling=false;
            if (e.getPointerCount()>1) scaling=true;
            pinch.onTouchEvent(e);
            if (!scaling) drag.onTouchEvent(e);
            return true;
        }
        private final RectF fogArea=new RectF();
        private float sx, sy;
        private void project(OpenDsRoute.Place p) { project(p.x,p.z); }
        private void project(float worldX,float worldZ) {
            double angle = Math.toRadians(heading);
            float dx=worldX-originX, dz=worldZ-originZ;
            float scale=radius*drawnZoom/extent;
            sx = cx + 2*radius*route.panX + scale*(float)(dx*Math.cos(angle) - dz*Math.sin(angle));
            sy = cy + 2*radius*route.panY - scale*(float)(dx*Math.sin(angle) + dz*Math.cos(angle));
        }
        private void pointer(Canvas c, float x, float y, float size, float degrees, int color) {
            c.save(); c.translate(x,y); c.rotate(degrees); c.scale(size,size);
            fill.setColor(0xff0b1218); c.drawPath(arrow,fill);
            c.scale(.79f,.79f); fill.setColor(color); c.drawPath(arrow,fill); c.restore();
        }
        float frameZoom() {
            long now=android.view.animation.AnimationUtils.currentAnimationTimeMillis();
            if (requestedZoom!=route.zoom) {
                requestedZoom=route.zoom;
                previousTime=now-16;
            }
            if (smoothZoom!=requestedZoom && now!=previousTime) {
                smoothZoom=scaling || !android.animation.ValueAnimator.areAnimatorsEnabled()
                        ? requestedZoom : OpenDsRoute.stepZoom(smoothZoom,requestedZoom,now-previousTime);
                previousTime=now;
                if (smoothZoom!=requestedZoom) postInvalidateOnAnimation();
            }
            // A wide camera captures more world metres at the same pose. Never
            // expose empty corners while the replacement texture is in flight.
            drawnZoom=Math.max(1,smoothZoom*coverage);
            return drawnZoom;
        }
        @Override protected void onDraw(Canvas c) {
            Bitmap frame = bitmap;
            if (frame == null) return;
            try {
                synchronized (frame) {
                    if (frame!=bitmap) return;
                    heading=overview || route.northUp?0:facing;
                    int reserved=route.bossBars ? hud.reservedHeight(getHeight()) : 0;
                    if (banner!=reserved) resizeDial(getWidth(),getHeight(),reserved);
                    if (reserved>0) hud.bosses(c,getWidth(),reserved);
                    float unit=Math.min(cx,cy-banner);
                    radius=unit*OpenDsCompass.RIM;
                    float x=cx+route.panX*2*radius, y=cy+route.panY*2*radius;
                    float r=radius*frameZoom();
                    area.set(x-r,y-r,x+r,y+r);
                    circle.rewind(); circle.addCircle(cx,cy,radius,Path.Direction.CW);
                    fill.setStyle(Paint.Style.FILL);
                    fill.setColor(0xff0c1014);
                    c.drawCircle(cx,cy,radius+unit*.022f,fill);
                    c.save(); c.clipPath(circle);
                    c.save();
                    c.rotate(-heading,x,y);
                    boolean bounded=fog!=null && extent>0 && world>0;
                    if (bounded) {
                        float px=r/extent, half=world*.5f*px;
                        float left=x-originX*px, top=y+originZ*px;
                        fogArea.set(left-half,top-half,left+half,top+half);
                        c.clipRect(fogArea);
                    }
                    c.save();
                    c.rotate(sourceHeading,x,y);
                    c.drawBitmap(frame,null,area,fill);
                    c.restore();
                    if (bounded) c.drawBitmap(fog,null,fogArea,shadePaint);
                    c.restore();
                    dial.shade(c,cx,cy);
                    if (route.radarMode!=OpenDsCombat.OFF && hud.sample.enemies()>0 && extent>0) {
                        project(playerX,playerZ);
                        hud.sample.project(route.radarMode,cx,cy,radius,originX,originZ,extent/coverage,
                                heading,drawnZoom/coverage,route.panX,route.panY,playerX,playerZ);
                        // A heat spot and a directional cue must not tint the player's arrow.
                        c.save();
                        keepClear.rewind();
                        keepClear.addCircle(sx,sy,unit*.076f*(overview?1:drawnZoom/coverage),Path.Direction.CW);
                        c.clipOutPath(keepClear);
                        hud.radar(c,route.radarMode,cx,cy,radius,sx,sy,overview?1:drawnZoom/coverage);
                        c.restore();
                    }
                    if (route.radius > 0) {
                        project(playerX,playerZ);
                        float px=sx,py=sy;
                        if (!route.stops.isEmpty()) {
                            c.save();
                            keepClear.rewind();
                            keepClear.addCircle(px,py,unit*.085f*(overview?1:drawnZoom/coverage),Path.Direction.CW);
                            // A later leg may cross the player's arrow or an earlier stop.
                            for (int id:route.stops) {
                                project(route.known.get(id));
                                keepClear.addCircle(sx,sy,unit*.068f*(overview?1:drawnZoom/coverage),Path.Direction.CW);
                            }
                            c.clipOutPath(keepClear);
                        }
                        for(int i=0;i<route.stops.size();i++){
                            project(route.known.get(route.stops.get(i)));
                            dial.line(c,px,py,sx,sy,overview ? route.markerScale : Math.max(route.markerScale,route.markerZoom(drawnZoom/coverage)));
                            px=sx;py=sy;
                        }
                        if (!route.stops.isEmpty()) c.restore();
                        // The live camera already contains the actual game icons and player.
                        // Only the independent overview needs replacement artwork.
                        if (overview || route.highlightLandmarks()) {
                            for (OpenDsRoute.Place p : route.known.values()) {
                                if (route.stops.contains(p.id) || !route.matches(p)) continue;
                                project(p);
                                if ((sx-cx)*(sx-cx)+(sy-cy)*(sy-cy)<radius*radius)
                                    dial.pin(c,sx,sy,p.category,route.markerScale,-1,overview,route.markerZoom(drawnZoom/coverage));
                            }
                        }
                        for (int i=route.stops.size()-1;i>=0;i--) {
                            OpenDsRoute.Place p=route.known.get(route.stops.get(i));
                            project(p);
                            dial.pin(c,sx,sy,p.category,route.markerScale,i,overview && !p.manual,route.markerZoom(p.manual?1:drawnZoom/coverage));
                        }
                        if (overview) {
                            project(playerX,playerZ);
                            pointer(c,sx,sy,unit*.084f,facing-heading,0xff60caff);
                        }
                    }
                    c.restore();
                    dial.ring(c,cx,cy,heading);
                    dial.drawBadges(c,route.markerScale);
                    float orbit=unit*OpenDsCompass.LABEL_CENTRE;
                    for(int i=0;i<4;i++){
                        double a=Math.toRadians(cardinalScreenAngle(i,heading));
                        letters.setColor(i==0 ? 0xffffce58 : 0xffeee9dc);
                        c.drawText(directions[i],cx+(float)Math.sin(a)*orbit-inkX[i],
                                cy-(float)Math.cos(a)*orbit-inkY[i],letters);
                    }
                    OpenDsRoute.Place p=route.target();
                    if (p != null && route.radius > 0) {
                        project(p);
                        double a=Math.atan2(sx-cx, cy-sy);
                        if(Math.hypot(sx-cx,sy-cy)>radius)
                            pointer(c,cx+(float)Math.sin(a)*radius*.903f,cy-(float)Math.cos(a)*radius*.903f,
                                    unit*.063f,(float)Math.toDegrees(a),0xffffce58);
                        int metres = (int)Math.round(p.distance(route.x,route.z));
                        if (destination.isEmpty() || metres!=distance || p.id!=lastId || !p.name.equals(destinationName)
                                || destinationUnit!=unit || destinationWidth!=getWidth()) {
                            lastId=p.id; destinationName=p.name; distance=metres; destination=p.name+"  "+metres+" m";
                            destinationUnit=unit; destinationWidth=getWidth();
                            destinationSize=unit*.09f*skin.scale;
                            fill.setTextSize(destinationSize);
                            float width=fill.measureText(destination), available=destinationWidth-unit*.096f;
                            if(width>available && available>0) destinationSize*=available/width;
                        }
                        fill.setTextAlign(Paint.Align.LEFT); fill.setColor(0xffffce58); fill.setTextSize(destinationSize);
                        c.drawText(destination,unit*.048f,banner+unit*.11f,fill); fill.setTextAlign(Paint.Align.CENTER);
                    }
                }
                displayed = frame;
                drawn = mapVisible && frame==bitmap;
            } finally { pending.set(false); }
        }
    }
}
