// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import static dev.opends.OpenDsSkin.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** A live map with thumb controls, replaced in place by the current game decision. */
final class OpenDsPages extends LinearLayout {
    private static final int TEXT=PAPER;
    private static final int MAP=0, ROUTE=1, RUN=2, GEAR=3, HISTORY=4;
    private final LinearLayout rail, rows;
    private final ScrollView scroller;
    private final LinearLayout heroPanel;
    private OpenDsHeroes heroes;
    private ScrollView heroDetails;
    private final View map;
    private final OpenDsPresentation.ActionListener listener;
    private final OpenDsRoute route;
    private final OpenDsHistory history;
    private final Consumer<Boolean> visibility;
    private String scene="", nearby="", run="", gear="";
    private static final int LOCKED=7;
    private final OpenDsOffers.Confirmation confirmation=new OpenDsOffers.Confirmation();
    private boolean stockOffers;
    private int stagePeek=-1,stagePage=-1,stageMoveFocus;
    private Button stageTierButton,stageStartButton;
    private int challengePage;
    private int stagePending,stageExpectedKind,stageDestination;
    private String stageExpected="";
    private int unlockPage=-1;
    volatile int drawnOffer, drawnSetup;
    private int setupToken;
    private View setupDetail;

    @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
        super.dispatchDraw(canvas);
        boolean ready=showingMenu() && (request==0 || OpenDsCatalog.inspecting(request)) && isShown() && isAttachedToWindow();
        drawnOffer=OpenDsOffers.ready(kinds,commands,stockOffers,ready);
        boolean standingsReady=request==OpenDsCatalog.STANDINGS && currentOf(43)>=0 &&
            showingMenu() && isShown() && isAttachedToWindow();
        int play=currentOf(32);
        if ((request!=0 || historyOverlay) && "Megabonk".equals(scene) && play>=0 &&
                rows.isShown() && rows.getChildCount()>0 && isAttachedToWindow()) {
            drawnSetup=commands[play];
            return;
        }
        drawnSetup=(ready || standingsReady) && setupDetail!=null && setupDetail.isShown() &&
            setupDetail.getHeight()>0 && setupDetail.getWidth()>0 ? setupToken : 0;
    }
    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if(visibility!=VISIBLE) {
            drawnOffer=drawnSetup=0;
            if(confirmation!=null && confirmation.cancel())post(()->{
                if(isAttachedToWindow() && showingMenu())render();
            });
        }
    }
    @Override protected void onDetachedFromWindow() {
        drawnOffer=drawnSetup=0;
        confirmation.cancel();
        removeCallbacks(dim);controls.clear();
        super.onDetachedFromWindow();
    }
    boolean acceptsPanelInput() {
        return isShown() && getWindowVisibility()==VISIBLE && !stockSettings && !stockOffers;
    }
    boolean controlsDecision(int key) {
        if(!acceptsPanelInput())return false;
        if(browsingPause && page!=MAP && (key==96 || key==97 || (key>=19 && key<=22)))return true;
        if(("Language".equals(scene) || "Quests".equals(scene) || "Stage and tier".equals(scene) || "Stage challenges".equals(scene)) && drawnSetup!=0)
            return key==96 || key==97 || key==102 || key==103 || (key>=19 && key<=22);
        if(request==0 && showingMenu() && "Paused".equals(scene) && !quick && key==100)return true;
        if(settingsOpen())return key==96 || key==97 || key==102 || key==103 || (key>=19 && key<=22);
        if((key==102 || key==103) && heroes==null && shoulder(key)!=null)return true;
        if(historyOverlay || request!=0)return key==android.view.KeyEvent.KEYCODE_BUTTON_B ||
            ((showingMenu() || browsingPause) && (key==android.view.KeyEvent.KEYCODE_BUTTON_A || (key>=19 && key<=22)));
        if(!showingMenu())return false;

        if(key==android.view.KeyEvent.KEYCODE_BUTTON_B && (stagePeek>=0 || confirmation.active()))return true;
        if(drawnSetup!=0 && currentOf(32)>=0 && "Megabonk".equals(scene))
            return (key>=19 && key<=22) || key==android.view.KeyEvent.KEYCODE_BUTTON_A;
        if (heroes!=null) return false;
        return drawnOffer!=0 && ((key>=19 && key<=22) || key==android.view.KeyEvent.KEYCODE_BUTTON_A ||
            (key==android.view.KeyEvent.KEYCODE_BUTTON_B && (OpenDsOffers.armed(kinds) || OpenDsOffers.decision(kinds))));
    }
    private String[] offerInfo;
    private int[] commands = {}, kinds = {}, colors;
    private boolean historyOverlay;
    private int reportRecord=-1;
    private String[] names = {};
    private int record=-1;
    private boolean records;
    private boolean timeline, offerColumns, showComparison, comparingRuns;
    private int page;
    private TextView live;
    private OpenDsVitals vitals;
    private LinearLayout equipment;
    private long routeVersion;
    private static final String[] TITLES={"","Damage","Effects","Quests","Weapons","Tomes","Items","Plan"};
    private static final String[] EMPTY={"","No damage recorded yet.","No active effects.","No open quests.","No weapons available.","No tomes available.","No items available.","Nothing planned yet."};
    private int request;
    volatile int ticket;
    private int selected=-1;
    private String[] keys={}, values={};
    private final android.content.SharedPreferences plans;


    private final OpenDsSkin skin;
    private final OpenDsIcons icons;
    private final java.util.Map<String,java.util.List<Runnable>> pendingIcons=new java.util.HashMap<>();
    private final java.util.Map<Integer,Button> routeLabels=new java.util.HashMap<>();
    private boolean browsingPause;
    private final java.util.concurrent.ConcurrentLinkedQueue<String> iconRequests=new java.util.concurrent.ConcurrentLinkedQueue<>();
    private boolean completedQuests;

    private int pageIndex, discoveryPage, stopPage, historyPage, pausePage;
    private final int[] gearPages=new int[3];
    private final List<Button> gearControls=new ArrayList<>();
    private boolean compact() {
        int height=getHeight();
        return (height>0 ? height : getResources().getDisplayMetrics().heightPixels)<dp(430);
    }
    private boolean markerOptions;
    private Button cursor;
    private static final int PAGE_SIZE=5;
    private final java.util.ArrayList<Button> targets=new java.util.ArrayList<>();

    OpenDsPages(Context context, View map, OpenDsPresentation.ActionListener listener,
                OpenDsRoute route, OpenDsHistory history, OpenDsSkin skin, OpenDsIcons icons,
                Consumer<Boolean> visibility) {
        super(context);
        this.map=map; this.listener=listener; this.route=route; this.history=history; this.visibility=visibility;
        this.skin=skin;this.icons=icons;
        plans=context.getSharedPreferences("opends-plans",Context.MODE_PRIVATE);
        OpenDsMapOptions.load(route,plans);
        route.autoClear=plans.getBoolean("autoClear",true);
        route.radarMode=Math.max(0,Math.min(3,plans.getInt("radarMode",OpenDsCombat.DOTS)));
        route.bossBars=plans.getBoolean("bossBars",true);
        route.mapLayout(plans.getBoolean("toolsLeft",false),
                plans.getInt("markerSize",plans.getBoolean("largePins",false)?2:1));
        builds=new OpenDsBuildStore(plans);
        setOrientation(HORIZONTAL);
        FrameLayout body=new FrameLayout(context);
        body.addView(map);
        rows=column();rows.setPadding(dp(16),dp(12),dp(16),dp(14));
        scroller=new ScrollView(context);scroller.setFillViewport(true);
        scroller.setVerticalScrollBarEnabled(false);
        scroller.addView(rows);body.addView(scroller);
        heroPanel=column();
        heroPanel.setPadding(dp(13),dp(10),dp(13),dp(11));
        heroPanel.setVisibility(GONE);body.addView(heroPanel);
        addView(body,new LayoutParams(0,-1,1));
        rail=column();
        addView(rail,railIndex(),new LayoutParams(dp(120),-1));
        rail("+","Zoom in",2,() -> { route.step(true); map.invalidate(); });
        rail("II","Pause",2,()->{
            if(browsingPause){browsingPause=false;select(route.page);}
            else listener.onTogglePause();
        });
        rail("−","Zoom out",2,() -> { route.step(false); map.invalidate(); });
        rail("Route","Route",1.1f,() -> select(ROUTE));
        rail("Run","Run details",1.1f,() -> select(RUN));
        select(route.page);
    }
    @Override protected void onMeasure(int w,int h) {
        int width=MeasureSpec.getSize(w),height=MeasureSpec.getSize(h);
        int preferred=Math.max(width-height,Math.min(dp(86),width/4));
        rail.getLayoutParams().width=Math.min(preferred,Math.round(Math.min(width*.30f,height*.51f)));
        // Size the three touch targets and two navigation keys against the same
        // display height, regardless of the handheld's Android density.
        if (rail.getVisibility()==VISIBLE && height>0) {
            int side=Math.round(height*.02f);
            if(rail.getPaddingLeft()!=side) rail.setPadding(side,0,side,0);
            for(int i=0;i<rail.getChildCount();i++){
                LayoutParams cell=(LayoutParams)rail.getChildAt(i).getLayoutParams();
                cell.topMargin=Math.round(height*(i==0?.035f:i<3?.03f:i==3?.023f:.015f));
                cell.height=Math.round(height*(i<3?.21f:.11f));
            }
        }
        super.onMeasure(w,h);
    }
    private int dp(float value) {return skin.dp(value);}
    private LinearLayout column() { LinearLayout v=new LinearLayout(getContext()); v.setOrientation(VERTICAL); return v; }
    private LinearLayout row() {return rowIn(rows);}
    private LinearLayout rowIn(LinearLayout parent) {
        LinearLayout v=new LinearLayout(getContext());v.setBaselineAligned(false);v.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(v,new LayoutParams(-1,-2));return v;
    }
    private LinearLayout side(LinearLayout parent,float fraction) {
        LinearLayout child=column();
        LayoutParams p=new LayoutParams(0,-2,fraction);p.setMargins(dp(3),0,dp(3),0);
        parent.addView(child,p);return child;
    }
    private void gap(LinearLayout parent) {parent.addView(new Space(getContext()),new LayoutParams(1,0,1));}
    private void space(LinearLayout parent,int height) {parent.addView(new Space(getContext()),new LayoutParams(1,dp(height)));}
    private Button button(String label,Runnable action,int role) {
        return button(new Button(getContext()),label,action,role);
    }
    private Button button(Button b,String label,Runnable action,int role) {
        b.setText(label);skin.style(b,role);
        b.setSoundEffectsEnabled(plans.getBoolean("panelSound",true));
        b.setOnClickListener(v -> {
            if(v.isInTouchMode() && plans.getBoolean("panelHaptics",true))v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });return b;
    }
    private void rail(String name,String description,float weight,Runnable action) {
        Button b=button(name,action,weight<2?NAV:NORMAL);
        b.setContentDescription(description);
        skin.size(b,weight==2?33:24);
        rail.addView(b,new LayoutParams(-1,0));
    }
    private Button add(LinearLayout parent,String label,Runnable action) {return add(parent,label,action,NORMAL);}
    private Button add(LinearLayout parent,String label,Runnable action,int role) {
        Button b=button(label,action,role);
        if (role==LARGE) b.setMinHeight(dp(76));
        return add(parent,b);
    }
    private Button add(LinearLayout parent,Button b) {
        boolean wide=parent.getOrientation()==VERTICAL;
        LayoutParams p=wide?new LayoutParams(-1,-2):new LayoutParams(0,-2,1);
        p.setMargins(dp(4),dp(3),dp(4),dp(3));parent.addView(b,p);
        targets.add(b);
        return b;
    }
    private TextView text(LinearLayout parent,String value,int size,int color) {
        TextView t=new TextView(getContext());skin.font(t,size,color);
        t.setText(value);t.setPadding(dp(4),dp(4),dp(4),dp(4));
        t.setLineSpacing(dp(2),1);parent.addView(t,new LayoutParams(-1,-2));return t;
    }
    private TextView center(LinearLayout parent,String s,int size,int color) {
        TextView t=text(parent,s,size,color);t.setGravity(Gravity.CENTER);return t;
    }
    private TextView title(String s) {return center(rows,s,31,TEXT);}
    private void labelIcon(Button b,String key,String fallback,int size) {
        bindIcon(key,()->{
            // Don't label a hero or reward with an unrelated stock item.
            if(fallback==null && icons.live(key)==null)return;
            b.setCompoundDrawables(icons.drawable(getResources(),key,fallback,dp(size)),null,null,null);
            b.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        });
    }
    private ImageView picture(LinearLayout where,String key,String kind,int size) {
        ImageView iv=new ImageView(getContext());
        bindIcon(key,()->{
            boolean available=kind!=null || icons.live(key)!=null;
            iv.setVisibility(available?VISIBLE:INVISIBLE);
            if(available)iv.setImageDrawable(icons.drawable(getResources(),key,kind,dp(size)));
        });
        LayoutParams p=new LayoutParams(dp(size),dp(size));p.gravity=Gravity.CENTER_HORIZONTAL;where.addView(iv,p);
        return iv;
    }
    private void bindIcon(String key,Runnable bind) {
        bind.run();
        if(key==null || key.isEmpty() || icons.live(key)!=null)return;
        java.util.List<Runnable> bindings=pendingIcons.get(key);
        if(bindings==null) {
            bindings=new java.util.ArrayList<>();pendingIcons.put(key,bindings);
            iconRequests.offer(key);
        }
        bindings.add(bind);
    }
    String nextIcon() {return iconRequests.poll();}
    void iconReady(String id,int[] colors) {
        java.util.List<Runnable> bindings=pendingIcons.remove(id);
        if(colors==null || colors.length!=4096)return;
        // Unity sends menu images immediately before the matching page.
        // Command IDs are unique within this host, even across rerolls.
        if(bindings==null && !OpenDsIcons.isChoice(id))return;
        icons.accept(id,colors);
        if(bindings==null)return;
        // Preserve pressed states, scroll position and the active controller target as an image arrives.
        for(Runnable binding:bindings)binding.run();
    }
    private boolean showingMenu() { return !scene.isEmpty() && !browsingPause; }
    int currentPage() { return showingMenu() ? -1 : page; }
    void openPage(int index) { select(index); }
    private void select(int next) {
        interaction();
        if(next!=page) {
            discoveryPage=stopPage=historyPage=0;
            Arrays.fill(gearPages,0);
            if(next==HISTORY) record=-1;
        }
        request=0;ticket=0;page=next;markerOptions=false;
        if (scene.isEmpty()) route.page=next;
        boolean show=!showingMenu() && next==MAP;
        Button pause=(Button)rail.getChildAt(1);
        pause.setTypeface(skin.type);
        skin.size(pause,browsingPause?24:33);
        pause.setText(browsingPause?"Back":"II");
        pause.setContentDescription(browsingPause?"Return to pause menu":"Pause");
        map.setVisibility(show?VISIBLE:GONE);
        rail.setVisibility(show?VISIBLE:GONE);
        if (show) {
            setBackgroundColor(BACK);setPadding(0,0,0,dp(6));
        } else {
            setBackground(skin.surface(EDGE));setPadding(dp(5),dp(4),dp(5),dp(6));
        }
        if (show) clearHeroes();
        scroller.setVisibility(show?GONE:VISIBLE);
        visibility.accept(show);
        scroller.scrollTo(0,0);cursor=null;
        if (!show) render();
        else {targets.clear();offerIndices.clear();offerTools=null;routeLabels.clear();pendingIcons.clear();iconRequests.clear();rows.removeAllViews();}
    }
    private void render() {
        // The preceding frame stays on screen during a local page change.
        // Publishing zero here looks like an explicit return to Game UI.
        // Keep only the already drawn revision, never acknowledge new inputs.
        int owner="Stage challenges".equals(scene)?0:"Stage and tier".equals(scene)?currentOf(8):"Megabonk".equals(scene)?currentOf(32):
                ("Language".equals(scene) || "Quests".equals(scene) ||
                 (settingsOpen() && !stockSettings && !quick))?0:-1;
        if(owner<0 || owner>=commands.length || drawnSetup!=commands[owner])drawnSetup=0;
        setupToken=0;setupDetail=null;
        int focus=cursor==null || heroes!=null || ("Stage and tier".equals(scene) && stageMoveFocus!=0) ? -1 : targets.indexOf(cursor);
        clearHeroes();
        cursor=null;targets.clear();offerIndices.clear();offerTools=null;gearControls.clear();rows.removeAllViews();live=null;vitals=null;equipment=null;
        iconRequests.clear();pendingIcons.clear();routeLabels.clear();
        if (request!=0) detailPage();
        else if (showingMenu()) menu();
        else if (page==ROUTE) route();
        else runPage();
        if (cursor==null && (request!=0 || historyOverlay))focusFirst();
        if (focus>=0 && focus<targets.size() && targets.get(focus).isEnabled()) {
            highlight(targets.get(focus));
        }
        stageMoveFocus=0;
    }
    private void runPage() {
        LinearLayout links=row();
        add(links,"Run",()->select(RUN),NAV).setSelected(page==RUN);
        add(links,"Gear",()->select(GEAR),NAV).setSelected(page==GEAR);
        add(links,"History",()->{record=-1;select(HISTORY);},NAV).setSelected(page==HISTORY);
        if(browsingPause) add(links,"Back",()->{browsingPause=false;select(route.page);},NAV);
        else add(links,"Map",()->select(MAP),NAV);
        space(rows,10);
        if(page!=HISTORY) {
            gap(rows);
            live=center(rows,page==GEAR?gear:run,25,TEXT);
            if(page==GEAR) {
                equipment=column();
                rows.addView(equipment,new LayoutParams(-1,-2));
                equipment.setVisibility(GONE);
            } else {
                vitals=new OpenDsVitals(getContext(),skin);
                rows.addView(vitals,new LayoutParams(-1,-2));
                vitals.setVisibility(GONE);
            }
            keys=new String[0];values=null;
            ticket=OpenDsCatalog.ticket(page==GEAR?OpenDsCatalog.EQUIPMENT:OpenDsCatalog.STATS);
            gap(rows);detailActions(true);return;
        }
        historyRecords();
    }
    private void historyRecords() {
        if (record<0 || record>=history.count()) {
            if(history.count()==0) {gap(rows);center(rows,"Your next run will appear here.",23,MUTED);gap(rows);}
            int count=history.count(), capacity=listCapacity(188,46,8);
            if(count==0)return;
            int pages=(count+capacity-1)/capacity;
            historyPage=Math.min(historyPage,pages-1);
            if(pages>1) listHeader(rows,"Recent runs",TEXT,historyPage,pages,i->{historyPage=i;render();});
            List<Integer> recent=new ArrayList<>();
            for(int n=count-1;n>=0;n--)if(history.favorite(n))recent.add(n);
            for(int n=count-1;n>=0;n--)if(!history.favorite(n))recent.add(n);
            for(int i=historyPage*capacity;i<Math.min(count,(historyPage+1)*capacity);i++) {
                final int which=recent.get(i);
                compactButton(rows,(history.favorite(which)?"Favorite    ":"")+history.label(which),
                        ()->{record=which;records=timeline=comparingRuns=false;render();},NORMAL);
            }
            return;
        }
        LinearLayout options=row();
        add(options,"Back",this::closeHistoryRecord);
        add(options,timeline?"Summary":"Timeline",()->{records=false;timeline=!timeline;render();});
        OpenDsBuilds.Plan replay=history.build(record);
        if(!replay.gear.isEmpty())add(options,"Save build",()->showBuild(builds.create(replay)),ACTION);
        add(options,"Pin run",()->{history.pin(record);render();});
        if(!history.pinned().isEmpty()) add(options,comparingRuns?"Hide pinned":"Compare",()->{comparingRuns=!comparingRuns;render();});
        LinearLayout marks=row();
        boolean saved=history.favorite(record), full=history.favorites()>=OpenDsHistory.MAX_FAVORITES;
        compactButton(marks,saved?"Remove favorite":full?"8 favorites saved":"Add favorite",
            ()->{history.toggleFavorite(record);render();},NAV).setEnabled(saved || !full);
        String best=history.best(record);
        if(!best.isEmpty())compactButton(marks,records?"Summary":"Personal bests",()->{
            timeline=false;records=!records;render();
        },NAV);
        text(rows,history.label(record),22,GOLD);
        text(rows,records?best:history.describe(record,timeline),21,TEXT);
        if(comparingRuns) {text(rows,"Pinned run",22,GOLD);text(rows,history.pinned(),21,TEXT);}
    }
    boolean controlsHistoryBack(int key) {
        // A paused history view owns Back until it returns to Pause. In live
        // play, keep B available to the game unless Select is held.
        return browsingPause && page==HISTORY && key==android.view.KeyEvent.KEYCODE_BUTTON_B;
    }
    private void closeHistoryRecord() {
        record=-1;
        timeline=comparingRuns=false;
        cursor=null;
        scroller.scrollTo(0,0);
        render();
    }
    private void footerAction(LinearLayout row,String label,Runnable action) {
        Button button=add(row,label,action,NAV);
        // Match the tallest label if larger text needs a second line.
        button.getLayoutParams().height=LayoutParams.MATCH_PARENT;
        button.setPadding(dp(5),dp(5),dp(5),dp(7));
        skin.size(button,21);
    }
    private LinearLayout detailActions(boolean inRun) {
        LinearLayout links=row();
        if (inRun) {
            footerAction(links,"Damage",()->requestDetails(1));
            footerAction(links,"Effects",()->requestDetails(2));
        }
        if(inRun || currentOf(33)<0)footerAction(links,"Quests",()->requestDetails(3));
        footerAction(links,"Builds",this::openBuilds);
        return links;
    }
    private void requestDetails(int kind) {
        request=kind;ticket=OpenDsCatalog.ticket(kind);
        selected=-1;pageIndex=0;cursor=null;
        keys=new String[0]; values=null;
        scroller.scrollTo(0,0);render();
    }
    /** Keep the gear columns independent so paging through items never hides a weapon. */
    private void showEquipment(String[] ids,String[] labels) {
        int focus=gearControls.indexOf(cursor);
        targets.removeAll(gearControls);
        gearControls.clear();
        if(focus>=0)cursor=null;
        equipment.removeAllViews();pendingIcons.clear();iconRequests.clear();
        if(ids.length==0)return;
        int before=targets.size();
        LinearLayout groups=rowIn(equipment);groups.setGravity(Gravity.TOP);
        String[] titles={"Weapons","Tomes","Items"};
        int capacity=listCapacity(216,51,6);
        for(int group=0;group<titles.length;group++) {
            List<Integer> entries=new ArrayList<>();
            for(int i=0;i<ids.length;i++) {
                int category=ids[i].startsWith("weapon/")?0:ids[i].startsWith("tome/")?1:2;
                if(category==group)entries.add(i);
            }
            LinearLayout column=side(groups,1);
            int count=Math.max(1,(entries.size()+capacity-1)/capacity);
            int index=gearPages[group]=Math.min(gearPages[group],count-1);
            final int slot=group;
            listHeader(column,titles[group],GOLD,index,count,next->{
                gearPages[slot]=next;showEquipment(keys,values);
            });
            if(entries.isEmpty())center(column,request==OpenDsCatalog.BANISHED?"None":"None equipped",19,MUTED);
            for(int n=index*capacity;n<Math.min(entries.size(),(index+1)*capacity);n++) {
                int i=entries.get(n);
                String key=ids[i], name=firstLine(labels[i]);
                TextView item=text(column,labels[i].trim(),20,TEXT);
                item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
                item.setCompoundDrawablePadding(dp(7));
                item.setMinHeight(dp(51));
                bindIcon(key,()->item.setCompoundDrawables(
                        icons.drawable(getResources(),key,symbol(key,name),dp(32)),null,null,null));
            }
        }
        gearControls.addAll(targets.subList(before,targets.size()));
        if(focus>=0 && focus<gearControls.size() && gearControls.get(focus).isEnabled())
            highlight(gearControls.get(focus));
    }
    void details(int revision, String[] ids, String[] labels) {
        if(revision==0 || revision!=ticket || ids.length!=labels.length) return;
        int kind=OpenDsCatalog.page(revision);
        if(request==0 && live!=null && !showingMenu()) {
            if(Arrays.equals(ids,keys) && Arrays.equals(values,labels))return;
            boolean gearPage=kind==OpenDsCatalog.EQUIPMENT && equipment!=null;
            if(!gearPage && (kind!=OpenDsCatalog.STATS || vitals==null))return;
            keys=ids;values=labels;
            live.setVisibility(ids.length==0?VISIBLE:GONE);
            (gearPage?equipment:vitals).setVisibility(ids.length==0?GONE:VISIBLE);
            if(gearPage)showEquipment(ids,labels);
            else if(ids.length>0)vitals.bind(ids,labels);
            return;
        }
        if (kind!=request || kind<1 || (kind>=TITLES.length && kind!=OpenDsCatalog.STANDINGS && !OpenDsCatalog.inspecting(kind))) return;
        if (Arrays.equals(ids,keys) && Arrays.equals(labels,values)) return;
        if (!Arrays.equals(ids,keys)) {selected=-1;pageIndex=0;}
        keys=ids;values=labels;
        render();
    }
    private static String firstLine(String s) {
        int line=s.indexOf('\n');return line<0?s:s.substring(0,line);
    }
    private static String rest(String s) {
        int line=s.indexOf('\n');return line<0?"":s.substring(line+1);
    }
    private void questPage() {
        LinearLayout tabs=row();
        for(int i=0;i<2;i++) {
            final boolean done=i==1;
            compactButton(tabs,done?"Completed":"Active",()->{
                completedQuests=done;pageIndex=0;cursor=null;render();
            },NAV).setSelected(done==completedQuests);
        }
        String tracked=plans.getString("trackedQuest","");
        if(tracked.startsWith("quest/")) {
            int done=Arrays.asList(keys).indexOf("done/"+tracked.substring(6));
            if(done>=0) {
                plans.edit().remove("trackedQuest").apply();
                center(rows,"Completed · "+firstLine(values[done]),18,GOLD);
            }
        }
        java.util.List<Integer> visible=new java.util.ArrayList<>();
        for(int i=0;i<keys.length;i++) {
            if(keys[i].startsWith("done/")!=completedQuests)continue;
            if(keys[i].equals(tracked))visible.add(0,i);else visible.add(i);
        }
        int size=listCapacity(170,100,4);
        int pages=Math.max(1,(visible.size()+size-1)/size);
        pageIndex=Math.max(0,Math.min(pageIndex,pages-1));
        listHeader(rows,"Quests",GOLD,pageIndex,pages,i->{pageIndex=i;cursor=null;render();});
        if(visible.isEmpty())center(rows,values==null?"Loading…":
                completedQuests?"No completed quests":"No active quests",22,MUTED);
        for(int i=pageIndex*size;i<Math.min(visible.size(),(pageIndex+1)*size);i++) {
            int idx=visible.get(i);
            String key=keys[idx],value=values[idx];
            boolean active=key.equals(tracked);
            LinearLayout line=row();
            LinearLayout info=side(line,3);
            text(info,firstLine(value),21,active?GOLD:TEXT);
            if(!rest(value).isEmpty())text(info,rest(value),18,MUTED);
            if(!completedQuests) compactButton(line,active?"Untrack":"Track",()->{
                plans.edit().putString("trackedQuest",active?"":key).apply();
                pageIndex=0;cursor=null;render();
            },NAV);
        }
        gap(rows);add(rows,"Back",()->requestDetails(0),NAV);
    }
    private void standings(){
        int count=listCapacity(150,42,10);
        int pages=Math.max(1,(keys.length+count-1)/count);
        pageIndex=Math.max(0,Math.min(pageIndex,pages-1));
        listHeader(rows,"Leaderboard",GOLD,pageIndex,pages,i->{pageIndex=i;cursor=null;render();});
        if(values==null || keys.length==0 || "status".equals(keys[0])){
            gap(rows);
            center(rows,values==null?"Loading scores…":keys.length==0?"No scores available":values[0],22,MUTED);
        }else{
            standingRow("Rank","Player","Kills",MUTED);
            for(int i=pageIndex*count;i<Math.min(keys.length,(pageIndex+1)*count);i++)
                standingRow(keys[i],firstLine(values[i]),rest(values[i]),TEXT);
        }
        gap(rows);
        setupDetail=add(rows,"Back",()->requestDetails(0),NAV);
        int play=currentOf(32);
        setupToken=play<0?0:commands[play];
    }
    private void standingRow(String rank,String player,String score,int color){
        LinearLayout line=row();
        for(int i=0;i<3;i++){
            TextView cell=new TextView(getContext());
            skin.font(cell,20,color);
            cell.setText(i==0?rank:i==1?player:score);
            cell.setSingleLine(true);
            cell.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.setGravity(Gravity.CENTER_VERTICAL|(i==2?Gravity.END:Gravity.START));
            line.addView(cell,new LayoutParams(0,dp(38),i==0?1:i==1?4:2));
        }
    }
    private void inspectRun() {
        LinearLayout tabs=row();
        int[] pages={OpenDsCatalog.EQUIPMENT,OpenDsCatalog.ATTRIBUTES,OpenDsCatalog.BANISHED};
        String[] labels={"Equipped","Stats","Banished"};
        for(int i=0;i<pages.length;i++) {
            final int tab=pages[i];
            compactButton(tabs,labels[i],()->requestDetails(tab),NAV).setSelected(request==tab);
        }
        compactButton(tabs,"Back",()->requestDetails(0),NAV);
        if(values==null || values.length==0) {
            gap(rows);
            center(rows,values==null?"Loading…":request==OpenDsCatalog.BANISHED?
                    "Nothing banished this run.":"No entries yet.",21,MUTED);
            return;
        }
        if(request!=OpenDsCatalog.ATTRIBUTES) {
            equipment=column();
            rows.addView(equipment,new LayoutParams(-1,-2));
            showEquipment(keys,values);
            return;
        }
        int capacity=2*listCapacity(156,40,8);
        int count=(values.length+capacity-1)/capacity;
        pageIndex=Math.min(pageIndex,count-1);
        listHeader(rows,"Stats",GOLD,pageIndex,count,next->{pageIndex=next;render();});
        LinearLayout pair=row();
        LinearLayout[] cols={side(pair,1),side(pair,1)};
        for(int i=pageIndex*capacity;i<Math.min(values.length,(pageIndex+1)*capacity);i++) {
            LinearLayout line=rowIn(cols[(i%capacity)/(capacity/2)]);
            text(side(line,3),firstLine(values[i]),18,TEXT);
            text(side(line,1),rest(values[i]),18,GOLD).setGravity(Gravity.END);
        }
    }
    private void detailPage() {
        if(OpenDsCatalog.inspecting(request)){inspectRun();return;}
        int kind=request;
        if(kind==OpenDsCatalog.STANDINGS){standings();return;}
        if (kind==3) {questPage();return;}
        if (kind<4) {
            title(TITLES[kind]);space(rows,10);
            if (values!=null && values.length>0) {
                for(String v:values) {
                    text(rows,firstLine(v),22,TEXT);
                    if (!rest(v).isEmpty()) text(rows,rest(v),19,MUTED);
                }
            } else { gap(rows);center(rows,values==null?"Loading…":EMPTY[kind],22,MUTED); }
            gap(rows);add(rows,"Back",()->requestDetails(0),NAV);return;
        }
        if(renaming || confirmDelete || pickHero)buildDialog();
        else if(editing)buildEditor();
        else buildLibrary();
    }
    Consumer<Boolean> keyboardFocus=enabled->{};
    private final OpenDsBuildStore builds;
    private OpenDsBuilds.Plan viewed;
    private boolean ownBuilds,editing,renaming,confirmDelete,pickHero;
    private int buildPage;
    private String feedback="";
    private void openBuilds() {
        viewed=builds.active;
        ownBuilds=viewed!=null && builds.custom.contains(viewed);
        editing=renaming=confirmDelete=pickHero=false;
        buildPage=ownBuilds?builds.custom.indexOf(viewed)/5:builds.presets.indexOf(viewed)/5;
        feedback="";
        requestDetails(OpenDsCatalog.PLAN);
    }
    private void showBuild(OpenDsBuilds.Plan b) {
        viewed=b;ownBuilds=builds.custom.contains(b);
        buildPage=(ownBuilds?builds.custom:builds.presets).indexOf(b)/5;
        editing=renaming=confirmDelete=pickHero=false;
        cursor=null;feedback="";requestDetails(OpenDsCatalog.PLAN);
    }
    private void closeBuildPage(){
        if(renaming || confirmDelete || pickHero){renaming=confirmDelete=pickHero=false;feedback="";cursor=null;render();}
        else if(editing)showBuild(viewed);
        else requestDetails(0);
    }
    private void shareBuild(boolean receive) {
        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        try {
            if(receive) {
                android.content.ClipData clip=clipboard.getPrimaryClip();
                CharSequence raw=clip==null || clip.getItemCount()==0?null:clip.getItemAt(0).getText();
                OpenDsBuilds.Plan b=raw==null?null:OpenDsBuilds.parse(raw.toString());
                if(b!=null){showBuild(builds.create(b));feedback="Imported a copy";render();return;}
                feedback="Copy an OpenDS build code first";
            } else {
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText(viewed.name,viewed.export()));
                feedback="Build code copied";
            }
        } catch(SecurityException e){feedback="Clipboard unavailable";}
        render();
    }
    private String buildGear(OpenDsBuilds.Plan b,int role) {
        List<String> names=new ArrayList<>();
        for(String id:b.gear.keySet())if(b.gear.get(id)==role) {
            int index=Arrays.asList(keys).indexOf(id);
            names.add(index>=0?firstLine(values[index]):OpenDsBuilds.display(id)+(id.startsWith("tome/")?" Tome":"")+(values==null?"":"*"));
        }
        return String.join(", ",names);
    }
    private void buildLibrary() {
        List<OpenDsBuilds.Plan> list=ownBuilds?builds.custom:builds.presets;
        int pages=Math.max(1,(list.size()+4)/5);
        buildPage=Math.min(buildPage,pages-1);
        int start=buildPage*5,end=Math.min(list.size(),start+5);
        if(!list.subList(start,end).contains(viewed))viewed=start<end?list.get(start):null;
        LinearLayout tabs=row();
        for(String tab:new String[]{"Presets","My builds"}) {
            boolean custom=tab.equals("My builds");
            compactButton(tabs,tab,()->{ownBuilds=custom;buildPage=0;feedback="";cursor=null;render();},NAV).setSelected(custom==ownBuilds);
        }
        compactButton(tabs,"New build",()->{showBuild(builds.create(new OpenDsBuilds.Plan("My build")));renaming=true;render();},ACTION);
        compactButton(tabs,"Import code",()->shareBuild(true),NAV);
        gap(rows);
        if(viewed==null)center(rows,"Create a build or customize a preset.",23,MUTED);
        else {
            OpenDsBuilds.Plan b=viewed;
            LinearLayout panes=row(), choices=side(panes,.40f), details=side(panes,.60f);
            for(int i=start;i<end;i++) {
                OpenDsBuilds.Plan option=list.get(i);
                Button button=add(choices,option.name,()->{viewed=option;feedback="";render();},NORMAL);
                skin.size(button,20);button.setSelected(option==b);
            }
            center(details,b.name,25,GOLD);
            String hero=b.hero.isEmpty()?"Any character":OpenDsBuilds.display(b.hero);
            center(details,hero+(b==builds.active?"  ·  In use":""),18,TEXT);
            boolean unavailable=false;
            for(int role=0;role<3;role++) {
                String gear=buildGear(b,role);
                if(gear.isEmpty())continue;
                unavailable|=gear.contains("*");
                TextView line=text(details,OpenDsBuilds.ROLES[role]+"   "+gear,17,role==0?GOLD:TEXT);
                line.setPadding(dp(6),dp(3),dp(4),dp(2));
            }
            if(unavailable)text(details,"* Missing from your unlocked gear",16,MUTED);
            LinearLayout actions=rowIn(details);
            compactButton(actions,b==builds.active?"Stop using":"Use build",()->{
                builds.active=b==builds.active?null:b;builds.save();feedback="";render();
            },ACTION).setEnabled(!b.gear.isEmpty());
            compactButton(actions,ownBuilds?"Edit":"Customize",()->{
                if(!ownBuilds)showBuild(builds.create(b));
                editing=true;requestDetails(OpenDsCatalog.PLAN);
            },NAV);
        }
        gap(rows);
        if(!feedback.isEmpty())center(rows,feedback,18,GOLD);
        LinearLayout footer=row();
        if(pages>1) {
            compactButton(footer,"‹",()->{buildPage--;feedback="";render();},NAV).setEnabled(buildPage>0);
            center(footer,(buildPage+1)+" / "+pages,18,TEXT).setLayoutParams(new LayoutParams(0,-2,.8f));
            compactButton(footer,"›",()->{buildPage++;feedback="";render();},NAV).setEnabled(buildPage+1<pages);
        }
        if(viewed!=null) {
            compactButton(footer,"Copy code",()->shareBuild(false),NAV);
            if(ownBuilds)compactButton(footer,"Duplicate",()->showBuild(builds.create(viewed)),NAV);
        }
        compactButton(footer,"Back",this::closeBuildPage,NAV);
    }
    private void buildDialog() {
        gap(rows);
        if(renaming) {
            center(rows,"Build name",24,GOLD);
            EditText input=new EditText(getContext());
            skin.font(input,24,TEXT);input.setSingleLine(true);input.setText(viewed.name);
            input.setGravity(Gravity.CENTER);
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
            rows.addView(input,new LayoutParams(-1,dp(58)));
            TextView error=center(rows,"",18,MUTED);
            Runnable save=()->{
                String name=input.getText().toString().trim();
                if(!OpenDsBuilds.validName(name)){error.setText("Enter a name without the | character.");return;}
                if(builds.taken(name,viewed)){error.setText("That name is already taken.");return;}
                viewed.name=name;builds.save();closeBuildPage();
            };
            input.setOnEditorActionListener((v,id,event)->{save.run();return true;});
            int originalFocus=getDescendantFocusability();
            setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
            input.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
                public void onViewAttachedToWindow(View v) {keyboardFocus.accept(true);}
                public void onViewDetachedFromWindow(View v){keyboardFocus.accept(false);setDescendantFocusability(originalFocus);}
            });
            keyboardFocus.accept(true);
            input.post(()->{if(input.isAttachedToWindow()){input.requestFocus();input.selectAll();}});
            LinearLayout controls=row();
            add(controls,"Cancel",this::closeBuildPage,NAV);add(controls,"Save name",save,ACTION);
        } else if(confirmDelete) {
            center(rows,"Delete "+viewed.name+"?",24,TEXT);
            LinearLayout controls=row();
            add(controls,"Cancel",this::closeBuildPage,NAV);
            add(controls,"Delete",()->{
                if(builds.active==viewed)builds.active=null;
                builds.custom.remove(viewed);builds.save();viewed=null;editing=confirmDelete=false;requestDetails(OpenDsCatalog.PLAN);
            },LEAVE);
        } else {
            center(rows,"Suggested character",23,GOLD);
            LinearLayout line=null;
            for(int i=0;i<OpenDsBuilds.HEROES.length;i++) {
                if(i%4==0)line=row();
                String hero=OpenDsBuilds.HEROES[i];
                Button option=compactButton(line,hero.isEmpty()?"Anyone":OpenDsBuilds.display(hero),()->{
                    viewed.hero=hero;builds.save();closeBuildPage();
                },NAV);
                skin.size(option,17);option.setSelected(hero.equals(viewed.hero));
            }
            compactButton(rows,"Cancel",this::closeBuildPage,NAV);
        }
        gap(rows);
    }
    private void buildEditor() {
        LinearLayout top=row();
        compactButton(top,"Rename",()->{renaming=true;cursor=null;render();},NAV);
        compactButton(top,viewed.hero.isEmpty()?"Character":OpenDsBuilds.display(viewed.hero),()->{pickHero=true;cursor=null;render();},NAV);
        compactButton(top,"Delete",()->{confirmDelete=true;cursor=null;render();},LEAVE);
        compactButton(top,"Done",this::closeBuildPage,ACTION);
        LinearLayout tabs=row();
        for(int n=4;n<=7;n++) {
            final int target=n;
            compactButton(tabs,n==7?"Chosen "+viewed.gear.size():TITLES[n],()->requestDetails(target),NAV).setSelected(n==request);
        }
        List<String> ids=new ArrayList<>();
        if(values!=null) {
            if(request==7)ids.addAll(viewed.gear.keySet());
            else ids.addAll(Arrays.asList(keys));
        }
        if(ids.isEmpty()){
            gap(rows);center(rows,values==null?"Loading…":"Choose gear from Weapons, Tomes or Items.",20,MUTED);gap(rows);return;
        }
        int pageCount=(ids.size()+4)/5;
        pageIndex=Math.min(pageIndex,pageCount-1);
        int start=pageIndex*5,end=Math.min(ids.size(),start+5);
        if(selected<start || selected>=end)selected=start;
        gap(rows);
        LinearLayout panes=row(),list=side(panes,.44f),inspection=side(panes,.56f);
        for(int i=start;i<end;i++){
            final int entry=i;
            String key=ids.get(i);int k=Arrays.asList(keys).indexOf(key);
            String name=k<0?OpenDsBuilds.display(key)+" *":firstLine(values[k]);
            Button button=compactButton(list,name,()->{selected=entry;render();},NORMAL);
            skin.size(button,18);
            if(k>=0)labelIcon(button,key,symbol(key,name),26);
            button.setSelected(i==selected);
        }
        String key=ids.get(selected);int idx=Arrays.asList(keys).indexOf(key);
        center(inspection,viewed.name,19,GOLD);
        center(inspection,idx<0?OpenDsBuilds.display(key):firstLine(values[idx]),23,TEXT);
        text(inspection,idx<0?"Not in your unlocked gear":rest(values[idx]),17,MUTED);
        for(int i=0;i<3;i++) {
            final int role=i;
            boolean chosen=viewed.gear.getOrDefault(key,-1)==i;
            Button button=compactButton(inspection,chosen?OpenDsBuilds.ROLES[i]+"  ·  Remove":OpenDsBuilds.ROLES[i],()->{
                if(chosen)viewed.gear.remove(key);else viewed.gear.put(key,role);
                builds.save();render();
            },NORMAL);
            skin.size(button,18);button.setSelected(chosen);
        }
        gap(rows);
        if(pageCount>1)listHeader(rows,"Gear",TEXT,pageIndex,pageCount,i->{pageIndex=i;selected=-1;render();});
    }
    private String symbol(String key,String title) {
        if (key.startsWith("tome/")) return "tome";
        if (key.startsWith("item/") && !title.equals("Aegis")) return "item";
        return title;
    }
    private String label(OpenDsRoute.Place p) {
        return p.name+"   "+Math.round(p.distance(route.x,route.z))+" m";
    }
    private int listCapacity(int reserved,int rowHeight,int maximum) {
        int height=getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels;
        return Math.max(1,Math.min(maximum,(height-dp(reserved))/dp(rowHeight)));
    }
    private Button compactButton(LinearLayout parent,String label,Runnable action,int role) {
        Button b=add(parent,label,action,role);
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        skin.size(b,21);
        b.setPadding(dp(7),0,dp(7),dp(2));
        LayoutParams p=(LayoutParams)b.getLayoutParams();
        p.height=dp(42);p.setMargins(dp(3),dp(2),dp(3),dp(2));
        return b;
    }
    private void pageArrow(LinearLayout parent,String what,int direction,boolean enabled,Runnable action) {
        Button b=compactButton(parent,direction<0?"‹":"›",action,NAV);
        LayoutParams p=(LayoutParams)b.getLayoutParams();p.weight=0;p.width=dp(43);
        skin.size(b,29);
        b.setEnabled(enabled);
        b.setContentDescription((direction<0?"Previous ":"Next ")+what);
    }
    private void listHeader(LinearLayout parent,String title,int color,int index,int count,java.util.function.IntConsumer change) {
        LinearLayout bar=rowIn(parent);
        if(count>1) pageArrow(bar,title,-1,index>0,()->change.accept(index-1));
        TextView text=new TextView(getContext());
        skin.font(text,count>1?21:24,color);
        text.setGravity(Gravity.CENTER);
        text.setText(count>1 ? title+"  "+(index+1)+"/"+count : title);
        bar.addView(text,new LayoutParams(0,dp(46),1));
        if(count>1) pageArrow(bar,title,1,index+1<count,()->change.accept(index+1));
    }

    private int railIndex() {
        return route.toolsLeft != (getLayoutDirection()==LAYOUT_DIRECTION_RTL) ? 0 : 1;
    }
    private void markerSettings() {
        title("Map markers");gap(rows);
        LinearLayout prefs=row();
        add(prefs,"Auto-clear",()->{
            route.autoClear=!route.autoClear;
            plans.edit().putBoolean("autoClear",route.autoClear).apply();
            render();
        }).setSelected(route.autoClear);
        String[] sizes={"Small","Normal","Large"};
        add(prefs,"Pins   "+sizes[route.markerSize],()->{
            route.mapLayout(route.toolsLeft,(route.markerSize+1)%sizes.length);
            plans.edit().putInt("markerSize",route.markerSize).remove("largePins").apply();
            render();
        });
        add(prefs,route.toolsLeft?"Tools   Left":"Tools   Right",()->{
            route.toolsLeft=!route.toolsLeft;
            plans.edit().putBoolean("toolsLeft",route.toolsLeft).apply();
            // The rail is hidden on this page. Keep the map and its gesture state attached.
            removeView(rail);
            addView(rail,railIndex(),rail.getLayoutParams());
            render();
        });
        LinearLayout combat=row();
        String[] modes={"Off","Dots","Heat","Direction"};
        add(combat,"Enemies   "+modes[route.radarMode],()->{
            route.radarMode=(route.radarMode+1)%modes.length;
            plans.edit().putInt("radarMode",route.radarMode).apply();
            render();
        });
        add(combat,"Boss health",()->{
            route.bossBars=!route.bossBars;
            plans.edit().putBoolean("bossBars",route.bossBars).apply();
            render();
        }).setSelected(route.bossBars);
        LinearLayout filter=row();
        add(filter,route.filter==null?"All landmarks":route.filter,()->{
            route.cycleFilter();discoveryPage=0;render();
        });
        add(filter,"Clear visited",()->{route.clearVisited();render();}).setEnabled(!route.stops.isEmpty());
        gap(rows);
        LinearLayout zoom=row();
        add(zoom,"Zoom out",()->{route.step(false);render();}).setEnabled(route.zoom>route.minimumZoom());
        add(zoom,"Reset view",()->{route.defaults();render();}).setEnabled(route.preferredZoom!=1 || route.overview || route.panX!=0 || route.panY!=0);
        add(zoom,"Zoom in",()->{route.step(true);render();}).setEnabled(route.zoom<4);
        gap(rows);
        LinearLayout nav=row();
        add(nav,"Back",()->{markerOptions=false;render();},NAV);
        add(nav,"Map",()->select(MAP),NAV);
    }
    private void routeLabel(int id,Button button) {
        button.setMaxLines(2);
        button.setAutoSizeTextTypeUniformWithConfiguration(12,Math.round(21*skin.scale),1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        routeLabels.put(id,button);
    }
    private void route() {
        if(markerOptions) {markerSettings();return;}
        LinearLayout actions=row();
        add(actions,"Shortest route",()->{route.shortest();stopPage=0;render();},ACTION).setEnabled(route.stops.size()>1);
        add(actions,"Next stop",()->{route.advance();stopPage=0;render();}).setEnabled(route.stops.size()>1);
        add(actions,"Clear route",()->{route.clearStops();discoveryPage=0;render();}).setEnabled(!route.stops.isEmpty());
        LinearLayout panes=row();panes.setGravity(Gravity.TOP);
        LinearLayout stops=side(panes,1), options=side(panes,1);
        List<OpenDsRoute.Place> available=new ArrayList<>();
        for(OpenDsRoute.Place p:route.known.values())
            if(!route.stops.contains(p.id) && route.matches(p)) available.add(p);
        int capacity=listCapacity(196,46,OpenDsRoute.LIMIT);
        int stopCount=Math.max(1,(route.stops.size()+capacity-1)/capacity);
        int discoveryCount=Math.max(1,(available.size()+capacity-1)/capacity);
        stopPage=Math.min(stopPage,stopCount-1);
        discoveryPage=Math.min(discoveryPage,discoveryCount-1);
        listHeader(stops,stopCount>1?"Stops":"Route   "+route.stops.size()+" / "+OpenDsRoute.LIMIT,
                GOLD,stopPage,stopCount,i->{stopPage=i;render();});
        listHeader(options,route.filter==null?"Discovered":route.filter,
                TEXT,discoveryPage,discoveryCount,i->{discoveryPage=i;render();});
        if(route.stops.isEmpty()) {
            space(stops,22);
            center(stops,"Tap a landmark or hold the map to place a waypoint.",21,MUTED);
        }
        for(int n=stopPage*capacity;n<Math.min(route.stops.size(),(stopPage+1)*capacity);n++) {
            int id=route.stops.get(n);
            OpenDsRoute.Place p=route.known.get(id);
            if(p==null)continue;
            LinearLayout line=rowIn(stops);
            Button stop=compactButton(line,(n+1)+".  "+label(p),()->{route.prioritize(id);stopPage=0;render();},NORMAL);
            routeLabel(id,stop);stop.setSelected(n==0);
            Button remove=compactButton(line,"×",()->{route.toggle(id);render();},NORMAL);
            remove.setContentDescription("Remove "+p.name);
            LayoutParams rp=(LayoutParams)remove.getLayoutParams();rp.width=dp(43);rp.weight=0;
        }
        for(int n=discoveryPage*capacity;n<Math.min(available.size(),(discoveryPage+1)*capacity);n++) {
            OpenDsRoute.Place p=available.get(n);
            Button add=compactButton(options,label(p),()->{
                route.toggle(p.id);stopPage=Math.max(0,(route.stops.size()-1)/capacity);render();
            },NORMAL);
            routeLabel(p.id,add);add.setContentDescription("Add "+label(p));
            add.setEnabled(route.stops.size()<OpenDsRoute.LIMIT);labelIcon(add,null,p.category,26);
        }
        if(available.isEmpty()) {
            space(options,22);
            center(options,route.stops.isEmpty()?"No discoveries yet.":"No other landmarks in this view.",20,MUTED);
        }
        gap(rows);
        LinearLayout footer=row();
        add(footer,"Markers",()->{markerOptions=true;render();},NAV);
        if(route.hasOverview) add(footer,route.overview?"Nearby map":"Stage map",()->{route.switchView();select(MAP);},NAV);
        add(footer,"Map",()->select(MAP),NAV);
    }
    // A tap can finish after Unity has replaced the choice list. Capture the
    // immutable token at view creation so that entry 0 cannot change meaning.
    private Runnable choiceTap(int index) {
        int token=commands[index];
        return ()->{if(index<commands.length && commands[index]==token)choose(index);};
    }
    private void choose(int i) {
        if(i<0 || i>=commands.length)return;
        if(!OpenDsOffers.enabled(kinds[i]))return;
        if(confirmation.submit(kinds[i],commands[i]))listener.onChoice(commands[i]);
        else render();
    }
    private String choiceLabel(int index) {
        String label=OpenDsLabels.choice(names[index],OpenDsOffers.card(kinds[index]));
        if(!confirmation.pending(commands[index]))return label;
        if(kinds[index]==OpenDsOffers.UNLOCK_BUY)return "Confirm purchase";
        return "Confirm " + label;
    }
    private Button choice(LinearLayout parent,int index,int role) {
        Button b=add(parent,choiceLabel(index),choiceTap(index),role);
        String tool=firstLine(names[index]).split("  +",2)[0];
        int color=tool.equals("Banish")?0xffbd373b:tool.equals("Skip")?0xff329b38:
                tool.equals("Refresh") || tool.equals("Reroll")?0xff327ec0:0;
        if(color!=0 && (OpenDsOffers.count(kinds)>0 || scene.startsWith("Chest")))b.setBackground(skin.surface(NORMAL,color));
        b.setEnabled(OpenDsOffers.enabled(kinds[index]));
        return b;
    }
    private int offerPage;
    // The last card remains the anchor while the cursor visits tools or changes layout.
    private int offerAnchor=-1;
    private Button offerTools;
    private final java.util.Map<Button,Integer> offerIndices=new java.util.HashMap<>();
    private int[] lastOfferCommands;
    private void offers(int count) {
        // Utility actions can be interleaved with upgrades. Keep the original
        // indices so every icon, layout and Take uses the same Unity token.
        int[] items=new int[count];
        for(int i=0,n=0;i<kinds.length;i++) if(OpenDsOffers.card(kinds[i]))items[n++]=i;
        if(!Arrays.equals(lastOfferCommands,commands)){offerPage=0;offerAnchor=-1;}
        lastOfferCommands=commands;
        int capacity=Math.max(2,listCapacity(145,95,3));
        int pages=(count+capacity-1)/capacity;
        offerPage=Math.min(offerPage,pages-1);
        int start=offerPage*capacity,end=Math.min(count,start+capacity);
        LinearLayout header=row();
        boolean hasLayouts=count>=2 && count<=4;
        offerColumns=hasLayouts && plans.getBoolean("offerColumns",true);
        showComparison=plans.getBoolean("showOfferComparison",true);
        if(offerColumns) {
            OfferColumns pair=new OfferColumns();
            rows.addView(pair);
            LayoutParams panels=new LayoutParams(-1,-2,1);
            panels.setMargins(0,dp(5),0,dp(9));
            pair.setLayoutParams(panels);
            // Keep Unity order and one submit target per offer, including
            // unavailable cards. Keep focus on the same item across layout changes.
            for(int index:items)offerPanel(pair,index,count);
        } else {
            for(int n=start;n<end;n++)offerRow(items[n]);
        }
        // Register the header last so the controller starts on an offer.
        boolean canSwitch=hasLayouts && !stockOffers;
        int switchWidth=dp(compact() || pages>1 ? 115 : 150);
        // Reserve matching space so changing pages or modes never shifts the title.
        if(canSwitch) {
            Button comparison=compactButton(header,showComparison?"Hide comparison":"Show comparison",()->{
                plans.edit().putBoolean("showOfferComparison",!showComparison).apply();
                cursor=null;render();
            },NAV);
            comparison.setMaxLines(1);
            comparison.setAutoSizeTextTypeUniformWithConfiguration(dp(10),dp(16),1,android.util.TypedValue.COMPLEX_UNIT_PX);
            LayoutParams left=(LayoutParams)comparison.getLayoutParams();
            left.width=switchWidth;left.weight=0;
        }
        if(!offerColumns && pages>1)pageArrow(header,"offers",-1,offerPage>0,()->changeOfferPage(-1));
        boolean armed=OpenDsOffers.armed(kinds);
        String heading=armed ? "Banish an upgrade" :
            OpenDsOffers.index(kinds,OpenDsOffers.BUY)>=0 || OpenDsOffers.index(kinds,OpenDsOffers.UNAFFORDABLE)>=0
            ? "Buy an item" : scene;
        if(showComparison && builds.active!=null && !builds.active.gear.isEmpty() && !armed && currentOf(OpenDsOffers.TAKE)>=0)
            heading=builds.active.name;
        boolean paged=!offerColumns && pages>1;
        TextView caption=center(header,paged?heading+"  "+(offerPage+1)+"/"+pages:heading,paged?24:30,armed?GOLD:TEXT);
        caption.setLayoutParams(new LayoutParams(0,dp(46),1));
        caption.setMaxLines(1);
        caption.setAutoSizeTextTypeUniformWithConfiguration(dp(13),Math.max(dp(14),Math.round(caption.getTextSize())),1,android.util.TypedValue.COMPLEX_UNIT_PX);
        if(!offerColumns && pages>1)pageArrow(header,"offers",1,offerPage+1<pages,()->changeOfferPage(1));
        if(canSwitch) {
            Button layout=compactButton(header,offerColumns?"Use rows":"Use columns",this::toggleOfferLayout,NAV);
            skin.size(layout,compact() || pages>1 ? 17 : 19);
            LayoutParams p=(LayoutParams)layout.getLayoutParams();
            p.width=switchWidth;p.weight=0;
        }
        LinearLayout tools=row();
        for(int i=0;i<commands.length;i++) if(!OpenDsOffers.card(kinds[i])) {
            Button tool=choice(tools,i,kinds[i]==OpenDsOffers.CANCEL?ACTION:NORMAL);
            if(tool.isEnabled() && (offerTools==null || kinds[i]==OpenDsOffers.CANCEL ||
                    kinds[i]==OpenDsOffers.BANISH))offerTools=tool;
            toolLabel(tool,names[i]);
        }
        Button inspect=add(tools,"Inspect",()->{
            confirmation.cancel();
            Arrays.fill(gearPages,0);requestDetails(OpenDsCatalog.EQUIPMENT);
        },NAV);
        skin.size(inspect,21);
        Button original=add(tools,stockOffers?"Hide game UI":"Game UI",()->{
            stockOffers=!stockOffers;cursor=null;drawnOffer=0;render();
        },NAV);
        skin.size(original,21);
        // A disabled card must not shift the first A press onto a paid tool.
        if(!stockOffers) {
            if(offerAnchor>=0) {
                for(Button b:targets) if(b.isEnabled() && offerIndices.getOrDefault(b,-1)==offerAnchor) {
                    highlight(b);break;
                }
            }
            if(cursor==null)for(Button b:targets) {
                if(b.isEnabled() && offerIndices.containsKey(b)){highlight(b);break;}
            }
            if(cursor==null && armed && offerTools!=null)highlight(offerTools);
            if(cursor==null)focusFirst();
        }
        // LinearLayout measures the tallest label first, then stretches
        // all siblings to that height when a price needs another line.
        for(int i=0;i<tools.getChildCount();i++)
            tools.getChildAt(i).getLayoutParams().height=LayoutParams.MATCH_PARENT;
        if(tools.getChildCount()==1) {
            tools.setGravity(Gravity.CENTER);
            LayoutParams p=(LayoutParams)tools.getChildAt(0).getLayoutParams();
            p.width=dp(270);p.weight=0;
        }
    }
    private void toggleOfferLayout() {
        plans.edit().putBoolean("offerColumns",!offerColumns).apply();
        int slot=0;
        for(int i=0;i<offerAnchor;i++)if(OpenDsOffers.card(kinds[i]))slot++;
        if(offerAnchor>=0)offerPage=slot/Math.max(2,listCapacity(145,95,3));
        cursor=null;render();
    }
    private void changeOfferPage(int delta) {
        offerPage+=delta;offerAnchor=-1;
        cursor=null;scroller.scrollTo(0,0);render();
    }
    private void toolLabel(Button button,String label) {
        skin.size(button,21);
        if(!label.contains("\n"))return;
        button.setContentDescription(label);
        String detail=rest(label);
        if(detail.contains(" · "))detail=detail.replace(" left · "," · ");
        android.text.SpannableString lines=new android.text.SpannableString(firstLine(label)+"\n"+detail);
        lines.setSpan(new android.text.style.RelativeSizeSpan(.78f),firstLine(label).length()+1,
                lines.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        button.setText(lines);
        button.setPadding(dp(4),dp(4),dp(4),dp(6));
        button.setMinHeight(dp(54));
    }
    private int accent(int i) {return colors!=null && colors[i]!=0 ? colors[i] : TEXT;}
    private int cardColor(int index) {
        int rgb=accent(index);
        return android.graphics.Color.rgb(android.graphics.Color.red(rgb)/5,
                android.graphics.Color.green(rgb)/5,android.graphics.Color.blue(rgb)/5);
    }
    private void offerIcon(LinearLayout parent,int index,String[] fields,int size) {
        LinearLayout icon=column();
        icon.setGravity(Gravity.CENTER_HORIZONTAL);
        parent.addView(icon,new LayoutParams(dp(size+38),-2));
        // Reserve the same baseline for an offer with no rarity label.
        TextView rarity=center(icon,fields.length>1?fields[fields.length-1]:"",17,accent(index));
        rarity.setPadding(0,0,0,dp(2));
        rarity.setMaxLines(1);
        rarity.setHeight(dp(21));
        rarity.setAutoSizeTextTypeUniformWithConfiguration(dp(10),Math.max(dp(11),Math.round(rarity.getTextSize())),
                1,android.util.TypedValue.COMPLEX_UNIT_PX);
        ImageView image=picture(icon,"choice/"+commands[index],fields[0],size);
        image.setBackground(skin.offerArt(accent(index)));
        image.setPadding(dp(3),dp(3),dp(3),dp(3));
    }
    private OpenDsOfferInfo context(int index,String[] fields) {
        return new OpenDsOfferInfo(!showComparison || offerInfo==null?null:offerInfo[index],fields.length>2?fields[1]:"",builds.active);
    }
    private void sharedStat(LinearLayout parent,OpenDsOfferInfo info) {
        if(info.shared.isEmpty())return;
        TextView hint=text(parent,info.shared,17,info.role==0?GOLD:info.role==1?0xff8ceaca:info.role==2?0xff9ecaff:info.role==4?0xffffab86:MUTED);
        hint.setGravity(offerColumns?Gravity.CENTER_HORIZONTAL:Gravity.START);
        hint.setPadding(dp(4),dp(3),dp(4),0);
    }
    private void offerStats(LinearLayout parent,String description) {
        if(description.isEmpty())return;
        if(showComparison)description=OpenDsOfferInfo.deltas(description);
        TextView stats=text(parent,description,offerColumns?18:20,TEXT);
        stats.setGravity(offerColumns?Gravity.CENTER_HORIZONTAL:Gravity.START);
        if(offerColumns) {
            // Keep both values and their arrow together under the stat name.
            String[] lines=description.split("\n");
            for(int i=0;i<lines.length;i++) {
                int arrow=lines[i].indexOf('→');
                int colon=lines[i].lastIndexOf(':',arrow);
                if(colon>0)lines[i]=lines[i].substring(0,colon)+"\n"+
                        lines[i].substring(colon+1).trim().replace(' ','\u00a0').replace("\u00a0("," (");
            }
            description=String.join("\n",lines);
        }
        stats.setPadding(dp(4),dp(2),dp(4),dp(2));
        // A stat transition uses the game's sprite arrow. Ordinary prose,
        // including signed percentages, stays in its original text color.
        android.text.SpannableString styled=new android.text.SpannableString(description);
        for(int a=description.indexOf('→');a>=0;a=description.indexOf('→',a+1)) {
            int end=description.indexOf('\n',a);
            if(end<0)end=description.length();
            if(end>a+1 && !description.substring(a,end).contains(" (-"))styled.setSpan(new android.text.style.ForegroundColorSpan(0xff64f46a),
                    a+1,end,android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        stats.setText(styled);
    }
    // Both layouts use one full-card action for touch, TalkBack and the controller.
    private LinearLayout offerCard(LinearLayout parent,int index,String label,OpenDsOfferInfo info) {
        FrameLayout card=new FrameLayout(getContext());
        LayoutParams p=offerColumns?new LayoutParams(0,-1,1):new LayoutParams(-1,-2,1);
        p.setMargins(dp(3),offerColumns?0:dp(4),dp(3),offerColumns?0:dp(4));
        parent.addView(card,p);
        Button take=button("",choiceTap(index),OFFER);
        take.setBackground(skin.surface(OFFER,cardColor(index)));
        boolean enabled=OpenDsOffers.enabled(kinds[index]);
        take.setEnabled(enabled);
        take.setContentDescription(OpenDsOffers.action(kinds[index])+" "+(showComparison?OpenDsOfferInfo.deltas(label):label)+
                (info.detail.isEmpty()?"":", "+info.detail)+(info.shared.isEmpty()?"":", "+info.shared));
        card.addView(take,new FrameLayout.LayoutParams(-1,-1));
        targets.add(take);offerIndices.put(take,index);
        LinearLayout body=new LinearLayout(getContext());
        body.setOrientation(offerColumns?VERTICAL:HORIZONTAL);
        if(!enabled)body.setAlpha(.62f);
        body.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        card.addView(body,new FrameLayout.LayoutParams(-1,-2,offerColumns?Gravity.TOP:Gravity.CENTER_VERTICAL));
        return body;
    }
    private void offerRow(int index) {
        String label=choiceLabel(index);
        String[] fields=firstLine(label).split("  +",3);
        OpenDsOfferInfo info=context(index,fields);
        LinearLayout body=offerCard(rows,index,label,info);
        boolean enabled=OpenDsOffers.enabled(kinds[index]);
        body.setPadding(dp(12),dp(6),dp(14),dp(6));
        offerIcon(body,index,fields,compact()?46:60);
        LinearLayout details=side(body,1);
        // Keep a shared first baseline even with a second line of stats.
        details.setPadding(0,dp(3),0,0);
        LinearLayout line=rowIn(details);
        TextView name=text(line,fields[0],26,TEXT);
        name.setLayoutParams(new LayoutParams(0,-2,1));
        name.setPadding(dp(4),dp(2),dp(4),dp(3));
        if(!info.detail.isEmpty()) {
            TextView level=text(line,info.detail,18,GOLD);
            level.setGravity(Gravity.END);
            level.setLayoutParams(new LayoutParams(-2,-2));
        }
        offerStats(details,rest(label));
        sharedStat(details,info);
        String action=OpenDsOffers.status(kinds[index]);
        if(!action.isEmpty()) {
            TextView status=center(body,action,21,enabled?GOLD:MUTED);
            LayoutParams cell=new LayoutParams(dp(100),-2);
            cell.gravity=Gravity.CENTER_VERTICAL;
            status.setLayoutParams(cell);
        }
    }
    // Reserve only the lines the longest translated heading actually needs.
    private final class OfferColumns extends LinearLayout {
        final List<TextView> titles=new ArrayList<>(), details=new ArrayList<>();
        OfferColumns() {super(OpenDsPages.this.getContext());setBaselineAligned(false);}
        private void align(List<TextView> group,int width) {
            int height=0;
            for(TextView view:group) {
                if(view.getText().length()==0)continue;
                view.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                height=Math.max(height,view.getMeasuredHeight());
            }
            for(TextView view:group)view.getLayoutParams().height=height;
        }
        @Override protected void onMeasure(int w,int h) {
            if(getChildCount()>0) {
                FrameLayout card=(FrameLayout)getChildAt(0);
                View panel=(View)titles.get(0).getParent();
                LayoutParams lp=(LayoutParams)card.getLayoutParams();
                int width=MeasureSpec.getSize(w)/getChildCount()-lp.leftMargin-lp.rightMargin-
                        panel.getPaddingLeft()-panel.getPaddingRight()-1;
                if(width>0){align(titles,width);align(details,width);}
            }
            super.onMeasure(w,h);
        }
    }
    private void offerPanel(OfferColumns pair,int index,int count) {
        String label=choiceLabel(index);
        String[] fields=firstLine(label).split("  +",3);
        OpenDsOfferInfo info=context(index,fields);
        LinearLayout panel=offerCard(pair,index,label,info);
        panel.setPadding(dp(10),dp(count>3 || compact()?14:25),dp(10),dp(12));
        boolean narrow=count>3 || compact();
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        offerIcon(panel,index,fields,narrow?46:76);
        TextView name=center(panel,fields[0],narrow?20:23,TEXT);
        pair.titles.add(name);
        name.setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);
        name.setPadding(dp(3),dp(12),dp(3),dp(6));
        TextView level=center(panel,info.detail,18,GOLD);
        pair.details.add(level);
        level.setPadding(0,0,0,dp(4));
        offerStats(panel,rest(label));
        sharedStat(panel,info);
        String action=OpenDsOffers.status(kinds[index]);
        if(!action.isEmpty())center(panel,action,20,OpenDsOffers.enabled(kinds[index])?GOLD:MUTED);
    }
    private int currentOf(int chosen) {
        for(int i=0;i<kinds.length;i++) if(kinds[i]==chosen)return i;
        return -1;
    }
    private void stageChoose(int index,int destination) {
        if(stagePending!=0 || index<0 || index>=commands.length || !OpenDsOffers.enabled(kinds[index]))return;
        int sent=commands[index];
        stagePending=sent;stageExpected=firstLine(names[index]);stageExpectedKind=kinds[index];
        stageDestination=destination;stageMoveFocus=0;
        if(kinds[index]==3)stagePage=-1;
        choose(index);
        // Do not submit an old tier or Start token while changing the map.
        for(Button button:targets)if(!"Back".contentEquals(button.getText()))button.setEnabled(false);
        postDelayed(()->{
            if(stagePending==sent && "Stage and tier".equals(scene)) {
                stagePending=0;stageDestination=0;stageMoveFocus=0;render();
            }
        },800);
    }
    private void stage(int current,int tier) {
        setupDetail=rows;setupToken=commands[current];
        stageTierButton=stageStartButton=null;
        if(stagePeek>=names.length || (stagePeek>=0 && kinds[stagePeek]!=30))stagePeek=-1;
        title("Stage and tier");
        ArrayList<Integer> list=new ArrayList<>();
        for(int i=0;i<kinds.length;i++)if(kinds[i]==3 || kinds[i]==8 || kinds[i]==30)list.add(i);
        int capacity=3,pages=Math.max(1,(list.size()+capacity-1)/capacity);
        if(stagePage<0)stagePage=Math.max(0,list.indexOf(current))/capacity;
        stagePage=Math.min(stagePage,pages-1);
        if(pages>1)listHeader(rows,"Stages",TEXT,stagePage,pages,n->{stagePage=n;stageMoveFocus=3;cursor=null;render();});
        space(rows,8);
        LinearLayout maps=row();
        Button mapFocus=null;
        for(int n=stagePage*capacity;n<Math.min(list.size(),(stagePage+1)*capacity);n++) {
            final int i=list.get(n);
            boolean locked=kinds[i]==30;
            String key="choice/"+commands[i];
            OpenDsStageCard card=new OpenDsStageCard(getContext(),skin,icons,key,firstLine(names[i]),locked);
            Button b=add(maps,button(card,firstLine(names[i])+(locked?"\nLocked":""),()->{
                if(kinds[i]==30){stagePeek=i;stageMoveFocus=3;cursor=null;render();}
                else if(i==current){
                    if(stagePeek>=0){stagePeek=-1;stageMoveFocus=1;cursor=null;render();}
                    else if(stageTierButton!=null)highlight(stageTierButton);
                }
                else {stagePeek=-1;stageChoose(i,1);}
            },NORMAL));
            b.getLayoutParams().height=dp(compact()?110:146);
            b.setSelected(i==current);skin.size(b,compact()?24:28);
            bindIcon(key,b::invalidate);
            if(i==(stagePeek>=0?stagePeek:current))mapFocus=b;
        }
        LinearLayout details=column();
        rows.addView(details,new LayoutParams(-1,0,1));
        space(details,8);
        if(stagePeek>=0) {
            String why=rest(names[stagePeek]);
            center(details,why.isEmpty()?"This stage is locked.":why,compact()?18:20,TEXT);
        } else {
            LinearLayout tiers=rowIn(details);
            TextView label=text(tiers,"Tier",23,GOLD);
            label.setLayoutParams(new LayoutParams(dp(52),-2));
            int firstLocked=-1;
            for(int i=0;i<kinds.length;i++)if(kinds[i]==4 || kinds[i]==9 || kinds[i]==31) {
                final int index=i;
                Button b=compactButton(tiers,names[i],()->{
                    if(index==tier){if(stageStartButton!=null)highlight(stageStartButton);}
                    else stageChoose(index,2);
                },NORMAL);
                b.setEnabled(kinds[i]!=31);b.setSelected(i==tier);
                b.getLayoutParams().height=dp(44);skin.size(b,22);
                if(i==tier)stageTierButton=b;
                if(kinds[i]==31 && firstLocked<0)firstLocked=i;
            }
            LinearLayout summary=rowIn(details);
            if(!run.isEmpty()) {
                TextView info=text(side(summary,1),run,compact()?17:19,TEXT);
                info.setMaxLines(2);info.setEllipsize(android.text.TextUtils.TruncateAt.END);
            }
            if(firstLocked>=0 && !compact()) {
                int previousTier=-1;
                for(int i=0;i<firstLocked;i++)if(kinds[i]==4 || kinds[i]==9)previousTier=i;
                String step=previousTier>=0?names[previousTier]:"the preceding tier";
                text(side(summary,1),"Complete "+step+" to unlock "+names[firstLocked]+".",18,MUTED);
            }
            int previous=currentOf(72),next=currentOf(73);
            if(previous>=0 || next>=0) {
                if(!compact())gap(details);
                LinearLayout music=compact()?rowIn(side(summary,1)):rowIn(details);
                TextView name=text(music,"Music",compact()?17:21,GOLD);
                name.setSingleLine(true);name.setLayoutParams(new LayoutParams(dp(compact()?56:72),-2));
                Button left=compactButton(music,"‹",()->choose(previous),NAV);
                left.setContentDescription("Previous track");left.setEnabled(previous>=0);
                String track=rest(names[previous>=0?previous:next]);
                TextView song=center(music,track,compact()?17:20,TEXT);song.setLayoutParams(new LayoutParams(0,-2,3));
                song.setSingleLine(true);song.setEllipsize(android.text.TextUtils.TruncateAt.END);
                Button right=compactButton(music,"›",()->choose(next),NAV);
                right.setContentDescription("Next track");right.setEnabled(next>=0);
            }
        }
        LinearLayout footer=row();
        int back=currentOf(39),start=currentOf(10),challenge=currentOf(70);
        if(challenge<0)challenge=currentOf(71);
        if(back>=0)compactButton(footer,"Back",choiceTap(back),NAV);
        if(stagePeek>=0)compactButton(footer,"Back to "+names[current],()->{stagePeek=-1;stagePage=-1;stageMoveFocus=3;cursor=null;render();},NAV);
        else {
            if(challenge>=0) {
                Button b=compactButton(footer,"Challenges",choiceTap(challenge),NAV);
                b.setEnabled(kinds[challenge]==70);
            }
            if(start>=0)stageStartButton=compactButton(footer,"Start run",choiceTap(start),ACTION);
        }
        space(rows,16);
        if(stageMoveFocus==2 && stageStartButton!=null)highlight(stageStartButton);
        else if(stageMoveFocus==1 && stageTierButton!=null)highlight(stageTierButton);
        else if(mapFocus!=null)highlight(mapFocus);
        if(stagePending!=0)for(Button button:targets)if(!"Back".contentEquals(button.getText()))button.setEnabled(false);
    }
    private void stageChallenges() {
        setupDetail=rows;setupToken=commands[0];
        ArrayList<Integer> options=new ArrayList<>();
        for(int i=0;i<kinds.length;i++)if(kinds[i]==74 || kinds[i]==75 || kinds[i]==77)options.add(i);
        int capacity=compact()?4:6,pages=Math.max(1,(options.size()+capacity-1)/capacity);
        challengePage=Math.min(challengePage,pages-1);
        listHeader(rows,"Challenges",TEXT,challengePage,pages,n->{challengePage=n;cursor=null;render();});
        gap(rows);
        Button selected=null,first=null;
        for(int n=challengePage*capacity;n<Math.min(options.size(),(challengePage+1)*capacity);n+=2) {
            LinearLayout line=row();
            for(int col=0;col<2;col++) {
                if(n+col>=options.size()){line.addView(new Space(getContext()),new LayoutParams(0,1,1));continue;}
                int index=options.get(n+col);
                Button b=compactButton(line,names[index],choiceTap(index),NORMAL);
                b.getLayoutParams().height=dp(compact()?56:66);skin.size(b,compact()?21:23);
                b.setEnabled(kinds[index]!=77);b.setSelected(kinds[index]==75);
                if(first==null && b.isEnabled())first=b;
                if(kinds[index]==75)selected=b;
            }
        }
        gap(rows);
        LinearLayout footer=row();
        int none=currentOf(78),done=currentOf(76);
        if(none>=0)compactButton(footer,"No challenge",choiceTap(none),NAV);
        if(done>=0)compactButton(footer,"Done",choiceTap(done),ACTION);
        space(rows,16);
        if(selected!=null)highlight(selected);else if(first!=null)highlight(first);
    }
    private void inspectPaused(int destination) {
        browsingPause=true;
        if(destination==HISTORY) { record=-1; historyPage=0; }
        select(destination);
    }

    /** Retain each Unity choice's original index even when the menu order differs. */
    private final class PauseChoice {
        final String title;
        final Runnable action;
        final int order,role;
        final boolean enabled;
        PauseChoice(String title,int order,Runnable action) {
            this.title=title;this.order=order;this.action=action;role=LARGE;enabled=true;
        }
        PauseChoice(int index) {
            String label=names[index].trim();
            int position=25,style=LARGE;
            switch(label.toLowerCase(Locale.ROOT)) {
                case "resume": label="Resume";position=0;style=PRIMARY;break;
                case "settings": label="Settings";position=10;break;
                case "map": label="Map on top";position=20;break;
                case "restart": label="Restart";position=40;break;
                case "exit": case "leave game": case "quit":
                    label="Leave game";position=50;style=LEAVE;break;
            }
            title=label;order=position;role=style;
            enabled=kinds[index]!=LOCKED;
            action=()->choose(index);
        }
    }

    private void pauseMenu() {
        List<PauseChoice> actions=new ArrayList<>();
        for(int i=0;i<commands.length;i++) {
            if(!OpenDsLabels.inventoryCount(names[i])) actions.add(new PauseChoice(i));
        }
        if(route.radius>0) actions.add(new PauseChoice("Map below",30,()->inspectPaused(MAP)));
        // A shortened menu can still show the local pages. Never synthesize a Unity command.
        boolean runHere=actions.size()<6;
        if(runHere) actions.add(new PauseChoice("Run",12,()->inspectPaused(RUN)));
        boolean gearHere=actions.size()<6;
        if(gearHere) actions.add(new PauseChoice("Gear",13,()->inspectPaused(GEAR)));
        boolean historyHere=actions.size()<6;
        if(historyHere) actions.add(new PauseChoice("History",14,()->inspectPaused(HISTORY)));
        boolean questsHere=actions.size()<6;
        if(questsHere) actions.add(new PauseChoice("Quests",15,()->requestDetails(3)));
        boolean planHere=actions.size()<6;
        if(planHere) actions.add(new PauseChoice("Builds",16,this::openBuilds));
        actions.sort((a,b)->Integer.compare(a.order,b.order));
        int pageCount=(actions.size()+5)/6;
        pausePage=Math.min(pausePage,pageCount-1);
        int start=6*pausePage,end=Math.min(start+6,actions.size());
        for(int i=start;i<end;i+=2) {
            LinearLayout pair=row();
            LayoutParams line=new LayoutParams(-1,0,1);
            line.setMargins(dp(14),dp(i==start?10:4),dp(14),dp(4));
            pair.setLayoutParams(line);
            for(int n=i;n<Math.min(i+2,end);n++) {
                PauseChoice choice=actions.get(n);
                Button b=add(pair,choice.title,choice.action,choice.role);
                b.setEnabled(choice.enabled);
                skin.size(b,compact()?31:37);
                b.setMinHeight(dp(compact()?60:74));
                LayoutParams box=(LayoutParams)b.getLayoutParams();
                box.height=LayoutParams.MATCH_PARENT;
                box.setMargins(dp(9),dp(5),dp(9),dp(5));
                if(choice.role==PRIMARY && choice.enabled) {
                    cursor=b;
                    b.setActivated(true);
                }
            }
        }
        LinearLayout tools=row();
        ((LayoutParams)tools.getLayoutParams()).setMargins(dp(18),0,dp(18),0);
        if(pageCount>1) add(tools,"More",()->{pausePage=(pausePage+1)%pageCount;render();},NAV);
        if(!runHere) add(tools,"Run",()->inspectPaused(RUN),NAV);
        if(!gearHere) add(tools,"Gear",()->inspectPaused(GEAR),NAV);
        if(!historyHere) add(tools,"History",()->inspectPaused(HISTORY),NAV);
        if(runHere && gearHere) {
            add(tools,"Damage",()->requestDetails(1),NAV);
            add(tools,"Effects",()->requestDetails(2),NAV);
        }
        if(!questsHere) add(tools,"Quests",()->requestDetails(3),NAV);
        if(!planHere) add(tools,"Builds",this::openBuilds,NAV);
        option(tools,"Panel",this::openQuick);
    }
    private void clearHeroes() {
        if(heroes==null)return;
        heroes=null;heroDetails=null;
        heroPanel.removeAllViews();heroPanel.setVisibility(GONE);
        scroller.setVisibility(VISIBLE);
    }
    // Only the slots preceding another landmark need a fixed height. Fit long
    // translations inside the slot without reducing normal-sized labels.
    private void heroSlot(TextView view,int height) {
        view.getLayoutParams().height=dp(height);
        view.setGravity(Gravity.START|Gravity.TOP);
        view.setAutoSizeTextTypeUniformWithConfiguration(dp(12),Math.max(dp(13),Math.round(view.getTextSize())),
                1,android.util.TypedValue.COMPLEX_UNIT_PX);
    }
    private void heroGear(LinearLayout parent,String key,String label,String name,String description,boolean last) {
        // Reserve the icon and text origins before artwork arrives. A missing
        // weapon or a short tooltip must never pull the passive upward.
        LinearLayout line=rowIn(parent);
        line.setGravity(Gravity.TOP);
        line.setPadding(dp(14),dp(5),dp(14),dp(5));
        int height=compact()?82:104,heading=compact()?24:29;
        if(last)line.setMinimumHeight(dp(height));
        else line.getLayoutParams().height=dp(height);
        if(name.isEmpty() && description.isEmpty())return;
        picture(line,key,null,compact()?48:60).setContentDescription(label);
        LinearLayout slot=side(line,1);
        slot.setPadding(dp(10),0,0,0);
        TextView title=text(slot,name.isEmpty()?label:label+" · "+name,compact()?21:24,GOLD);
        title.setPadding(0,0,0,0);
        heroSlot(title,heading);
        if(!description.isEmpty()) {
            TextView body=text(slot,description,compact()?18:20,TEXT);
            body.setPadding(0,dp(3),0,0);
            if(!last)heroSlot(body,height-heading-10);
        }
    }
    // Pick a saturated color from the actual portrait, then lift dark values
    // so the name stays legible against the sheet. Never sample locked art.
    private static int portraitAccent(android.graphics.Bitmap art){
        if(art==null || art.isRecycled())return GOLD;
        float best=.12f,hue=0;
        float[] hsv=new float[3];
        for(int y=0;y<art.getHeight();y+=Math.max(1,art.getHeight()/16))
            for(int x=0;x<art.getWidth();x+=Math.max(1,art.getWidth()/16)){
                int pixel=art.getPixel(x,y);
                if(android.graphics.Color.alpha(pixel)<180)continue;
                android.graphics.Color.colorToHSV(pixel,hsv);
                float score=hsv[1]*hsv[2];
                if(score>best){best=score;hue=hsv[0];}
            }
        return best>.12f?android.graphics.Color.HSVToColor(new float[]{hue,.42f,1f}):GOLD;
    }
    private void lockedPortrait(LinearLayout title,int index,boolean unknown) {
        ImageView view=new ImageView(getContext());
        int size=dp(compact()?48:60);
        title.addView(view,new LayoutParams(size,size));
        view.setContentDescription(unknown?"Unknown character":"Locked character");
        // Never substitute another hero or expose a hidden character's outline.
        view.setImageBitmap(icons.silhouette(null));
        if(!unknown) {
            String key="choice/"+commands[index];
            bindIcon(key,()->{
                android.graphics.Bitmap portrait=icons.live(key);
                if(portrait!=null)view.setImageBitmap(icons.silhouette(portrait));
            });
        }
    }
    private void heroSheet() {
        int i=heroes.current;
        String[] data=heroes.fields;
        LinearLayout title=rowIn(heroPanel);
        title.setPadding(dp(14),0,dp(14),0);
        title.getLayoutParams().height=dp(compact()?55:69);
        if(heroes.locked(i))lockedPortrait(title,i,data[0].startsWith("?"));
        else picture(title,"choice/"+commands[i],null,compact()?48:60);
        LinearLayout caption=side(title,1);
        caption.setPadding(dp(10),0,0,0);
        TextView name=text(caption,data[0],compact()?28:32,GOLD);
        if(!heroes.locked(i) && plans.getBoolean("heroAccent",true)){
            String key="choice/"+commands[i];
            bindIcon(key,()->name.setTextColor(portraitAccent(icons.live(key))));
        }
        name.setPadding(0,0,0,0);
        heroSlot(name,compact()?31:38);
        String subtitle=heroes.locked(i)?"Locked":data[1];
        TextView rank=text(caption,subtitle,19,MUTED);
        rank.setPadding(0,0,0,0);
        heroSlot(rank,compact()?23:25);
        heroDetails=new ScrollView(getContext());heroDetails.setFillViewport(true);
        heroPanel.addView(heroDetails,new LayoutParams(-1,0,1));
        LinearLayout content=column();heroDetails.addView(content);

        String description=!data[7].isEmpty()?data[7]:data[2].equals(data[6])?"":data[2];
        if(description.isEmpty() && heroes.locked(i) && data[0].startsWith("?"))
            description="This character is still hidden.";
        TextView summary=text(content,description,compact()?19:22,data[7].isEmpty()?TEXT:GOLD);
        summary.setPadding(dp(14),dp(9),dp(14),dp(6));
        // A locked requirement has no gear below it and may use the whole sheet.
        if(!heroes.locked(i))heroSlot(summary,compact()?68:88);
        if(!heroes.locked(i)) {
            heroGear(content,"weaponpreview/"+commands[i],"Weapon",data[3],data[4],false);
            heroGear(content,"passivepreview/"+commands[i],"Passive",data[5],data[6],true);
        }
        gap(content);
        String[] record=heroes.locked(i)?null:history.heroRecord(data[0]);
        if(record!=null) {
            LinearLayout line=rowIn(content);
            resultValue(line,"Wins",record[0]);
            resultValue(line,"Best kills",record[1]);
            resultValue(line,"Longest run",record[2]);
        }
    }
    private void unlocks() {
        ArrayList<Integer> entries=new ArrayList<>();
        LinearLayout tabs=row();
        for(int i=0;i<kinds.length;i++) {
            int kind=kinds[i];
            if(kind==34 || kind==35)entries.add(i);
            if(kind==36 || kind==37) {
                Button tab=compactButton(tabs,names[i],choiceTap(i),NAV);
                tab.setSelected(kind==37);
                skin.size(tab,18);
            }
        }
        if(tabs.getChildCount()==0)rows.removeView(tabs);
        int selected=currentOf(35);
        int columns=getWidth()>=dp(530)?3:2;
        int capacity=columns*listCapacity(230,54,4);
        int pages=Math.max(1,(entries.size()+capacity-1)/capacity);
        if(unlockPage<0)unlockPage=Math.max(0,entries.indexOf(selected))/capacity;
        unlockPage=Math.min(unlockPage,pages-1);
        listHeader(rows,"Unlocks",TEXT,unlockPage,pages,index->{
            unlockPage=index;confirmation.cancel();cursor=null;render();
        });
        LinearLayout gridLine=null;
        for(int n=unlockPage*capacity;n<Math.min(entries.size(),(unlockPage+1)*capacity);n++) {
            if(n%columns==0)gridLine=row();
            int i=entries.get(n);
            String[] data=names[i].split("\n",3);
            String state=data.length<2?"":data[1];
            String label=state.isEmpty() || state.equals("Owned") ? data[0] : data[0]+"\n"+state;
            Button tile=compactButton(gridLine,label,choiceTap(i),NORMAL);
            tile.setSelected(selected==i);
            tile.getLayoutParams().height=dp(50);
            skin.size(tile,19);
            tile.setMaxLines(2);tile.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if(state.equals("Locked"))tile.setTextColor(MUTED);
            else labelIcon(tile,"choice/"+commands[i],null,32);
        }
        if(gridLine!=null)while(gridLine.getChildCount()<columns)gridLine.addView(new Space(getContext()),new LayoutParams(0,1,1));
        gap(rows);
        if(selected>=0) {
            String[] data=names[selected].split("\n",3);
            center(rows,data[0]+(data.length>1?" · "+data[1]:""),24,GOLD);
            if(data.length>2 && !data[2].isEmpty()) {
                setupDetail=center(rows,data[2],21,TEXT);
                setupToken=commands[selected];
            }
        } else if(entries.isEmpty())center(rows,"Select an item on the upper screen.",21,MUTED);
        gap(rows);
        LinearLayout action=row();
        for(int i=0;i<kinds.length;i++) {
            if(kinds[i]>=34 && kinds[i]<=37)continue;
            choice(action,i,kinds[i]==OpenDsOffers.UNLOCK_BUY?ACTION:NAV);
        }
        if(action.getChildCount()==0)rows.removeView(action);
    }

    private void chest() {
        // Only the live Take button carries reward data. In the opening
        // phase the game may offer just Open or have no clickable target.
        int take=currentOf(OpenDsOffers.CHEST_TAKE);
        if(take<0)take=currentOf(6);
        gap(rows);
        if(take>=0) {
            String item=scene.substring("Chest".length()).trim();
            String label=firstLine(names[take]);
            String prefix="Take "+item;
            // Reserve the icon slot while the live texture is in flight.
            LinearLayout art=column();
            int size=compact()?48:65;
            rows.addView(art,new LayoutParams(-1,dp(size)));
            picture(art,"choice/"+commands[take],null,size);
            title(item.isEmpty()?"Chest":item);
            if(label.startsWith(prefix)) {
                String rarity=label.substring(prefix.length()).trim();
                if(!rarity.isEmpty())center(rows,rarity,22,accent(take));
            }
            String detail=rest(names[take]);
            if(!detail.isEmpty())center(rows,detail,22,TEXT);
        } else title(commands.length==0?"Opening chest…":"Chest");
        gap(rows);
        // Unity enumeration order varies. Keep Open and Take in the first
        // slot and bind every displayed button to its original command.
        int primary=take>=0?take:currentOf(OpenDsOffers.CHEST_OPEN);
        LinearLayout line=commands.length==0?null:row();
        if(primary>=0) {
            Button button=choice(line,primary,PRIMARY);
            if(primary==take)button.setText("Take");
            button.setMinHeight(dp(compact()?60:76));
            if(button.isEnabled())highlight(button);
        }
        for(int i=0;i<commands.length;i++) {
            if(i==primary)continue;
            Button button=choice(line,i,kinds[i]==OpenDsOffers.CHEST?LEAVE:NAV);
            button.setMinHeight(dp(compact()?60:76));
        }
        gap(rows);
    }

    private void openHistory(int index) {
        historyOverlay=true;
        historyPage=0;record=index;records=timeline=comparingRuns=false;
        cursor=null;scroller.scrollTo(0,0);render();
    }
    private void leaveHistory() {
        if(record>=0){closeHistoryRecord();return;}
        historyOverlay=false;cursor=null;scroller.scrollTo(0,0);render();
    }
    private void decision() {
        title(scene);
        if(!nearby.isEmpty())center(rows,nearby,19,MUTED);
        gap(rows);
        int exit=OpenDsOffers.exit(kinds);
        for(int i=0;i<kinds.length;i++) {
            if(i==exit)continue;
            Button b=choice(rows,i,confirmation.pending(commands[i]) ? ACTION : NORMAL);
            b.setSingleLine(false);
            b.setMaxLines(5);
            if(kinds[exit]==OpenDsOffers.LEAVE)labelIcon(b,"choice/"+commands[i],"item",36);
        }
        gap(rows);
        LinearLayout bottom=row();
        choice(bottom,exit,NAV);
        if(!stockOffers)focusFirst();
        add(bottom,stockOffers?"Hide game UI":"Game UI",()->{
            confirmation.cancel();stockOffers=!stockOffers;cursor=null;drawnOffer=0;render();
        },NAV);
    }

    final OpenDsControlLogic controls=new OpenDsControlLogic();
    private int settingsTab,settingsPage,editingRow=-1,swapButton=-1;
    private boolean quick,stockSettings,confirmReset;
    private final java.util.Map<Button,SeekBar> sliders=new java.util.HashMap<>();
    private final Runnable dim=()->{if(scene.isEmpty() && page==MAP)setAlpha(.42f);};
    void interaction(){
        removeCallbacks(dim);
        if(getAlpha()!=1f)setAlpha(1f);
        if(plans.getBoolean("idleDim",false))postDelayed(dim,30000);
    }
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN)interaction();
        return super.dispatchTouchEvent(event);
    }
    private boolean settingsScene(){return "Settings".equals(scene) && kinds.length>0 && kinds[0]==100;}
    private boolean settingsOpen(){return quick || settingsScene();}
    boolean stickNavigation(){
        return settingsOpen() || (showingMenu() && (drawnSetup!=0 || drawnOffer!=0 || "Paused".equals(scene))) || browsingPause;
    }
    boolean stickMap(){return !showingMenu() && page==MAP;}
    void panStick(float x,float y){if(stickMap()){route.pan(-x*.045f,y*.045f);map.invalidate();interaction();}}
    private void openQuick(){quick=true;settingsTab=6;resetOptions();}
    private void resetOptions(){
        cursor=null;editingRow=swapButton=-1;settingsPage=0;confirmReset=false;scroller.scrollTo(0,0);render();
    }
    private void setOption(int index,int op) {
        if(!settingsScene() || index<0 || index>=commands.length)return;
        int token=OpenDsControlLogic.command(commands[index],op);
        if(token!=0)listener.onChoice(token);
    }
    private void settingsBack(){
        if(confirmReset || editingRow>=0 || swapButton>=0){confirmReset=false;editingRow=swapButton=-1;cursor=null;render();}
        else if(quick){quick=false;resetOptions();}
        else if(stockSettings){stockSettings=false;resetOptions();}
        else setOption(0,1);
    }
    private Button option(LinearLayout row,String name,Runnable action){
        Button b=compactButton(row,name,action,NAV);
        skin.size(b,18);
        b.setMaxLines(2);
        return b;
    }
    private void localSetting(LinearLayout body,String label,String value,Runnable change) {
        LinearLayout line=rowIn(body);
        TextView t=text(line,label,18,TEXT);t.setLayoutParams(new LayoutParams(0,-2,1));
        option(line,value,()->{change.run();render();});
    }
    private void toggle(LinearLayout body,String label,String key,boolean fallback) {
        boolean value=plans.getBoolean(key,fallback);
        localSetting(body,label,value?"On":"Off",()->plans.edit().putBoolean(key,!value).apply());
    }
    private void panelOptions(LinearLayout body) {
        if(settingsPage==0) {
            int profile=OpenDsMapOptions.profile(route);
            String[] modes={"Quality","Balanced","Eco 60","Battery"};
            localSetting(body,"Performance",modes[profile],()->OpenDsMapOptions.setProfile(route,(profile+1)%4));
            boolean north=OpenDsMapOptions.northUp(route);
            localSetting(body,"Map orientation",north?"North up":"Heading up",()->OpenDsMapOptions.setNorthUp(route,!north));
            boolean auto=OpenDsMapOptions.autoBossZoom(route);
            localSetting(body,"Boss zoom",auto?"Automatic":"Manual",()->OpenDsMapOptions.setAutoBossZoom(route,!auto));
            localSetting(body,"Tools",route.toolsLeft?"Left":"Right",()->{
                route.mapLayout(!route.toolsLeft,route.markerSize);plans.edit().putBoolean("toolsLeft",route.toolsLeft).apply();
                removeView(rail);addView(rail,railIndex(),rail.getLayoutParams());
            });
            localSetting(body,"Marker size",new String[]{"Small","Medium","Large"}[route.markerSize],()->{
                route.mapLayout(route.toolsLeft,(route.markerSize+1)%3);plans.edit().putInt("markerSize",route.markerSize).apply();
            });
            localSetting(body,"Map zoom",String.format(Locale.ROOT,"%.1f×",route.zoom),()->{
                route.zoomTo(route.zoom>=4?1:route.zoom+.5f);
            });
        } else if(settingsPage==1) {
            boolean toggle=plans.getBoolean("toggleFocus",false);
            localSetting(body,"Panel focus",toggle?"Tap Select":"Hold Select",()->{
                controls.clear();plans.edit().putBoolean("toggleFocus",!toggle).apply();
            });
            toggle(body,"Touch feedback","panelHaptics",true);
            toggle(body,"Button sounds","panelSound",true);
            toggle(body,"Dim after 30 seconds","idleDim",false);
            toggle(body,"Character accent","heroAccent",true);
            localSetting(body,"Enemy markers",new String[]{"Off","Dots","Heat","Direction"}[route.radarMode],()->{
                route.radarMode=(route.radarMode+1)%4;plans.edit().putInt("radarMode",route.radarMode).apply();});
        } else {
            String map=OpenDsControlLogic.normalized(plans.getString("panelButtons",""));
            center(body,swapButton<0?"Choose two buttons to swap":"Swap "+OpenDsControlLogic.NAMES[swapButton]+" with…",18,TEXT);
            LinearLayout line=null;
            for(int i=0;i<8;i++){
                if(i%2==0)line=rowIn(body);
                final int n=i;
                option(line,OpenDsControlLogic.NAMES[i]+" → "+OpenDsControlLogic.NAMES[map.charAt(i)-'0'],()->{
                    if(swapButton<0)swapButton=n;
                    else {plans.edit().putString("panelButtons",OpenDsControlLogic.swap(map,swapButton,n)).apply();swapButton=-1;}
                    render();
                }).setSelected(i==swapButton);
            }
            option(body,"Reset panel buttons",()->{plans.edit().remove("panelButtons").apply();swapButton=-1;render();});
        }
    }
    private void settingsControls(){
        sliders.clear();
        if(stockSettings){
            gap(rows);center(rows,"Settings are on the upper screen.",22,TEXT);
            add(rows,"Use lower screen",this::settingsBack,NAV);gap(rows);return;
        }
        if(!quick){setupToken=commands[0];setupDetail=rows;}
        if(confirmReset) {
            gap(rows);center(rows,settingsTab==2?"Restore gamepad bindings?":"Restore game settings?",24,TEXT);
            LinearLayout line=row();option(line,"Cancel",this::settingsBack);
            option(line,"Restore",()->{confirmReset=false;setOption(0,settingsTab==2?3:2);render();});gap(rows);return;
        }
        if(editingRow>0 && editingRow<names.length){
            String[] item=names[editingRow].split("\t",-1);
            center(rows,item[2],25,GOLD);
            String[] buttons={"A","B","X","Y","LB","RB","LT","RT","L3","R3"};
            boolean bind=kinds[editingRow]==104;
            int count=bind?buttons.length:item.length-5;
            LinearLayout line=null;
            for(int i=0;i<count;i++){
                if(i%2==0)line=row();
                final int value=i;
                String name=bind?buttons[i]:item[i+5];
                option(line,name,()->{setOption(editingRow,value);editingRow=-1;cursor=null;render();}).setSelected(name.equals(item[4]));
            }
            gap(rows);option(rows,"Back",this::settingsBack);return;
        }
        String[] sections={"Game","Display","Controls","Audio","Effects","Other","Panel"};
        LinearLayout panes=row(),tabs=side(panes,.25f),body=side(panes,.75f);
        panes.setLayoutParams(new LayoutParams(-1,-2,1));
        if(quick) {
            for(int i=0;i<3;i++){
                final int part=i;
                option(tabs,new String[]{"Map","Panel","Buttons"}[i],()->{settingsPage=part;swapButton=-1;cursor=null;render();}).setSelected(settingsPage==i);
            }
        } else for(int i=0;i<sections.length;i++) {
            final int tab=i;
            option(tabs,sections[i],()->{settingsTab=tab;resetOptions();}).setSelected(settingsTab==i);
        }
        int pages=3;
        if(settingsTab==6)panelOptions(body);
        else {
            List<Integer> visible=new ArrayList<>();
            for(int i=1;i<names.length;i++)if(names[i].startsWith(settingsTab+"\t"))visible.add(i);
            int capacity=5;
            pages=Math.max(1,(visible.size()+capacity-1)/capacity);
            settingsPage=Math.min(settingsPage,pages-1);
            if(visible.isEmpty())center(body,"Additional options are in Game UI.",19,MUTED);
            for(int n=settingsPage*capacity;n<Math.min(visible.size(),(settingsPage+1)*capacity);n++)settingsRow(body,visible.get(n));
            if(settingsTab==2 || settingsTab==5)
                option(body,settingsTab==2?"Restore gamepad bindings":"Restore game settings",()->{confirmReset=true;cursor=null;render();});
        }
        LinearLayout footer=row();
        if(!quick && pages>1) {
            option(footer,"‹",()->{settingsPage--;swapButton=-1;render();}).setEnabled(settingsPage>0);
            TextView pageNo=center(footer,(settingsPage+1)+" / "+pages,17,TEXT);
            pageNo.setLayoutParams(new LayoutParams(0,-2,.7f));
            option(footer,"›",()->{settingsPage++;swapButton=-1;render();}).setEnabled(settingsPage+1<pages);
        }
        if(!quick)option(footer,"Game UI",()->{stockSettings=true;cursor=null;render();});
        option(footer,"Back",this::settingsBack);
    }
    private void settingsRow(LinearLayout body,int index) {
        String[] fields=names[index].split("\t",-1);
        if(fields.length<5)return;
        LinearLayout line=rowIn(body);
        boolean enabled=fields[3].equals("1");
        TextView label=text(line,fields[2],17,enabled?TEXT:MUTED);
        label.setLayoutParams(new LayoutParams(0,-2,1.4f));
        int ticket=commands[index];
        if(kinds[index]==102 && fields.length>=8){
            float min=Float.parseFloat(fields[5]),max=Float.parseFloat(fields[6]);
            boolean whole=fields[7].equals("1");
            SeekBar slider=new SeekBar(getContext());slider.setMax(1000);
            slider.setProgress(OpenDsControlLogic.slider(Float.parseFloat(fields[4]),min,max));
            slider.setEnabled(enabled);line.addView(slider,new LayoutParams(0,dp(44),1.5f));
            Button value=option(line,fields[4],()->setOption(index,Math.min(1000,slider.getProgress()+50)));
            value.setEnabled(enabled);sliders.put(value,slider);slider.setTag(index);
            boolean[] cancelled={false};
            slider.setOnTouchListener((v,event)->{
                int action=event.getActionMasked();
                if(action==android.view.MotionEvent.ACTION_DOWN)cancelled[0]=false;
                if(action==android.view.MotionEvent.ACTION_CANCEL || action==android.view.MotionEvent.ACTION_POINTER_DOWN)cancelled[0]=true;
                return false;
            });
            slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar s){}
                public void onProgressChanged(SeekBar s,int progress,boolean user){
                    float n=min+(max-min)*progress/1000f;
                    value.setText(whole?String.valueOf(Math.round(n)):String.format(Locale.ROOT,"%.2f",n));
                }
                public void onStopTrackingTouch(SeekBar s){
                    if(!cancelled[0] && s.isAttachedToWindow() && index<commands.length && commands[index]==ticket)
                        setOption(index,s.getProgress());
                }
            });
        } else if(kinds[index]==101 && fields.length>=7) {
            int pos=Integer.parseInt(fields[5]),count=Integer.parseInt(fields[6]);
            option(line,"‹",()->setOption(index,1001)).setEnabled(enabled && pos>0);
            TextView t=center(line,fields[4],17,enabled?TEXT:MUTED);t.setLayoutParams(new LayoutParams(0,-2,1.4f));
            option(line,"›",()->setOption(index,1002)).setEnabled(enabled && pos+1<count);
        } else option(line,fields[4],()->{editingRow=index;cursor=null;render();}).setEnabled(enabled);
        {
            Button reset=option(line,"↺",()->setOption(index,1003));
            reset.setContentDescription("Reset "+fields[2]);reset.setEnabled(enabled);
            reset.setLayoutParams(new LayoutParams(dp(42),dp(40)));
        }
    }

    private void resultValue(LinearLayout line,String label,String value) {
        LinearLayout column=side(line,1);
        center(column,value,compact()?25:31,TEXT);
        center(column,label,compact()?17:20,MUTED);
    }
    private void runResults() {
        String[] result=history.results(reportRecord);
        gap(rows);
        if(result!=null) {
            center(rows,result[0],compact()?31:38,GOLD);
            center(rows,result[1]+"  ·  "+result[2],compact()?20:24,TEXT);
            gap(rows);
            LinearLayout stats=row();
            resultValue(stats,"Kills",result[3]);
            resultValue(stats,"Bosses",result[4]);
            resultValue(stats,"Damage",result[5]);
            resultValue(stats,"Biggest hit",result[6]);
        } else {
            title("Run ended");
            if(reportRecord>=0)center(rows,history.describe(reportRecord,false),20,TEXT);
            else center(rows,"Run statistics unavailable",20,MUTED);
        }
        gap(rows);
        if(reportRecord>=0){
            OpenDsBuilds.Plan replay=history.build(reportRecord);
            LinearLayout actions=row();
            compactButton(actions,"Run details",()->openHistory(reportRecord),NAV);
            if(!replay.gear.isEmpty())compactButton(actions,"Save build",()->showBuild(builds.create(replay)),ACTION);
        }
        detailActions(true);
    }
    private int languagePage=-1;
    private void languages() {
        int back=currentOf(62),selected=currentOf(61);
        if(back<1)return;
        int capacity=compact()?6:8;
        int pages=(back+capacity-1)/capacity;
        if(languagePage<0)languagePage=Math.max(0,selected)/capacity;
        languagePage=Math.min(languagePage,pages-1);
        listHeader(rows,"Language",TEXT,languagePage,pages,n->{languagePage=n;cursor=null;render();});
        gap(rows);
        Button first=null,active=null;
        for(int start=languagePage*capacity;start<Math.min(back,(languagePage+1)*capacity);start+=2) {
            LinearLayout line=row();
            for(int i=start;i<start+2;i++) {
                if(i>=back){line.addView(new Space(getContext()),new LayoutParams(0,1,1));continue;}
                Button b=compactButton(line,names[i],choiceTap(i),NORMAL);
                b.setSelected(i==selected);
                if(first==null)first=b;
                if(i==selected)active=b;
            }
        }
        gap(rows);
        compactButton(row(),"Back",choiceTap(back),NAV);
        // Leave the center of Back above Android’s bottom gesture target.
        space(rows,26);
        setupDetail=rows;setupToken=commands[0];
        if(first!=null)highlight(active!=null?active:first);
    }
    private int questPageIndex,questDetail=-1,questFocus=-1;
    private void questBack() {
        if (questDetail<0) { choose(currentOf(69));return; }
        questFocus=questDetail;questDetail=-1;cursor=null;render();
    }
    private void questBrowser() {
        int selected=currentOf(64),back=currentOf(69),sort=currentOf(68);
        if (selected<0 || back<0) return;
        setupDetail=rows;setupToken=commands[0];
        if (questDetail>=0 && questDetail<names.length && kinds[questDetail]>=65 && kinds[questDetail]<=67) {
            int index=questDetail;
            String[] data=names[index].split("\t",-1);
            center(rows,names[selected],23,MUTED);
            gap(rows);
            center(rows,data[0],compact()?24:29,TEXT);
            center(rows,data[1],26,GOLD);
            gap(rows);
            if(data.length>2 && !data[2].isEmpty())center(rows,data[2],23,TEXT);
            if(data.length>3 && !data[3].isEmpty())center(rows,data[3],22,GOLD);
            if(kinds[index]==67)center(rows,"Claimed",21,MUTED);
            gap(rows);
            LinearLayout actions=row();
            Button close=compactButton(actions,"Back",this::questBack,NAV);
            highlight(kinds[index]==66?compactButton(actions,"Claim",choiceTap(index),ACTION):close);
            space(rows,24);
            return;
        }
        ArrayList<Integer> entries=new ArrayList<>();
        for(int i=0;i<kinds.length;i++)if(kinds[i]>=65 && kinds[i]<=67)entries.add(i);
        int capacity=compact()?3:4;
        int pages=Math.max(1,(entries.size()+capacity-1)/capacity);
        questPageIndex=Math.min(questPageIndex,pages-1);
        listHeader(rows,"Quests",TEXT,questPageIndex,pages,n->{questPageIndex=n;questFocus=-1;cursor=null;render();});
        LinearLayout body=row();
        // Category positions must not depend on the number of objectives.
        body.setGravity(Gravity.TOP);
        LinearLayout sections=side(body,1),items=side(body,2.5f);
        Button focus=null;
        for(int i=0;i<kinds.length;i++)if(kinds[i]==63 || kinds[i]==64) {
            Button tab=compactButton(sections,names[i],choiceTap(i),NAV);
            tab.setSelected(i==selected);
            tab.getLayoutParams().height=dp(compact()?31:39);
            skin.size(tab,compact()?16:18);
            if(i==selected)focus=tab;
        }
        if(entries.isEmpty())center(items,"No quests in this category",20,MUTED);
        for(int n=questPageIndex*capacity;n<Math.min(entries.size(),(questPageIndex+1)*capacity);n++) {
            int i=entries.get(n);
            String[] data=names[i].split("\t",-1);
            String status=kinds[i]==66?"Ready to claim":kinds[i]==67?"Claimed":data[1];
            Button entry=compactButton(items,data[0]+"\n"+status,()->{questDetail=i;cursor=null;render();},kinds[i]==66?ACTION:NORMAL);
            entry.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            entry.setPadding(dp(10),0,dp(8),0);
            entry.setMaxLines(3);entry.setEllipsize(android.text.TextUtils.TruncateAt.END);
            entry.getLayoutParams().height=dp(compact()?70:80);
            skin.size(entry,compact()?17:19);
            if(i==questFocus || (questFocus<0 && n==questPageIndex*capacity))focus=entry;
        }
        gap(rows);
        LinearLayout footer=row();
        compactButton(footer,"Back",this::questBack,NAV);
        if(sort>=0)compactButton(footer,kinds[sort]==68 && names[sort].endsWith("last")?"Sort by quest":"Completed last",choiceTap(sort),NAV);
        if(focus!=null)highlight(focus);
    }
    private void menu() {
        if("Stage challenges".equals(scene)){stageChallenges();return;}
        if("Language".equals(scene)){languages();return;}
        if("Quests".equals(scene)){questBrowser();return;}
        if(settingsOpen()){
            settingsControls();
            if(cursor==null && !stockSettings){
                for(Button b:targets)if(b.isSelected() && b.isEnabled()){highlight(b);break;}
                if(cursor==null)focusFirst();
            }
            return;
        }
        if(historyOverlay) {
            if(record<0) {
                LinearLayout bar=row();
                compactButton(bar,"Back",this::leaveHistory,NAV);
                center(side(bar,3),"Run history",25,TEXT);
            }
            historyRecords();focusFirst();return;
        }
        if(OpenDsOffers.decision(kinds)){decision();return;}
        if("Chest".equals(scene) || scene.startsWith("Chest  ")) {chest();return;}
        if("Unlocks".equals(scene)) {unlocks();return;}
        if("Character".equals(scene)) {
            OpenDsHeroes model=new OpenDsHeroes(names,kinds);
            if(!model.roster.isEmpty()) {
                heroes=model;
                scroller.setVisibility(GONE);heroPanel.setVisibility(VISIBLE);
                if(heroes.current>=0)heroSheet();else {gap(heroPanel);center(heroPanel,"Select a character",26,TEXT);gap(heroPanel);}
                return;
            }
        }
        int upgrades=OpenDsOffers.count(kinds);
        if(upgrades>0){offers(upgrades);return;}
        if ("Stage and tier".equals(scene)) {
            // Keep reachable alternatives in the generic menu when Unity has
            // yet to report its selection. Never infer it from button order.
            int stage=currentOf(8), tier=currentOf(9);
            if(stage>=0 && tier>=0) {stage(stage,tier);return;}
        }
        if ("Paused".equals(scene)) { pauseMenu(); return; }
        if ("Run ended".equals(scene)) { runResults(); return; }
        if ("Loading…".equals(scene) || "Current run".equals(scene)) {
            gap(rows);
            title(scene);
            if(!run.isEmpty()) center(rows,run,22,TEXT);
            if(!gear.isEmpty()) center(rows,gear,19,GOLD);
            gap(rows);
            return;
        }
        boolean titleScreen="Megabonk".equals(scene);
        title(scene);
        if(scene.equals("Confirm") && !run.isEmpty())center(rows,run,23,TEXT);
        gap(rows);
        if(commands.length==0)center(rows,"Use the upper screen to continue.",21,MUTED);
        LinearLayout pair=null;
        for(int i=0;i<commands.length;i++) {
            if(titleScreen && kinds[i]==43)continue;
            String s=names[i];
            boolean danger=kinds[i]==OpenDsOffers.CHEST || s.equalsIgnoreCase("Leave game") || s.equalsIgnoreCase("Quit");
            boolean play=kinds[i]==32 || (titleScreen && s.equalsIgnoreCase("Play"));
            boolean primary=play || s.equalsIgnoreCase("Resume") || s.equalsIgnoreCase("Start run");
            if(pair==null || pair.getChildCount()==2)pair=row();
            Button b=choice(pair,i,danger?LEAVE:play?PLAY:primary?ACTION:LARGE);
            // Play identifies this exact revision of the live title actions.
            if(titleScreen && kinds[i]==32){setupDetail=b;setupToken=commands[i];highlight(b);}
            if(primary || danger){b.setMinHeight(dp(76));skin.size(b,28);}
            // Five title rows must leave the shortcut row above gesture navigation.
            if(titleScreen)b.setMinHeight(dp(compact()?46:58));
            if(kinds[i]==2 || kinds[i]==6)labelIcon(b,"choice/"+commands[i],kinds[i]==2?"gear":"item",40);
            if(s.contains("\n"))skin.size(b,21);
        }
        gap(rows);
        if(titleScreen) {
            LinearLayout links=detailActions(false);
            if(currentOf(43)>=0)
                footerAction(links,"Leaderboard",()->requestDetails(OpenDsCatalog.STANDINGS));
            if(history.count()>0) {
                footerAction(links,"History",()->openHistory(-1));
            }
        }
    }
    private boolean navigate(int key) {
        if (targets.isEmpty())return false;
        if (key==android.view.KeyEvent.KEYCODE_BUTTON_A) {
            if(cursor!=null && cursor.isEnabled())cursor.performClick();
            else focusFirst();
            return true;
        }
        if(key<19 || key>22)return false;
        if(cursor==null){focusFirst();if(cursor==null)return true;}
        int[] from=new int[2],pos=new int[2];cursor.getLocationInWindow(from);
        boolean vertical=key==19 || key==20;
        Button best=null;float cost=Float.POSITIVE_INFINITY;
        for(Button b:targets) {
            if(!b.isEnabled()||b==cursor)continue;
            b.getLocationInWindow(pos);
            int x=pos[0]-from[0]+(b.getWidth()-cursor.getWidth())/2;
            int y=pos[1]-from[1]+(b.getHeight()-cursor.getHeight())/2;
            // Left/right stays in the current row. A full-width card must
            // never jump diagonally into Skip, Reroll or a page arrow.
            if(!vertical && (pos[1]>=from[1]+cursor.getHeight() || from[1]>=pos[1]+b.getHeight()))continue;
            int ahead=(vertical?y:x)*(key==19||key==21?-1:1);
            if(ahead<=dp(4)) continue;
            float score=ahead+Math.abs(vertical?x:y)*(vertical && drawnOffer!=0 ? .35f : 2.5f);
            if(score<cost){cost=score;best=b;}
        }
        // Enter the tools at Banish/Cancel, never diagonally onto Skip
        // just because the last card is centered above that button.
        if(key==20 && !offerColumns && offerIndices.containsKey(cursor) && offerTools!=null &&
                !offerIndices.containsKey(best))best=offerTools;
        if(best!=null)highlight(best);
        return true;
    }
    private void focusFirst() {
        for(Button b:targets)if(b.isEnabled()){highlight(b);break;}
    }
    private void highlight(Button b) {
        if(cursor!=null)cursor.setActivated(false);
        cursor=b;cursor.setActivated(true);
        Integer index=offerIndices.get(b);
        if(index!=null)offerAnchor=index;
        b.requestRectangleOnScreen(new android.graphics.Rect(0,0,b.getWidth(),b.getHeight()),true);
    }
    // Use the visible page arrows themselves, including their disabled state.
    // In multi-column lists the focused column has priority.
    private Button shoulder(int key) {
        if (key!=102 && key!=103) return null;
        String arrow=key==102?"‹":"›";
        Button fallback=null;
        for(Button b:targets) {
            if(!b.isShown() || !arrow.contentEquals(b.getText()))continue;
            if(cursor!=null && cursor.getParent()==b.getParent())return b;
            if(cursor!=null && b.getParent() instanceof View &&
                    ((View)b.getParent()).getParent()==cursor.getParent())return b;
            if(fallback==null || (!fallback.isEnabled() && b.isEnabled()))fallback=b;
        }
        return fallback;
    }
    boolean control(int key) {
        if(!acceptsPanelInput())return false;
        interaction();
        if(showingMenu() && "Paused".equals(scene) && !quick && request==0 && key==100){openQuick();return true;}
        if(settingsOpen()){
            if(key==97){settingsBack();return true;}
            if(key==102 || key==103){
                int direction=key==102?-1:1;
                SeekBar bar=sliders.get(cursor);
                if(bar!=null)setOption((int)bar.getTag(),Math.max(0,Math.min(1000,bar.getProgress()+50*direction)));
                else if(!confirmReset && editingRow<0){
                    if(quick){settingsPage=(settingsPage+direction+3)%3;swapButton=-1;cursor=null;render();}
                    else {settingsTab=(settingsTab+direction+7)%7;resetOptions();}
                }
                return true;
            }
            return navigate(key);
        }
        if (key==android.view.KeyEvent.KEYCODE_BUTTON_B && request==0 && showingMenu()) {
            if("Stage challenges".equals(scene)){choose(currentOf(76));return true;}
            if("Quests".equals(scene)){questBack();return true;}
            if("Language".equals(scene)){choose(currentOf(62));return true;}
            if(historyOverlay){leaveHistory();return true;}
            if("Stage and tier".equals(scene)) {
                if(stagePeek>=0){stagePeek=-1;stageMoveFocus=3;cursor=null;render();}
                else choose(currentOf(39));
                return true;
            }
            if (confirmation.cancel()) {render();return true;}
            if(OpenDsOffers.decision(kinds)){choose(OpenDsOffers.exit(kinds));return true;}
            int cancel=OpenDsOffers.index(kinds,OpenDsOffers.CANCEL);
            if (cancel>=0) {choose(cancel);return true;}
        }
        if (heroes!=null) return false;
        if("Stage and tier".equals(scene) && (key==102 || key==103)) {
            int active=currentOf(8),target=-1;
            for(int i=0;i<kinds.length;i++)if(kinds[i]==3 || kinds[i]==8) {
                if(key==102 && i<active)target=i;
                if(key==103 && i>active){target=i;break;}
            }
            if(target>=0){stagePeek=-1;stageChoose(target,1);}
            return true;
        }
        Button pager=shoulder(key);
        if(pager!=null){if(pager.isEnabled())pager.performClick();return true;}
        if (request!=0 && key==android.view.KeyEvent.KEYCODE_BUTTON_B) {
            if(request>=4 && request<=7)closeBuildPage();else requestDetails(0);
            return true;
        }
        if(markerOptions && !showingMenu() && key==android.view.KeyEvent.KEYCODE_BUTTON_B) {
            markerOptions=false;render();return true;
        }
        if ((request!=0 || page!=MAP || showingMenu()) && navigate(key)) return true;
        if (showingMenu()) return false;
        if (page==HISTORY && record>=0 && key==android.view.KeyEvent.KEYCODE_BUTTON_B) {
            closeHistoryRecord();return true;
        }
        if (browsingPause && key==android.view.KeyEvent.KEYCODE_BUTTON_B && page!=ROUTE) {
            browsingPause=false;select(route.page);return true;
        }
        switch (key) {
            case android.view.KeyEvent.KEYCODE_BUTTON_Y: select(page==ROUTE ? MAP : ROUTE); return true;
            case android.view.KeyEvent.KEYCODE_BUTTON_B: select(MAP); return true;
            case android.view.KeyEvent.KEYCODE_BUTTON_THUMBL: route.resetView(); select(MAP); break;
            case android.view.KeyEvent.KEYCODE_BUTTON_THUMBR: route.advance(); landmarksChanged(); break;
            case android.view.KeyEvent.KEYCODE_BUTTON_X:
                for (OpenDsRoute.Place p:route.known.values()) {
                    if (route.matches(p) && !route.stops.contains(p.id)) {route.toggle(p.id); break;}
                }
                landmarksChanged(); break;
            case android.view.KeyEvent.KEYCODE_DPAD_UP:
            case android.view.KeyEvent.KEYCODE_DPAD_DOWN:
                float dy=key==android.view.KeyEvent.KEYCODE_DPAD_UP?1:-1;
                if (page!=MAP) scroller.smoothScrollBy(0,(int)(-dy*dp(80)));
                else route.pan(0,dy*.10f);
                break;
            case android.view.KeyEvent.KEYCODE_DPAD_LEFT: route.pan(.10f,0); break;
            case android.view.KeyEvent.KEYCODE_DPAD_RIGHT: route.pan(-.10f,0); break;
            case android.view.KeyEvent.KEYCODE_BUTTON_R1: route.step(true); break;
            case android.view.KeyEvent.KEYCODE_BUTTON_L1: route.step(false); break;
            default: return false;
        }
        map.invalidate(); return true;
    }
    void mapSourceChanged() {
        if(page==ROUTE && !showingMenu()) render();
        map.invalidate();
    }
    void landmarksChanged() {
        if(page!=ROUTE || showingMenu() || markerOptions)return;
        long version=1;
        for(OpenDsRoute.Place p:route.known.values())
            version=(version*31+p.id)*31+p.name.hashCode();
        version=version*31+route.stops.hashCode();
        if(route.filter!=null && route.known.values().stream().noneMatch(route::matches)) route.filter=null;
        if (routeVersion!=version) {routeVersion=version;render();return;}
        for(java.util.Map.Entry<Integer,Button> entry:routeLabels.entrySet()) {
            OpenDsRoute.Place p=route.known.get(entry.getKey());if(p==null)continue;
            int order=route.stops.indexOf(p.id);
            String next=(order<0?"":(order+1)+".  ")+label(p);
            Button b=entry.getValue();
            if(!next.contentEquals(b.getText())) {b.setText(next);if(order<0)b.setContentDescription("Add "+next);}
        }
    }
    void update(String title,String nearby,String run,String gear,String[] labels,int[] actions,int[] types) {
        update(title,nearby,run,gear,labels,actions,types,null);
    }
    void update(String title,String nearby,String run,String gear,String[] labels,int[] actions,int[] types,int[] accents) {
        update(title,nearby,run,gear,labels,actions,types,accents,null);
    }
    void update(String title,String nearby,String run,String gear,String[] labels,int[] actions,int[] types,int[] accents,String[] info) {
        if(info!=null && info.length!=types.length)info=null;
        if(labels.length!=actions.length || actions.length!=types.length || (accents!=null && accents.length!=types.length))return;
        int result=history.resultFor(title);
        boolean changed=!scene.equals(title) || reportRecord!=result;
        reportRecord=result;
        if(changed){
            languagePage=-1;stagePage=-1;stageMoveFocus=0;challengePage=0;
            quick=stockSettings=confirmReset=false;settingsPage=settingsTab=0;editingRow=swapButton=-1;
            sliders.clear();
            controls.sticks.replaceAll((device,previous)->{
                OpenDsControlLogic.Stick next=new OpenDsControlLogic.Stick();
                next.neutral=previous.neutral && previous.direction==0;
                return next;
            });
        }
        boolean refresh=changed||("Quests".equals(title) && !run.equals(this.run))||("Current run".equals(title) && (!run.equals(this.run)||!gear.equals(this.gear)))||!Arrays.equals(offerInfo,info)||!Arrays.equals(colors,accents)||!Arrays.equals(kinds,types)||!Arrays.equals(names,labels)||!Arrays.equals(commands,actions);
        if(changed || (refresh && "Quests".equals(title))) {
            if(changed || currentOf(64)!=OpenDsOffers.index(types,64))questPageIndex=0;
            questDetail=questFocus=-1;
        }
        if(stagePending!=0 && refresh) {
            int expected=stageExpectedKind==3?8:stageExpectedKind==4?9:-1;
            int actual=OpenDsOffers.index(types,expected);
            if(changed) {stagePending=0;stageDestination=0;}
            else if(actual>=0 && firstLine(labels[actual]).equals(stageExpected)) {
                stageMoveFocus=stageDestination;stagePending=0;stageDestination=0;
            }
        }
        offerInfo=info;colors=accents;scene=title;this.nearby=nearby;this.run=run;this.gear=gear;names=labels;commands=actions;kinds=types;
        if(refresh) {
            drawnOffer=drawnSetup=0;confirmation.cancel();
            if(OpenDsCatalog.inspecting(request)){request=ticket=0;keys=new String[0];values=null;}
            if(changed || (OpenDsOffers.count(kinds)==0 && !OpenDsOffers.decision(kinds)))stockOffers=false;
            stagePeek=-1;if(changed || !settingsScene())cursor=null;unlockPage=-1;
        }
        if(request==OpenDsCatalog.STANDINGS && refresh){
            if(currentOf(43)<0 || currentOf(32)<0)requestDetails(0);
            else render();
        }
        if(changed){historyOverlay=false;browsingPause=false;pausePage=0;select(route.page);}
        else if(showingMenu() && refresh && request==0)render();
        else if(live!=null && live.getVisibility()==VISIBLE && (page==RUN || page==GEAR))live.setText(page==RUN?run:gear);
    }
}
