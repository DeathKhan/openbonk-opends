// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Activity;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.WindowManager;
import java.util.concurrent.atomic.AtomicInteger;
import org.dualkit.talk.DualKitTalk;

public final class OpenDsHost implements DisplayManager.DisplayListener, OpenDsPresentation.ActionListener {
    private final Activity game;
    private final DisplayManager screens;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final AtomicInteger command = new AtomicInteger();
    private volatile OpenDsPresentation map;
    private boolean foreground, playing, waiting;
    private final android.graphics.Typeface gameFont;
    private int reserved = -1;
    private final OpenDsPanelFocus focus = new OpenDsPanelFocus();
    private boolean menuOpen;
    private android.widget.Button returnButton;
    private final Runnable checkFocus = () -> {
        // Multi-resume can keep our Activity and window live while another app is primary.
        if (foreground && playing && map!=null && !waiting && reserved<0) {
            focus.lostWhileResumed();
            reconcile();
        }
    };
    // A display can be loaned to another app without changing Unity's
    // current choice tokens. Keep the bounded bitmap cache for this game only.
    private final OpenDsIcons icons = new OpenDsIcons();
    private final OpenDsRoute route = new OpenDsRoute();
    private final OpenDsHistory history;
    private final Runnable restore = this::reconcile;
    private int area, fogArea;
    private float worldSize;
    private byte[] fog;
    public void exploration(int level,float size,byte[] cells) {
        if(cells==null || cells.length!=4096 || !Float.isFinite(size) || size<=0) return;
        ui.post(()->{
            fog=cells;fogArea=level;worldSize=size;
            if(map!=null)map.exploration(size,cells);
        });
    }
    private final OpenDsPadState pads = new OpenDsPadState();
    private final boolean launchPanel;
    private final String panelSelection;
    private boolean panelEnabled;
    public boolean canStartPanel() { return launchPanel; }

    private final android.content.SharedPreferences preferences;
    public OpenDsHost(Activity activity) {
        preferences=activity.getSharedPreferences("opends-plans",0);
        game = activity;
        history = new OpenDsHistory(activity);
        screens = game.getSystemService(DisplayManager.class);
        String selection=game.getIntent().getStringExtra("opends_display");
        panelEnabled=!"single".equals(selection);
        panelSelection=panelEnabled?selection:"auto";
        launchPanel=panelEnabled && companionDisplay()!=null;
        gameFont=OpenDsGameFont.load(activity);
        if (screens != null && companionDisplay() != null) {
            android.content.Context app = activity.getApplicationContext();
            new Thread(() -> OpenDsPanelTextures.load(app, (name, image) -> ui.post(() -> {
                if (game.isDestroyed()) return;
                if ("MinimapBorder".equals(name)) {
                    if (border == null) {
                        border = image;
                        if (map != null) map.setBorder(image);
                    }
                } else if (!skinArt.containsKey(name)) {
                    skinArt.put(name, image);
                    if (map != null) map.setSkinArt(name, image);
                }
            })), "OpenDS panel textures").start();
        }
        if (Build.VERSION.SDK_INT >= 29) observePanel();
    }

    private final Runnable fallback = () -> {
        waiting = false;
        reconcile();
    };

    public void topResumed(boolean top) {
        focus.top(top);
        ui.removeCallbacks(checkFocus);
        if (!top && foreground) ui.postDelayed(checkFocus,180);
        updateReturnButton();
    }

    public void setMenuOpen(boolean open) {
        ui.post(() -> {menuOpen=open;updateReturnButton();});
    }

