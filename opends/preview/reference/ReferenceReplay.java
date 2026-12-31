// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Activity;
import android.app.Presentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Test-only adapter to the local reference view. No dependency in the game APK. */
final class ReferenceReplay {
    private final View original;
    private final TextView unavailable;
    private final OpenDsPresentation display;
    private final OpenDsPages current;
    private boolean autoClear,toolsLeft;
    private final OpenDsRoute route;
    private final Object deck, pages, itinerary, chart;
    private final Method show, set, addStop, setArea, chartFrame, relayout;
    private final Field front, poseField, opacity, shown, localPage;
    private final Field markers, request;
    private int lastDetail=-1;
    private boolean lastCompleted;
    private String lastTracked="";
    private final Method indexBook;
    private final Field completed, filter, tracked;
    private final List<?> referenceStops;
    private final List<Integer> previousStops=new ArrayList<>();
    private Bitmap source;
    private final Bitmap titleBackdrop=Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888);
    private static final String[] TITLE=questRows(true), QUEST_LOG=questRows(false);
    private final float[] pose=new float[12];
    private final float extent;
    private float playerU, playerV;
    private final Paint sampler=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF destination=new RectF();
    private Bitmap crop;
    private Canvas cropCanvas;
    private float panX=Float.NaN, panY, zoom, markerScale;
    private int revision, lastPage=Integer.MIN_VALUE, menuMode=2;
    private static final String[] EMPTY = {};
    private String[] menuData=EMPTY;
    private float[] threats=new float[0];
    private String[] bosses=EMPTY;
    private boolean density, showBosses;
    // Each reference row has a kind, title, details, value, sprite identifier and flags.
    private static final String[] GEAR = {
        "gear","Sword","Close range","2","sword","0",
        "gear","Firestaff","Fire damage","1","firestaff","0",
        "gear","Haste","Move faster","2","tome","1",
        "gear","Aegis","Blocks one hit","3","aegis","2"
    };
    private static final String[] RUN = runRows();

    private static String[] questRows(boolean title) {
        List<String> rows=new ArrayList<>();
        int index=0;
        for(String[] quest:PanelPreview.QUESTS) {
            if(title && quest[4].equals("1000"))continue;
            rows.add(title?"quick":"quest:"+index);
            java.util.Collections.addAll(rows,quest);
            index++;
        }
        if(title)java.util.Collections.addAll(rows,"home","","","","","0");
        return rows.toArray(new String[0]);
    }

    private static String[] runRows() {
        String[] rows=new String[6+GEAR.length+12];
        String[] stats={"run","18","10","201","","0"};
        String[] extra={"dmg","Sword","2580","40 DPS","","0","buff","Shield","19 s","19","","0"};
        System.arraycopy(stats,0,rows,0,6);
        System.arraycopy(GEAR,0,rows,6,GEAR.length);
        System.arraycopy(extra,0,rows,6+GEAR.length,extra.length);
        return rows;
    }

    private static Field field(Object target,String name) throws ReflectiveOperationException {
        for (Class<?> c=target.getClass();c!=null;c=c.getSuperclass()) {
            try {
                Field f=c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException next) { /* look on the superclass */ }
        }
        throw new NoSuchFieldException(name);
    }
    private static Method method(Object target,String name,Class<?>... args) throws ReflectiveOperationException {
        Method m=target.getClass().getDeclaredMethod(name,args);
        m.setAccessible(true);
        return m;
    }

    ReferenceReplay(Activity activity, OpenDsPresentation display, OpenDsRoute route, Bitmap frame,
                    float x,float z,float extent,float heading) throws ReflectiveOperationException {
        this.display=display;
        // The reference paints a game-camera frame before its title UI. Never
        // let the previous map pass for that frame in an offline replay.
        titleBackdrop.eraseColor(OpenDsSkin.BACK);
        current=display.pages;
        this.route=route;
        this.extent=extent;
        markers=field(current,"markerOptions");
        request=field(current,"request");
        completed=field(current,"completedQuests");
        Presentation screen=new Presentation(activity,activity.getWindowManager().getDefaultDisplay());
        Constructor<?> ctor=Class.forName("dev.thor.Bonk$Panel").getDeclaredConstructor(Presentation.class);
        ctor.setAccessible(true);
        original=(View)ctor.newInstance(screen);
        deck=field(original,"deck").get(original);
        pages=field(original,"pages").get(original);
        filter=field(pages,"filter");
        tracked=field(pages,"tracked");
        indexBook=filter.getDeclaringClass().getDeclaredMethod("indexBook");
        indexBook.setAccessible(true);
        // Both views receive the same fallback icon fixtures, never a copied game atlas.
        OpenDsIcons fixtures=(OpenDsIcons)field(current,"icons").get(current);
        @SuppressWarnings("unchecked")
        java.util.Map<String,Bitmap> sprites=(java.util.Map<String,Bitmap>)field(pages,"icons").get(pages);
        for(String name:new String[]{"sword","firestaff","armor","tome","aegis"})
            sprites.put(name,fixtures.symbol(name));
        itinerary=field(pages,"route").get(pages);
        chart=field(deck,"chart").get(deck);
        referenceStops=(List<?>)field(itinerary,"stops").get(itinerary);
        front=field(original,"front");
        poseField=field(original,"pose");
        shown=field(original,"shown");
        opacity=field(original,"opacity");
        localPage=field(pages,"local");
        toolsLeft=field(pages,"left").getBoolean(pages);
        relayout=method(original,"onSizeChanged",int.class,int.class,int.class,int.class);
        show=method(deck,"show",int.class);
        set=method(pages,"set",int.class,int.class,int.class,String[].class);
        addStop=method(itinerary,"add",float.class,float.class,String.class);
        setArea=method(itinerary,"stage",int.class);
        chartFrame=method(chart,"frame",float[].class);
        camera(frame,x,z,heading);
        original.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->lastPage=Integer.MIN_VALUE);
        // The reference has no game callbacks. All interaction goes through the right side.
        original.setOnTouchListener((v,event)->true);
        // Keep the same measured size when switching between the view and its placeholder.
        FrameLayout left=new FrameLayout(activity);
        left.addView(original);
        unavailable=new TextView(activity);
        unavailable.setText("No matching view in this replay.");
        unavailable.setTypeface(OpenDsGameFont.load(activity));
        unavailable.setTextSize(21);
        unavailable.setGravity(Gravity.CENTER);
        unavailable.setTextColor(OpenDsSkin.MUTED);
        unavailable.setBackgroundColor(OpenDsSkin.BACK);
        unavailable.setVisibility(View.INVISIBLE);
        left.addView(unavailable);
        LinearLayout pair=new LinearLayout(activity);
        pair.setOrientation(LinearLayout.HORIZONTAL);
        pair.addView(left,new LinearLayout.LayoutParams(0,-1,1));
        pair.addView(current,new LinearLayout.LayoutParams(0,-1,1));
        activity.setContentView(pair);
        // Pinch, double click and delayed landmark taps can invalidate the map without a layout.
        // Compare state before each scheduled draw, never run a clock to poll an idle screen.
        current.getViewTreeObserver().addOnPreDrawListener(()->{ synchronize(); return true; });
    }

    boolean toolsLeft() {return toolsLeft;}
    int markerSize() throws ReflectiveOperationException {return field(pages,"markerSize").getInt(pages);}

    int shownMode() throws IllegalAccessException {
        return original.isShown() ? shown.getInt(original) : -1;
    }

    void title() { menu(1,TITLE); }
    void quests() { menu(12,QUEST_LOG); }

    void menu(int mode, String... data) {
        menuMode=mode;
        menuData=data;
        lastPage=Integer.MIN_VALUE;
        original.invalidate();
    }

    void camera(Bitmap frame,float x,float z,float heading) {
        source=frame;
        double angle=Math.toRadians(heading);
        float rightX=(float)Math.cos(angle), rightZ=-(float)Math.sin(angle);
        playerU=(rightX*(route.x-x)+rightZ*(route.z-z))/(2*extent);
        playerV=(rightZ*(route.x-x)-rightX*(route.z-z))/(2*extent);
        pose[0]=route.x; pose[1]=route.z;
        pose[2]=rightX; pose[3]=rightZ;
        pose[6]=1; pose[9]=heading;
        panX=Float.NaN;
    }

    // Feed the earlier view its own row format. Its density control combines
    // heat and nearby directions. It has no separate per-enemy dot style.
    void combat(float[] positions,String[] text,int[] stats) {
        threats=new float[positions.length==0?0:3+positions.length/2*3];
        if(threats.length>0) {
            threats[0]=-1; threats[1]=route.x; threats[2]=route.z;
            for(int i=0,j=3;i<positions.length;i+=2,j+=3) {
                threats[j+1]=positions[i];
                threats[j+2]=positions[i+1];
            }
        }
        bosses=new String[text.length/4*6];
        for(int i=0,j=0;i<text.length;i+=4,j+=6) {
            bosses[j]="boss"; bosses[j+1]=text[i];
            bosses[j+2]=text[i+1]; bosses[j+3]=text[i+2];
            bosses[j+4]=stats[i+1]+","+stats[i+2]+","+stats[i+3]+","+text[i+3];
            bosses[j+5]=Integer.toString(stats[i]);
        }
        lastPage=Integer.MIN_VALUE;
        original.invalidate();
    }

    private void page(int mode, int local, String[] rows) throws ReflectiveOperationException {
        show.invoke(deck,mode);
        set.invoke(pages,mode,0,++revision,rows.clone());
        localPage.setInt(pages,local);
        opacity.setInt(original,255);
        shown.setInt(original,mode);
    }

    private void synchronize() {
        int visible=current.currentPage();
        try {
            // Details can be opened from either an in-run tab or the pause menu.
            int detail=request.getInt(current);
            boolean titleProgress=visible==-1 && menuMode==1 && detail==3;
            if (detail<0 || (detail>2 && !titleProgress) || visible< -1 || visible>4 ||
                    (visible==-1 && menuMode!=1 && menuMode!=3 && menuMode!=6 && menuMode!=9 && menuMode!=10 && menuMode!=12)) {
                if (unavailable.getVisibility()!=View.VISIBLE) {
                    original.setVisibility(View.INVISIBLE);
                    unavailable.setVisibility(View.VISIBLE);
                    lastPage=Integer.MIN_VALUE;
                }
                return;
            }
            if (unavailable.getVisibility()==View.VISIBLE) {
                unavailable.setVisibility(View.INVISIBLE);
                original.setVisibility(View.VISIBLE);
            }
            if (detail==1 || detail==2) visible=2;
            if (visible==1 && markers.getBoolean(current)) detail=718;
            if(toolsLeft!=route.toolsLeft) {
                toolsLeft=route.toolsLeft;
                field(pages,"left").setBoolean(pages,toolsLeft);
                // Use the reference's layout calculation for chart bounds and the tool rail.
                int w=original.getWidth(), h=original.getHeight();
                relayout.invoke(original,w,h,w,h);
                lastPage=Integer.MIN_VALUE;
            }
            boolean done=titleProgress && completed.getBoolean(current);
            String tracking=titleProgress ? current.getContext().getSharedPreferences("opends-plans",0)
                    .getString("trackedQuest","") : "";
            boolean changed=visible!=lastPage || detail!=lastDetail ||
                    done!=lastCompleted || !tracking.equals(lastTracked) ||
                    density!=(route.radarMode!=0) || showBosses!=route.bossBars;
            float frameZoom=visible==0 ? display.frameZoom() : route.zoom;
            boolean titleVisible=visible==-1 && menuMode==1 && detail==0;
            boolean moved=!titleVisible && (route.panX!=panX || route.panY!=panY || frameZoom!=zoom);
            boolean pins=!previousStops.equals(route.stops) || route.markerScale!=markerScale || route.autoClear!=autoClear;
            if (!changed && !moved && !pins) return;
            if(changed) {
                density=route.radarMode!=0;
                showBosses=route.bossBars;
                field(pages,"heat").setBoolean(pages,density);
                field(pages,"threats").set(pages,threats);
                switch(visible) {
                    case 0: page(2,0,showBosses ? bosses : EMPTY); break;
                    case 1: page(2,detail==718?718:860,EMPTY); break;
                    case 2: case 3:
                        if(visible==3 && detail==0) page(7,0,GEAR);
                        else {
                            page(8,0,RUN);
                            field(pages,"section").setInt(pages,detail==1 || detail==2 ? detail : 0);
                        }
                        break;
                    case 4: page(2,880,EMPTY); break;
                    default:
                        if(titleProgress) {
                            page(12,0,QUEST_LOG);
                            filter.setInt(pages,done?1:0);
                            String name="";
                            for(int i=0;i<PanelPreview.QUESTS.length;i++)
                                if(tracking.equals("quest/"+i))name=PanelPreview.QUESTS[i][0];
                            tracked.set(pages,name);
                            indexBook.invoke(pages);
                        }
                        else page(menuMode,0,menuData);
                }
                lastPage=visible;
                lastDetail=detail;
                lastCompleted=done;
                lastTracked=tracking;
            }
            if(titleVisible)front.set(original,titleBackdrop);
            else if(moved || changed)updateFrame(frameZoom);
            if(pins || changed) updateStops();
            original.invalidate();
        } catch (ReflectiveOperationException e) { throw new IllegalStateException("Unsupported reference panel",e); }
    }

    private void updateFrame(float frameZoom) throws ReflectiveOperationException {
        panX=route.panX;
        panY=route.panY;
        zoom=frameZoom;
        pose[4]=extent/zoom;
        pose[7]=panX+zoom*playerU;
        pose[8]=panY+zoom*playerV;
        poseField.set(original,pose);
        chartFrame.invoke(chart,(Object)pose);
        if(zoom==1 && panX==0 && panY==0) {
            front.set(original,source);
            return;
        }
        // The older view receives an already cropped map from its native camera.
        // Recreate that input from the saved texture with OpenDS' exact viewport.
        if(crop==null) {
            int size=Math.min(1024,Math.max(512,source.getWidth()));
            crop=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
            cropCanvas=new Canvas(crop);
        }
        float side=crop.getWidth(), radius=side*zoom/2;
        float cx=side*(.5f+panX), cy=side*(.5f+panY);
        destination.set(cx-radius,cy-radius,cx+radius,cy+radius);
        cropCanvas.drawBitmap(source,null,destination,sampler);
        front.set(original,crop);
    }

    private void updateStops() throws ReflectiveOperationException {
        previousStops.clear();
        previousStops.addAll(route.stops);
        markerScale=route.markerScale;
        autoClear=route.autoClear;
        field(pages,"autoClear").setBoolean(pages,autoClear);
        setArea.invoke(itinerary,1);
        referenceStops.clear();
        for(int id:route.stops) {
            OpenDsRoute.Place place=route.known.get(id);
            if(place!=null) addStop.invoke(itinerary,place.x,place.z,place.name);
        }
        OpenDsRoute.Place first=route.target();
        field(chart,"marked").setBoolean(chart,first!=null);
        field(original,"landmarkName").set(original,first==null?"":first.name);
        field(pages,"markerSize").setInt(pages,route.markerSize);
        if(first!=null) {
            field(chart,"wx").setFloat(chart,first.x);
            field(chart,"wz").setFloat(chart,first.z);
        }
    }
}