    private boolean mayRequestReturn() {
        return focus.canRequest(foreground, playing, waiting, reserved>=0)
                && panelEnabled
                && !game.isFinishing() && !game.isDestroyed();
    }
    private void requestReturn() {
        if (!mayRequestReturn()) return;
        focus.released();
        reconcile();
    }
    private void updateReturnButton() {
        boolean show = menuOpen && mayRequestReturn() && companionDisplay()!=null;
        if (show && returnButton==null) {
            android.widget.Button button=new android.widget.Button(game);
            button.setAllCaps(false);button.setText("Use lower screen");
            button.setTextColor(0xff15181d);
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffffcd65));
            button.setOnClickListener(v->requestReturn());
            button.setFocusable(false);
            android.widget.FrameLayout.LayoutParams params=new android.widget.FrameLayout.LayoutParams(-2,-2,
                    android.view.Gravity.BOTTOM|android.view.Gravity.CENTER_HORIZONTAL);
            params.bottomMargin=Math.round(game.getResources().getDisplayMetrics().density*16);
            game.addContentView(button,params);
            returnButton=button;
        }
        if(returnButton!=null) returnButton.setVisibility(show ? android.view.View.VISIBLE : android.view.View.GONE);
    }

    private DualKitTalk talk;
    private void observePanel() {
        talk = DualKitTalk.attach(game, new DualKitTalk.Listener() {
            @Override public void onAction(DualKitTalk.Action action) {}
            @Override public void onCompanionModeRequested(DualKitTalk.CompanionMode mode, int id) {
                if (!foreground || !playing) return;
                Display target=companionDisplay();
                if (target==null || target.getDisplayId()!=id) return;
                panelEnabled=mode==DualKitTalk.CompanionMode.BOTH_SCREENS;
                ui.removeCallbacks(checkFocus);
                if (panelEnabled) focus.released();
                reconcile();
            }
            @Override public void onPanel(DualKitTalk.State state, int id) {
                ui.removeCallbacks(fallback);
                if (reserved>=0 && state==DualKitTalk.State.HIDDEN) {
                    ui.removeCallbacks(checkFocus);
                    focus.released();
                }
                waiting = state == DualKitTalk.State.WAITING;
                reserved = state == DualKitTalk.State.VISIBLE ? id : -1;
                if (waiting) ui.postDelayed(fallback, 600);
                ui.removeCallbacks(restore);
                if (waiting || reserved >= 0) reconcile();
                else ui.postDelayed(restore, 180);
            }
        });
    }

    public void resume() {
        if (foreground || screens == null) return;
        foreground = true;
        screens.registerDisplayListener(this, ui);
        reconcile();
    }

    public void pause() {
        if (!foreground) return;
        foreground = false;
        ui.removeCallbacks(checkFocus);
        updateReturnButton();
        pads.clear();
        screens.unregisterDisplayListener(this);
        ui.removeCallbacks(restore);
        ui.removeCallbacks(fallback);
        waiting = false;
        reserved = -1;
        dismiss();
    }

    // Called by Unity when entering or leaving a run.
    public void setPlaying(boolean value) {
        ui.post(() -> {
            playing = value;
            reconcile();
        });
    }

    static boolean canPresent(boolean active, boolean playing, boolean waiting, int panel, int occupied, int gameId) {
        return active && playing && !waiting && panel > 0 && panel != occupied && panel != gameId;
    }

    private Display companionDisplay() {
        Display target=OpenDsDisplayFinder.findSecondaryDisplay(game,panelSelection);
        return target!=null && target.getDisplayId()!=game.getWindowManager().getDefaultDisplay().getDisplayId()
                ? target : null;
    }

    private void reconcile() {
        updateReturnButton();
        Display target = foreground && playing && !game.isFinishing() && !game.isDestroyed() ? companionDisplay() : null;
        if (talk!=null && !game.isDestroyed()) {
            DualKitTalk.CompanionMode mode = target==null ? DualKitTalk.CompanionMode.UNAVAILABLE
                    : panelEnabled ? DualKitTalk.CompanionMode.BOTH_SCREENS : DualKitTalk.CompanionMode.TOP_ONLY;
            talk.setCompanionMode(mode,target==null?-1:target.getDisplayId());
        }
        int current = game.getWindowManager().getDefaultDisplay().getDisplayId();
        if (!panelEnabled || focus.held() || target == null
                || !canPresent(foreground, playing, waiting, target.getDisplayId(), reserved, current)) {
            dismiss();
            return;
        }
        if (map != null && map.isShowing() && map.getDisplay().getDisplayId() == target.getDisplayId()) return;
        dismiss();
        OpenDsPresentation next = new OpenDsPresentation(game, target, this, route, history, gameFont, icons);
        next.setOnDismissListener(d -> { if (map == next) { map = null; command.set(0); } });
        try {
            next.getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            next.show();
            if (border!=null) next.setBorder(border);
            for (java.util.Map.Entry<String, android.graphics.Bitmap> e : skinArt.entrySet())
                next.setSkinArt(e.getKey(), e.getValue());
            if (fog!=null && area==fogArea) next.exploration(worldSize,fog);
            map = next;
        } catch (WindowManager.InvalidDisplayException | WindowManager.BadTokenException | SecurityException unavailable) {
            // A panel can disappear or become private between discovery and show().
        }
    }

    // A stopped producer must not leave the last visible enemy positions
    // on a live map. Normal samples arrive every 250–440 ms.
    private final Runnable expireCombat=()->{
        if (map!=null) map.clearCombat();
    };
    public int combatLayers() {
        return wantsFrames() ? OpenDsCombat.layers(route.radarMode,route.bossBars || route.autoBossZoom) : 0;
    }
    public void combat(float[] positions,String[] labels,int[] stats) {
        OpenDsPresentation current=map;
        if (current==null) return;
        ui.post(()->{
            if (current!=map) return;
            ui.removeCallbacks(expireCombat);
            if (!current.mapVisible) { current.clearCombat(); return; }
            current.combat(positions,labels,stats);
            ui.postDelayed(expireCombat,1500);
        });
    }

    private void dismiss() {
        ui.removeCallbacks(expireCombat);
        OpenDsPresentation old = map;
        map = null;
        command.set(0);
        if (old != null) { route.boss(false); old.dismiss(); }
    }

    public boolean wantsFrames() {
        OpenDsPresentation current = map;
        return current != null && current.mapVisible;
    }

    private volatile boolean overviewAvailable;
    public int performanceProfile(){return route.profile;}
    // Bit 3 requests real wide coverage rather than shrinking a cropped bitmap.
    public int mapMode(boolean available) {
        if (available != overviewAvailable) {
            overviewAvailable=available;
            ui.post(() -> {
                route.setOverviewAvailable(available);
                if (map!=null) map.pages.mapSourceChanged();
            });
        }
        if (!wantsFrames()) return 0;
        return available && route.overview ? 2 : 1 | (route.cameraFlags()&8);
    }

    public int drawnSetup() {
        OpenDsPresentation current=map;
        return current==null || current.pages==null ? 0 : current.pages.drawnSetup;
    }
    public int drawnOffer() {
        OpenDsPresentation current=map;
        return current==null || current.pages==null ? 0 : current.pages.drawnOffer;
    }
    public void resetMapFrame() {
        OpenDsPresentation current=map;
        if(current!=null)current.resetMapFrame();
    }
    public boolean isDrawingMap() {
        OpenDsPresentation current = map;
        return current != null && current.hasCurrentFrame();
    }

    public void landmarks(int level, float x, float z, float extent, float yaw, int[] ids, float[] coords, String[] labels) {
        OpenDsPresentation current = map;
        if (current == null) return;
        ui.post(() -> {
            if (map != current) return;
            if (route.update(level,x,z,extent,yaw,ids,coords,labels)) {
                if (level!=area && level!=fogArea) current.exploration(0,null);
                area = level;
                current.pages.landmarksChanged();
            }
        });
    }
    public void journal(String[] fields) { ui.post(()->history.journal(area,fields)); }
    public void endRun() {
        ui.post(() -> {
            ui.removeCallbacks(expireCombat);
            if(map!=null) map.clearCombat();
            history.finish();
            route.page=0;route.resetView();route.clearStops();fog=null;fogArea=area=0;
        });
    }

    private boolean focused(int device) {
        return pads.active(device) || (map!=null && map.pages.controls.toggled.contains(device));
    }
    public void menuSwap(boolean swapped){
        if(preferences.getBoolean("menuSwap",false)!=swapped)preferences.edit().putBoolean("menuSwap",swapped).apply();
    }
    private void repeat(OpenDsPages pages,int device,OpenDsControlLogic.Stick stick) {
        if(stick.queued || stick.direction==0)return;
        stick.queued=true;
        ui.postAtTime(()->{
            stick.queued=false;
            if(map==null || map.pages!=pages || pages.controls.sticks.get(device)!=stick ||
                    stick.direction==0 || !pages.acceptsPanelInput() || (!focused(device) && !pages.stickNavigation()))return;
            long now=android.os.SystemClock.uptimeMillis();
            if(now>=stick.next){
                stick.next=now+150;
                pages.control(stick.direction);
            }
            repeat(pages,device,stick);
        },stick.next);
    }
    public boolean motion(android.view.MotionEvent e,float rightX,float rightY){
        if(map==null || map.pages==null)return false;
        OpenDsPages pages=map.pages;
        int device=e.getDeviceId();
        float hx=e.getAxisValue(android.view.MotionEvent.AXIS_HAT_X),hy=e.getAxisValue(android.view.MotionEvent.AXIS_HAT_Y);
        float x=e.getAxisValue(android.view.MotionEvent.AXIS_X),y=e.getAxisValue(android.view.MotionEvent.AXIS_Y);
        OpenDsControlLogic.Stick stick=pages.controls.sticks.computeIfAbsent(device,id->new OpenDsControlLogic.Stick());
        if(!pages.acceptsPanelInput() || (!focused(device) && !pages.stickNavigation())){
            stick.observeGame(hx,hy,x,y);
            return false;
        }
        // Android can batch a complete hat tap into one MOVE ending at
        // neutral. Process the edges in order, then arm just one repeat.
        for(int i=0;i<e.getHistorySize();i++){
            int prior=stick.sample(e.getHistoricalAxisValue(android.view.MotionEvent.AXIS_HAT_X,i),
                e.getHistoricalAxisValue(android.view.MotionEvent.AXIS_HAT_Y,i),
                e.getHistoricalAxisValue(android.view.MotionEvent.AXIS_X,i),
                e.getHistoricalAxisValue(android.view.MotionEvent.AXIS_Y,i),e.getHistoricalEventTime(i));
            if(prior!=0)pages.control(prior);
        }
        int key=stick.sample(hx,hy,x,y,e.getEventTime());
        if(key!=0)pages.control(key);
        repeat(pages,device,stick);
        if(stick.direction==0 && stick.neutral && pages.stickMap() && Math.max(Math.abs(rightX),Math.abs(rightY))>.2f)pages.panStick(rightX,rightY);
        return true;
    }
    public boolean controller(android.view.KeyEvent event) {
        int raw=event.getKeyCode(), device=event.getDeviceId();
        boolean down=event.getAction()==android.view.KeyEvent.ACTION_DOWN;
        if (raw==android.view.KeyEvent.KEYCODE_BUTTON_SELECT) {
            if(!down && pads.release(device,raw))return true;
            if(down && map!=null && preferences.getBoolean("toggleFocus",false)){
                if(event.getRepeatCount()==0)map.pages.controls.toggle(device);
                pads.capture(device,raw);return true;
            }
            pads.select(device,down);
            return false;
        }
        if (!down) return pads.release(device,raw);
        int key=OpenDsControlLogic.mapped(preferences.getString("panelButtons",""),raw,preferences.getBoolean("menuSwap",false));
        // Repeats belong to the display that consumed the original down.
        // A held A must never submit a second reward or confirm a trade.
        if(event.getRepeatCount()!=0) {
            if(!pads.captured(device,raw))return false;
            if(map!=null && key>=19 && key<=22 &&
               (focused(device) || map.pages.controlsDecision(key)))map.pages.control(key);
            return true;
        }
        boolean decision=map!=null && map.pages!=null && map.pages.controlsDecision(key);
        boolean historyBack=map!=null && map.pages!=null && map.pages.controlsHistoryBack(key);
        if (!focused(device) && !decision && !historyBack) return pads.captured(device,raw);
        if (map==null) {
            if (key!=android.view.KeyEvent.KEYCODE_BUTTON_Y || !mayRequestReturn()) return false;
            if (event.getRepeatCount()==0) requestReturn();
            pads.capture(device,raw);
            return true;
        }
        if (!map.pages.control(key)) return false;
        pads.capture(device,raw);
        return true;
    }

    private android.graphics.Bitmap border;
    private final java.util.Map<String, android.graphics.Bitmap> skinArt = new java.util.LinkedHashMap<>();
    public void publishBorder(int[] pixels) {
        if(pixels==null || pixels.length!=256*256)return;
        android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(pixels,256,256,android.graphics.Bitmap.Config.ARGB_8888);
        ui.post(()->{border=image;if(map!=null)map.setBorder(image);});
    }
    public void publishSkinArt(String name, int size, int[] pixels) {
        if (name == null || size < 8 || size > 1024 || pixels == null || pixels.length != size * size) return;
        android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(pixels, size, size, android.graphics.Bitmap.Config.ARGB_8888);
        ui.post(() -> {
            skinArt.put(name, image);
            if (map != null) map.setSkinArt(name, image);
        });
    }
    public String nextIcon() {
        OpenDsPresentation current=map;
        return current==null ? null : current.pages.nextIcon();
    }
    public void publishIcon(String key,int[] colors) {
        if(key==null || colors==null || colors.length!=4096)return;
        OpenDsPresentation current=map;
        ui.post(()->{
            // Token-scoped art can arrive during a handoff. Never forward
            // transient details from a dismissed page to a new one.
            if(map!=null && (map==current || OpenDsIcons.isChoice(key)))
                map.pages.iconReady(key,colors);
            else if(OpenDsIcons.isChoice(key))icons.accept(key,colors);
        });
    }
    public int detailRequest() {
        OpenDsPresentation current = map;
        return current == null ? 0 : current.pages.ticket;
    }
    public void details(int request, String[] keys, String[] values) {
        OpenDsPresentation current = map;
        if (current == null || keys.length != values.length) return;
        ui.post(() -> {
            if (map == current) current.pages.details(request, keys, values);
        });
    }

    public void publish(String scene, String nearby, String run, String gear, String[] labels, int[] actions) {
        publishChoices(scene,nearby,run,gear,labels,actions,new int[actions.length]);
    }
    public void publishChoices(String scene, String nearby, String run, String gear, String[] labels, int[] actions, int[] types) {
        publishChoices(scene,nearby,run,gear,labels,actions,types,null);
    }
    public void publishChoices(String scene, String nearby, String run, String gear, String[] labels, int[] actions, int[] types, int[] colors) {
        publishChoices(scene,nearby,run,gear,labels,actions,types,colors,null);
    }
    public void publishChoices(String scene, String nearby, String run, String gear, String[] labels, int[] actions, int[] types, int[] colors, String[] info) {
        OpenDsPresentation current = map;
        if (current == null) return;
        ui.post(() -> {
            if (map != current) return;
            if (scene.isEmpty()) history.capture(area,run,gear);
            current.pages.update(scene, nearby, run, gear, labels, actions,types,colors,info);
        });
    }

    public void onChoice(int token) {
        if (map != null && (token > 3 || token<0)) command.compareAndSet(0, token);
    }
    private final java.util.concurrent.atomic.AtomicInteger uiSfx = new java.util.concurrent.atomic.AtomicInteger();
    public void onUiSfx(int kind) {
        if (map != null && kind > 0) uiSfx.getAndUpdate(cur -> cur | kind);
    }
    public int takeUiSfx() { return uiSfx.getAndSet(0); }
    public boolean isPresenting() { return map != null; }
    public int takeCommand() { return command.getAndSet(0); }
    public void onTogglePause() { if (map != null) command.compareAndSet(0,3); }
    public void onDisplayAdded(int id) { reconcile(); }
    public void onDisplayRemoved(int id) { reconcile(); }
    public void onDisplayChanged(int id) { reconcile(); }

    public void submitFrame(long pixels, int width, int height, float yaw, float x, float z, float extent, float facing,
                            float playerX, float playerZ, boolean overview) {
        submitFrame(pixels,width,height,yaw,x,z,extent,facing,playerX,playerZ,overview,1);
    }
    public void submitFrame(long pixels,int width,int height,float yaw,float x,float z,float extent,float facing,
                            float playerX,float playerZ,boolean overview,float coverage) {
        OpenDsPresentation current = map;
        if (!Float.isFinite(coverage) || coverage<1 || coverage>3.01f || current == null || width <= 0 || height <= 0 || width > 4096 || height > 4096) return;
        if (pixels != 0 && Float.isFinite(yaw) && Float.isFinite(x) && Float.isFinite(z) &&
                extent>0 && Float.isFinite(extent) && Float.isFinite(facing) && Float.isFinite(playerX) && Float.isFinite(playerZ))
            current.submit(pixels,width,height,yaw,x,z,extent,facing,playerX,playerZ,overview,coverage);
    }
}
