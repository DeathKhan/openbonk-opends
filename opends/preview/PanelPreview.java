// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.util.ArrayList;

/** Emulator-only panel. Replays local samples unless explicitly connected to Studio. */
public final class PanelPreview extends Activity implements OpenDsPresentation.ActionListener {
    private final OpenDsRoute route = new OpenDsRoute();
    private OpenDsPages pages;
    private ReferenceReplay reference;
    private OpenDsPresentation display;
    private Bitmap frame, baseFrame;
    private float baseHeading;
    private int turn, combatScene, savedRadar;
    private boolean savedBossBars;
    private byte[] explored;
    private float world;
    private boolean shaded=true;
    private float heading, x, z, extent=110, facing, px, pz;
    private int lastTicket;
    private boolean paused;
    private int stageIndex, tierIndex;
    private static final String[] STAGES={"Forest","Desert"};
    private static final String[] UPGRADE_NAMES={"Sword","Armor","Firestaff"};
    private static final String[] UPGRADE_LEVELS={"Lv 2","Lv 1","Lv 1"};
    private static final String[] UPGRADE_DETAILS={"More damage","Reduced damage","Fire damage"};
    private enum ChoiceScene { OFFERS, BANISH, MERCHANT, CHEST, HEROES, TITLE, QUESTS, UNLOCKS, CLOSED, OPENING, REPORT }
    private static final String[] MAIN={"PLAY","UNLOCKS","SETTINGS","LANGUAGE","QUESTS","DISCORD","CREDITS","EXIT","Leaderboard"};
    // Name, objective, progress, local fixture icon and completion in thousandths.
    static final String[][] QUESTS={
        {"Reach the bridge","Travel across the Forest","60%","sword","600"},
        {"Endurance","Survive 10 minutes in Forest","7 / 10","armor","700"},
        {"Firestarter","Defeat enemies with Firestaff","15 / 30","firestaff","500"},
        {"Bookworm","Collect tomes","4 / 4","tome","1000"}
    };
    private boolean heroesFromTitle, unlockFromHero, boughtSample;
    private ChoiceScene choiceScene;
    private int banished=-1;
    private static final int FIRST_SAMPLE_TOKEN=1000;
    private int sampleBase=FIRST_SAMPLE_TOKEN, heroIndex;
    private int[] sampleKinds=new int[0];
    private boolean cap;
    // Focused character fields mirror the game bridge, including undisclosed fields.
    private static final String[][] HEROES={
        {"Aster","Rank 3 · 8 runs","Close-range fighter","Sword","Slash nearby enemies",
            "Haste","Move faster after a hit",""},
        {"Rowan","","","","","","","Survive 10 minutes in Forest (7 / 10)"},
        {"Ember","Rank 1 · 0 runs","Ranged fighter","Firestaff","Launch a fireball",
            "Kindling","Burning enemies take extra damage","1,200 Silver"},
        {"??","","","","","","",""}
    };
    private static final String RUN = "Forest    Tier 1\n3:21    Level 3    Gold 10\nHealth 84 / 100";
    private static final String GEAR = "Sword    Lv 2\nFirestaff    Lv 1\nHaste    Lv 2";
    private static final int[] NONE = new int[0];

    private LivePanel live;
    private OpenDsHistory history;
    @Override protected void onDestroy(){
        if(live!=null)live.close();
        super.onDestroy();
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        history=new OpenDsHistory(getIntent().getBooleanExtra("live",false)?this:new android.content.ContextWrapper(this) {
            public android.content.SharedPreferences getSharedPreferences(String name,int mode){
                return super.getSharedPreferences("fixture-"+name,mode);
            }
        });
        display=new OpenDsPresentation(this,getWindowManager().getDefaultDisplay(),this,route,history,OpenDsGameFont.load(this));
        pages=display.createPanel();
        // Keep Android from using the first direction after touch to focus
        // an arbitrary child before dispatchKeyEvent reaches the panel.
        pages.setFocusableInTouchMode(true);
        pages.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        pages.requestFocus();
        if(getIntent().getBooleanExtra("live",false)){
            setContentView(pages);
            pages.update("Waiting for game","","","",new String[0],NONE,NONE);
            live=new LivePanel(display,route,history);
            return;
        }

        try {
            if (java.util.Arrays.asList(getAssets().list("")).contains("map-once.png")) replay();
            else sample();
            baseFrame=frame;
            baseHeading=heading;
            if(java.util.Arrays.asList(getAssets().list("")).contains("thor"))
                reference=new ReferenceReplay(this,display,route,frame,x,z,extent,heading);
            else setContentView(pages);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Unable to attach the local reference",e);
        } catch (IOException e) { throw new IllegalArgumentException("Invalid local minimap capture",e); }
        play();
        // Reply to the same data requests as the game without polling an idle screen.
        pages.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            int ticket=pages.ticket;
            if(ticket!=0 && ticket!=lastTicket) {
                lastTicket=ticket;
                pages.post(() -> details(ticket));
            }
        });
    }

    private Bitmap bitmap(String asset) throws IOException {
        try (InputStream stream=getAssets().open(asset)) {
            Bitmap bmp=BitmapFactory.decodeStream(stream);
            if (bmp==null) throw new IOException(asset);
            return bmp;
        }
    }

    private void replay() throws IOException {
        frame=bitmap("map-once.png");
        // A capture stores unmodified Unity bytes in a PNG, including the game icons.
        frame.setColorSpace(ColorSpace.get(ColorSpace.Named.LINEAR_SRGB));
        try (BufferedReader in=new BufferedReader(new InputStreamReader(getAssets().open("map-once.txt")))) {
            String[] meta=in.readLine().split(" ");
            heading=Float.parseFloat(meta[0]); x=Float.parseFloat(meta[1]); z=Float.parseFloat(meta[2]);
            extent=Float.parseFloat(meta[3]); facing=Float.parseFloat(meta[4]);
            px=Float.parseFloat(meta[5]); pz=Float.parseFloat(meta[6]);
            ArrayList<String> places=new ArrayList<>();
            for (String line; (line=in.readLine())!=null;) places.add(line);
            int[] ids=new int[places.size()];
            String[] labels=new String[ids.length];
            float[] coords=new float[ids.length*2];
            for(int i=0;i<ids.length;i++) {
                String[] p=places.get(i).split(" ",3);
                ids[i]=i+1; labels[i]=p[2];
                coords[2*i]=Float.parseFloat(p[0]); coords[2*i+1]=Float.parseFloat(p[1]);
            }
            if(!route.update(1,px,pz,extent,facing,ids,coords,labels)) throw new IOException("Invalid landmarks");
            if (java.util.Arrays.asList(getAssets().list("")).contains("map-mask.png")) {
                Bitmap mask=bitmap("map-mask.png");
                if(mask.getWidth()!=64 || mask.getHeight()!=64) throw new IOException("Expected 64x64 mask");
                world=Float.parseFloat(meta[7]);
                explored=new byte[4096];
                for(int i=0;i<explored.length;i++) explored[i]=(byte)(255-Color.alpha(mask.getPixel(i%64,63-i/64)));
                display.exploration(world,explored);
            }
        }
    }

    private void sample() {
        float[] points={-49,32,65,31,-15,-45,42,-36};
        route.update(1,0,0,extent,0,new int[]{1,2,3,4},points,new String[]{"Chest","Shrine","Chest","Portal"});
        frame=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(frame);
        c.drawColor(Color.BLACK);
        Paint brush=new Paint();
        brush.setColor(0xff141922);
        c.drawRect(28,52,218,194,brush);
        c.drawRect(90,27,157,228,brush);
        for(int i=0;i<points.length;i+=2) {
            brush.setColor(i%4==0 ? 0xffffc638 : 0xff00cc88);
            c.drawCircle(128+128*points[i]/extent,128-128*points[i+1]/extent,6,brush);
        }
        brush.setColor(0xff48acff);
        c.drawCircle(128,128,7,brush);
    }

    private void play() {
        choiceScene=null;
        paused=false;
        if(reference!=null) reference.menu(2);
        pages.update("","",RUN,GEAR,new String[0],NONE,NONE);
        pages.openPage(0);
        display.showFrame(frame,heading,x,z,extent,facing,px,pz,false);
    }

    // Rotate the source and its camera basis together. Go back to the original
    // pixels for every step so repeated rotations cannot soften the map.
    private void rotateTo(int step) {
        turn=step%8;
        heading=(baseHeading+45*turn)%360;
        frame=baseFrame;
        if(turn!=0) {
            int w=baseFrame.getWidth(), h=baseFrame.getHeight();
            frame=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888,false,baseFrame.getColorSpace());
            Canvas c=new Canvas(frame);
            c.drawColor(Color.BLACK);
            c.rotate(-45f*turn,w*.5f,h*.5f);
            c.drawBitmap(baseFrame,null,new Rect(0,0,w,h),new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        if(reference!=null) reference.camera(frame,x,z,heading);
        play();
    }

    // Fixed world coordinates relative to this capture. The first four targets
    // sit inside the threat radius. The larger groups exercise saturated cells.
    private float[] enemies() {
        int count=combatScene==2?240:12;
        float[] positions=new float[count*2];
        java.util.Random random=new java.util.Random(8177);
        final int[] nearby={5,47,53,222};
        for(int i=0;i<count;i++) {
            double angle;
            float distance;
            if(i<nearby.length) {
                angle=Math.toRadians(nearby[i]);
                distance=Math.min(extent*.35f,12f+i*1.5f);
            } else if(combatScene!=2) {
                angle=i*2.39996;
                distance=extent*(.23f+.58f*random.nextFloat());
            } else {
                int group=i%5;
                angle=group*Math.PI*.4+(random.nextFloat()-.5)*.8;
                distance=extent*(.15f+.13f*group+.23f*random.nextFloat());
            }
            positions[2*i]=px+distance*(float)Math.cos(angle);
            positions[2*i+1]=pz+distance*(float)Math.sin(angle);
        }
        return positions;
    }

    private void combat(int key) {
        open(0);
        if(combatScene==0) {
            savedRadar=route.radarMode;
            savedBossBars=route.bossBars;
        }
        if(key==KeyEvent.KEYCODE_D && combatScene!=0) route.radarMode=(route.radarMode+1)%4;
        else {
            if(key==KeyEvent.KEYCODE_L) combatScene=combatScene==3?0:3;
            else combatScene=(combatScene+1)%3;
            route.radarMode=combatScene==0 ? savedRadar :
                    combatScene==2 ? OpenDsCombat.HEAT : OpenDsCombat.DOTS;
            route.bossBars=combatScene!=0 || savedBossBars;
        }
        float[] positions=combatScene==0 ? new float[0] : enemies();
        String[] text=new String[0];
        int[] stats=NONE;
        if(combatScene==1) {
            text=new String[]{"Practice boss","620 / 1000","12 armor","Attack in 2.5 s"};
            stats=new int[]{620,110,70,0xffb43e32};
        } else if(combatScene==3) {
            // Total effects exceed the first bar's HP. The second has neither
            // armor nor a note. The third keeps a sliver of the base HP color.
            text=new String[]{"Practice boss","120 / 1000","12 armor","Attack in 2.5 s",
                    "Guardian","825 / 1000","","",
                    "Warden","70 / 1000","","Poison 3.5 s"};
            stats=new int[]{120,100,50,0xffb43e32, 825,0,0,0xffb8542b, 70,20,20,0xffa43451};
        }
        if(reference!=null) reference.combat(positions,text,stats);
        display.combat(positions,text,stats);
    }

    private void open(int page) {
        if(pages.currentPage()<0 || paused) play();
        pages.openPage(page);
    }

    @Override public void onTogglePause() {
        if(live!=null){live.send(3);return;}
        if(paused) { play(); return; }
        choiceScene=null;
        paused=true;
        if(reference!=null) reference.menu(3);
        pages.update("Paused","",RUN,GEAR,new String[]{"RESUME","MAP","SETTINGS","RESTART","EXIT"},
            new int[]{1,2,3,4,5},new int[]{OpenDsOffers.PAUSE_RESUME,OpenDsOffers.PAUSE_MAP,
                OpenDsOffers.PAUSE_SETTINGS,OpenDsOffers.PAUSE_RESTART,OpenDsOffers.PAUSE_EXIT});
    }

    private void upgrades() {
        choiceScene=null;
        offers(-1);
    }

    private void mainMenu() {
        if(choiceScene==ChoiceScene.TITLE && pages.ticket!=0)pages.openPage(0);
        choiceScene=ChoiceScene.TITLE;
        if(reference!=null)reference.title();
        sampleChoices("Megabonk",MAIN,new int[]{32,0,0,0,33,0,0,0,43});
    }

    private void titleChoice(int index) {
        if(index==1) { boughtSample=false;unlockFromHero=false;unlockSheet(1);return; }
        switch(sampleKinds[index]) {
            case 32:
                heroesFromTitle=true;
                choiceScene=ChoiceScene.HEROES;
                cap=false;hero(0);
                break;
            case 33:
                choiceScene=ChoiceScene.QUESTS;
                if(reference!=null)reference.quests();
                String[] labels=new String[QUESTS.length+1];
                int[] kinds=new int[labels.length];
                for(int i=0;i<QUESTS.length;i++) {
                    labels[i]=QUESTS[i][0]+"\n"+QUESTS[i][2];
                    kinds[i]=7;
                }
                labels[QUESTS.length]="Back";
                sampleChoices("Quests",labels,kinds);
                break;
            default:
                android.widget.Toast.makeText(this,MAIN[index]+" is outside this preview.",
                        android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private void cycleChoices() {
        ChoiceScene[] scenes=ChoiceScene.values();
        // N has its own route. C always cycles from offers through character selection.
        choiceScene=choiceScene==null || choiceScene.ordinal()>=ChoiceScene.HEROES.ordinal()
                ? ChoiceScene.OFFERS : scenes[choiceScene.ordinal()+1];
        heroesFromTitle=false;
        switch(choiceScene) {
            case HEROES: cap=false; hero(0); break;
            case CHEST: reward(); break;
            default:
                if(choiceScene==ChoiceScene.BANISH)banished=-1;
                offers(choiceScene==ChoiceScene.OFFERS ? banished : -1);
        }
    }

    // The clock is manual so a second tap during opening can be replayed reliably.
    private void chestStep() {
        if(choiceScene==ChoiceScene.OPENING) { reward();return; }
        choiceScene=ChoiceScene.CLOSED;
        if(reference!=null)reference.menu(10,"chest","Chest","","","","0","choice","Open","","","","0");
        sampleChoices("Chest",new String[]{"Open chest"},new int[]{40});
    }

    private void reward() {
        choiceScene=ChoiceScene.CHEST;
        if(reference!=null)reference.menu(10,"chest","Aegis","Blocks one hit","Rare","","0",
                "choice","Take","","","","0","choice","Banish","1 left","","","0",
                "choice","Leave","","","","0");
        sampleChoices("Chest  Aegis",new String[]{"Take Aegis   Rare\nBlocks one hit","Banish  1 left","Leave"},
                new int[]{41,26,42},new int[]{0xff0ca7fa,0,0});
    }

    // Issue fresh tokens on every snapshot. An old Take must never turn into a Banish.
    private void sampleChoices(String title,String[] labels,int[] kinds) {
        sampleChoices(title,labels,kinds,null);
    }
    private void sampleChoices(String title,String[] labels,int[] kinds,int[] colors) {
        paused=false;
        sampleBase+=sampleKinds.length;
        sampleKinds=kinds;
        int[] tokens=new int[kinds.length];
        for(int i=0;i<tokens.length;i++)tokens[i]=sampleBase+i;
        String[] info=null;
        if(choiceScene==ChoiceScene.OFFERS || choiceScene==ChoiceScene.BANISH) {
            info=new String[kinds.length];
            for(int i=0;i<labels.length;i++) {
                if(labels[i].startsWith("Armor "))info[i]="tome/Armor\t1";
                if(labels[i].startsWith("Sword "))info[i]="weapon/Sword\t\tDamage\tFirestaff\tDamage\tBow";
            }
        }
        pages.update(title,"",RUN,GEAR,labels,tokens,kinds,colors,info);
    }

    private void offers(int removed) {
        paused=false;
        boolean banish=choiceScene==ChoiceScene.BANISH, merchant=choiceScene==ChoiceScene.MERCHANT;
        int count=UPGRADE_NAMES.length-(removed>=0?1:0);
        String[] labels=new String[count+(choiceScene==null?0:merchant?1:2)];
        int[] kinds=new int[labels.length],colors=new int[labels.length];
        ArrayList<String> rows=new ArrayList<>();
        for(int i=0,j=0;i<UPGRADE_NAMES.length;i++) {
            if(i==removed)continue;
            boolean locked=i==1 && (banish || merchant);
            String value=merchant?(locked?"35 gold":"5 gold"):(choiceScene!=null && i!=1?"New":UPGRADE_LEVELS[i]);
            boolean fresh=value.equals("New");
            String rarity=fresh?"":merchant && i==1?"Rare":"Common";
            colors[j]=fresh?0xffffffff:merchant && i==1?0xff0ca7fa:0xff4dff97;
            labels[j]=UPGRADE_NAMES[i]+"   "+value+(fresh?"":"  "+rarity)+"\n"+UPGRADE_DETAILS[i];
            kinds[j++]=banish?(locked?22:21):merchant?(locked?25:24):1;
            java.util.Collections.addAll(rows,merchant?"merchant":"offer",UPGRADE_NAMES[i],UPGRADE_DETAILS[i],value,
                    UPGRADE_NAMES[i].toLowerCase(java.util.Locale.ROOT),Integer.toString((banish?4:0)|(locked?2:0)));
        }
        if(choiceScene!=null) {
            if(!merchant) {
                String action=banish?"Cancel":"Banish", amount=removed>=0?"0 left":"1 left";
                labels[count]=banish?action:action+"\n"+amount;
                kinds[count++]=banish?20:removed>=0?23:19;
                java.util.Collections.addAll(rows,"tool",action,banish?"":amount,"2","",removed>=0?"2":"0");
            }
            labels[count]=merchant?"Leave":"Skip";
            kinds[count]=5;
            java.util.Collections.addAll(rows,"tool",labels[count],"",merchant?"3":"0","","0");
        }
        if(reference!=null) reference.menu(6,rows.toArray(new String[0]));
        if(choiceScene==null)pages.update("Choose an upgrade","","",GEAR,labels,new int[]{11,12,13},kinds,colors);
        else sampleChoices(banish?"Banish":merchant?"Merchant":"Choose an upgrade",labels,kinds,colors);
    }

    private void hero(int selected) {
        heroIndex=selected;
        String[] focus=HEROES[selected];
        boolean owned=selected==0, forSale=selected==2;
        int[] kinds=java.util.Arrays.copyOf(new int[]{2,12,14,12},HEROES.length+1+(owned?2:forSale?1:0));
        kinds[selected]=owned?11:forSale?15:13;
        String[] labels=new String[kinds.length];
        for(int i=0;i<HEROES.length;i++) labels[i]=i==selected?String.join("\n",focus):HEROES[i][0];
        if(owned) {
            kinds[HEROES.length]=17; labels[HEROES.length]=cap?"Hats · Cap":"Hats";
            kinds[HEROES.length+1]=18; labels[HEROES.length+1]="Choose "+focus[0];
        } else if(forSale) {
            kinds[HEROES.length]=16; labels[HEROES.length]="View in shop";
        }
        kinds[kinds.length-1]=27; labels[labels.length-1]="Back";
        if(reference!=null)reference.menu(9,"hero",focus[0],focus[7].isEmpty()?focus[2]:focus[7],focus[1],"",owned?"1":"0",
                "weapon",focus[3],focus[4],"","","0","passive",focus[5],focus[6],"","","0");
        sampleChoices("Character",labels,kinds);
    }

    private void unlockSheet(int selected) {
        choiceScene=ChoiceScene.UNLOCKS;
        String price=boughtSample?"":HEROES[2][7];
        String[] states={"Owned","Locked",price.isEmpty()?"Owned":price};
        String[] clues={HEROES[0][2],HEROES[1][7],HEROES[2][2]};
        boolean buy=selected==2 && !price.isEmpty();
        String[] labels=new String[buy?5:4];
        int[] kinds=new int[labels.length];
        for(int i=0;i<3;i++) {
            kinds[i]=i==selected?35:34;
            labels[i]=HEROES[i][0]+"\n"+states[i]+(i==selected?"\n"+clues[i]:"");
        }
        labels[3]="Back"; kinds[3]=39;
        if(buy){labels[4]="Buy "+HEROES[2][0]+"    "+price;kinds[4]=38;}
        if(reference!=null)reference.menu(9,"unlock",HEROES[selected][0],clues[selected],buy?price:"","","0");
        sampleChoices("Unlocks",labels,kinds);
    }

    private void sampleChoice(int index) {
        if(choiceScene==null || index<0 || index>=sampleKinds.length)return;
        if(choiceScene==ChoiceScene.TITLE){titleChoice(index);return;}
        if(choiceScene==ChoiceScene.QUESTS){if(sampleKinds[index]==0)mainMenu();return;}
        if(choiceScene==ChoiceScene.UNLOCKS) {
            if(index<3)unlockSheet(index);
            else if(sampleKinds[index]==38) { boughtSample=true;unlockSheet(2); }
            else {
                boughtSample=false;
                if(unlockFromHero){choiceScene=ChoiceScene.HEROES;hero(heroIndex);}
                else mainMenu();
            }
            return;
        }
        switch(sampleKinds[index]) {
            case 40:
                choiceScene=ChoiceScene.OPENING;
                if(reference!=null)reference.menu(10,"chest","Opening","","","","0");
                sampleChoices("Chest",new String[0],NONE);
                break;
            case 19: choiceScene=ChoiceScene.BANISH; offers(-1); break;
            case 20: choiceScene=ChoiceScene.OFFERS; offers(-1); break;
            case 21:
                // A successful banish finishes the encounter. The next sample
                // level-up has no charges and excludes the removed choice.
                banished=index;play();break;
            case 22: case 23: case 25: break; // Disabled choices cannot change the replay.
            case 2: case 11: case 12: case 13: case 14: case 15: hero(index); break;
            case 16:
                boughtSample=false;unlockFromHero=true;
                unlockSheet(heroIndex);
                break;
            case 17: cap=!cap; hero(heroIndex); break;
            case 18: stage(); break;
            case 27: if(heroesFromTitle)mainMenu();else play();break;
            default: if(choiceScene==ChoiceScene.HEROES)hero(heroIndex); else play();
        }
    }

    private void stage() {
        choiceScene=null;
        paused=false;
        int tier=tierIndex+1;
        String bonus=tier+"x Silver gain";
        int arrows=(stageIndex==0?2:1)|(tierIndex==0?8:4);
        if(reference!=null) reference.menu(9,"world",STAGES[stageIndex],bonus,""+tier,"","1",
                "directions","","","","",""+arrows);
        pages.update("Stage and tier", "", "", "",
            new String[]{String.join("\t", STAGES[stageIndex], "Tier " + tier, "", bonus, "—", "—", "")},
            new int[]{20 + stageIndex}, new int[]{OpenDsOffers.SETUP_DETAILS});
    }

    private int submissions,lastToken,lastKind;

    @Override public void onChoice(int token) {
        if(live!=null){live.send(token);return;}
        submissions++;
        lastToken=token;
        int index=token-sampleBase;
        lastKind=choiceScene!=null && index>=0 && index<sampleKinds.length ? sampleKinds[index] : -1;
        if(token==29 && choiceScene==ChoiceScene.REPORT) mainMenu();
        else if(token>=FIRST_SAMPLE_TOKEN) sampleChoice(token-sampleBase);
        else if(token==20 || token==21) { stageIndex=token-20; stage(); }
        else if(token==22 || token==23) { tierIndex=token-22; stage(); }
        else play();
    }

    // Read-only instrumentation for the local AVD. Use the real laid-out buttons
    // so a missed tap, disabled action or second submission is observable.
    @Override public void dump(String prefix,FileDescriptor fd,PrintWriter out,String[] args) {
        if(args==null || !java.util.Arrays.asList(args).contains("opends-state")) {
            super.dump(prefix,fd,out,args);
            return;
        }
        try {
            JSONArray buttons=new JSONArray(), text=new JSONArray();
            JSONArray lines=new JSONArray();
            inspect(pages,buttons,text,lines);
            JSONObject result=new JSONObject()
                .put("detail",OpenDsCatalog.page(pages.ticket)).put("combatScene",combatScene).put("live",live!=null).put("pid",android.os.Process.myPid()).put("focused",hasWindowFocus())
                .put("reference",reference==null?-1:reference.shownMode())
                .put("referenceLeft",reference!=null && reference.toolsLeft())
                .put("referenceSize",reference==null?-1:reference.markerSize())
                .put("left",route.toolsLeft).put("size",route.markerSize)
                .put("page",pages.currentPage()).put("scene",live!=null?live.scene:choiceScene==null?"":choiceScene.name())
                .put("cardsAtPublish",live==null?0:live.cardsAtPublish)
                .put("iconsAtPublish",live==null?0:live.iconsAtPublish)
                .put("shrineEffects",live==null?0:live.shrineEffects)
                .put("shrineLive",live==null?0:live.shrineLive)
                .put("shrineReady",live==null?0:live.shrineReady)
                .put("drawnOffer",pages.drawnOffer).put("drawnSetup",pages.drawnSetup)
                .put("panelInput",pages.acceptsPanelInput()).put("count",live==null?submissions:live.commandsSent).put("token",lastToken).put("kind",lastKind)
                .put("buttons",buttons).put("text",text).put("lines",lines);
            out.println("OPENDS_STATE "+result);
        } catch(JSONException | ReflectiveOperationException error) {
            out.println("OPENDS_ERROR "+error);
        }
    }

    private static void inspect(View view,JSONArray buttons,JSONArray text,JSONArray lines) throws JSONException {
        Rect bounds=new Rect();
        if(!view.isShown() || !view.getGlobalVisibleRect(bounds))return;
        if(view instanceof Button) {
            CharSequence description=view.getContentDescription();
            String name=(description==null ? ((Button)view).getText() : description).toString();
            buttons.put(new JSONObject().put("label",name).put("enabled",view.isEnabled())
                .put("selected",view.isSelected()).put("cursor",view.isActivated())
                .put("bounds",new JSONArray(new int[]{bounds.left,bounds.top,bounds.right,bounds.bottom})));
        } else if(view instanceof TextView) {
            TextView label=(TextView)view;
            String value=label.getText().toString();
            text.put(value);
            if(label.getLayout()!=null && label.getLineCount()>0) {
                android.text.Layout layout=label.getLayout();
                int origin=bounds.left+label.getCompoundPaddingLeft()-label.getScrollX();
                lines.put(new JSONArray().put(value).put(bounds.top+label.getBaseline())
                    .put(origin+Math.round(layout.getLineLeft(0))).put(origin+Math.round(layout.getLineRight(0))));
            }
        } else if(view instanceof ViewGroup) {
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)inspect(group.getChildAt(i),buttons,text,lines);
        }
    }

    private void details(int ticket) {
        int page=OpenDsCatalog.page(ticket);
        if(page==OpenDsCatalog.STANDINGS){
            String[] ids=new String[25], scores=new String[25];
            for(int i=0;i<25;i++){
                ids[i]=Integer.toString(i+1);
                scores[i]="Player "+(i+1)+"\n"+(25000-700*i);
            }
            pages.details(ticket,ids,scores);
        }
        else if(page==OpenDsCatalog.BANISHED) pages.details(ticket,new String[]{"item/Backpack"},new String[]{"Backpack"});
        else if(page==OpenDsCatalog.ATTRIBUTES) pages.details(ticket,new String[]{"DamageMultiplier","Luck"},new String[]{"Damage\n1.5x","Luck\n45%"});
        else if(page==OpenDsCatalog.STATS) pages.details(ticket,
            new String[]{"map","tier","time","level","gold","hp","max","refresh","skip","banish"},
            new String[]{"Forest","1","3:21","3","10","84","100","2","0","1"});
        else if(page==OpenDsCatalog.EQUIPMENT) pages.details(ticket,
            new String[]{"weapon/2","weapon/1","tome/1","item/1"},
            new String[]{"Sword\nLv 2","Firestaff\nLv 1","Haste\nLv 2","Aegis\n×3"});
        else if(page==3 && choiceScene==ChoiceScene.TITLE) {
            String[] ids=new String[QUESTS.length], descriptions=new String[QUESTS.length];
            for(int i=0;i<QUESTS.length;i++) {
                ids[i]=(QUESTS[i][4].equals("1000")?"done/":"quest/")+i;
                descriptions[i]=QUESTS[i][0]+"   "+QUESTS[i][2]+"\n"+QUESTS[i][1];
            }
            pages.details(ticket,ids,descriptions);
        }
        else if(page==OpenDsCatalog.PLAN) {
            pages.details(ticket,new String[]{"weapon/Sword","weapon/FireStaff","tome/Damage","item/Backpack"},
                    new String[]{"Sword","Firestaff","Damage Tome","Backpack"});
        }
        else if(page>=4 && page<=6) {
            String[] ids={"weapon/Sword","tome/Damage","item/Backpack"};
            String[] descriptions={"Sword\nClose range","Damage Tome\nMore damage","Backpack\nMore projectiles"};
            pages.details(ticket,new String[]{ids[page-4]},new String[]{descriptions[page-4]});
        }
        else pages.details(ticket,new String[]{"a"},new String[]{page==1?"Sword   2580    40 DPS":page==2?"Shield   19 s":"Reach the bridge    60%"});
    }

    private void shortcuts() {
        new android.app.AlertDialog.Builder(this).setTitle("Panel controls")
            .setMessage((reference==null?"":"Left is Bonk Duo. Use OpenDS on the right to control both.\n\n")
                + "Drag to pan. Double-click to recenter. Click a landmark to add or remove it.\n\n"
                + "M   Map     R   Route     X   Add stop\nV   Run     G   Gear     P   Pause\n"
                + "N   Main menu     U   Upgrades     S   Stage     H   Help\n"
                + "O   Chest / finish opening\n"
                + "C   Cycle offers, Banish, merchant, chest and characters\n"
                + "B   Sample boss / crowd / clear     D   Radar style\n"
                + "L   Three bosses     T   Turn camera 45°\n"
                + "+ / −   Zoom     Arrows   Pan     0   Recenter\nF   Toggle OpenDS exploration shading")
            .setPositiveButton("Close",null).show();
    }

    @Override public boolean onGenericMotionEvent(MotionEvent event) {
        if(live!=null)return false;
        if(event.getActionMasked()==MotionEvent.ACTION_SCROLL && pages.currentPage()==0) {
            float wheel=event.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if(wheel!=0) return pages.control(wheel>0?KeyEvent.KEYCODE_BUTTON_R1:KeyEvent.KEYCODE_BUTTON_L1);
        }
        return super.onGenericMotionEvent(event);
    }

    private final OpenDsPadState pads=new OpenDsPadState();
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if(getCurrentFocus() instanceof android.widget.EditText && event.getKeyCode()!=KeyEvent.KEYCODE_BUTTON_B)
            return super.dispatchKeyEvent(event);
        if(live!=null){
            int key=event.getKeyCode();
            if(event.getAction()==KeyEvent.ACTION_DOWN && (event.getRepeatCount()==0 || (key>=19 && key<=22)))pages.control(key);
            return true;
        }
        int key=event.getKeyCode();
        // Match the host's decision routing before Android focus navigation runs.
        int device=event.getDeviceId();
        if(event.getAction()==KeyEvent.ACTION_UP && pads.release(device,key))return true;
        if(event.getAction()==KeyEvent.ACTION_DOWN && pages.controlsDecision(key)) {
            if(event.getRepeatCount()!=0 && (key<19 || key>22))return pads.captured(device,key);
            if(pages.control(key)){pads.capture(device,key);return true;}
        }
        // Focused decision cards consume printable keys. Handle preview shortcuts
        // before Android focus dispatch, including the M reset used by presets.
        switch(key) {
            case KeyEvent.KEYCODE_B: case KeyEvent.KEYCODE_C: case KeyEvent.KEYCODE_D:
            case KeyEvent.KEYCODE_E: case KeyEvent.KEYCODE_F: case KeyEvent.KEYCODE_G:
            case KeyEvent.KEYCODE_H: case KeyEvent.KEYCODE_J: case KeyEvent.KEYCODE_L:
            case KeyEvent.KEYCODE_M: case KeyEvent.KEYCODE_N: case KeyEvent.KEYCODE_O:
            case KeyEvent.KEYCODE_P: case KeyEvent.KEYCODE_R: case KeyEvent.KEYCODE_S:
            case KeyEvent.KEYCODE_T: case KeyEvent.KEYCODE_U: case KeyEvent.KEYCODE_V:
            case KeyEvent.KEYCODE_X: case KeyEvent.KEYCODE_0: case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_PLUS: case KeyEvent.KEYCODE_EQUALS: case KeyEvent.KEYCODE_MINUS:
                if(event.getAction()==KeyEvent.ACTION_DOWN && event.getRepeatCount()==0)onKeyDown(key,event);
                return true;
        }
        if(event.getAction()==KeyEvent.ACTION_DOWN && pages.currentPage()==0 &&
                key>=KeyEvent.KEYCODE_DPAD_UP && key<=KeyEvent.KEYCODE_DPAD_RIGHT)
            return pages.control(key);
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean onKeyDown(int key,KeyEvent event) {
        switch(key) {
            case KeyEvent.KEYCODE_BACK:
                if(pages.currentPage()==0) return super.onKeyDown(key,event);
                if(event.getRepeatCount()==0 && !pages.control(KeyEvent.KEYCODE_BUTTON_B)) {
                    if(choiceScene==ChoiceScene.QUESTS)mainMenu();else play();
                }
                return true;
            case KeyEvent.KEYCODE_C: cycleChoices(); return true;
            case KeyEvent.KEYCODE_N: mainMenu(); return true;
            case KeyEvent.KEYCODE_O: chestStep(); return true;
            case KeyEvent.KEYCODE_H: shortcuts(); return true;
            case KeyEvent.KEYCODE_B: case KeyEvent.KEYCODE_D: case KeyEvent.KEYCODE_L:
                if(event.getRepeatCount()==0) combat(key);
                return true;
            case KeyEvent.KEYCODE_T:
                if(event.getRepeatCount()==0) rotateTo(turn+1);
                return true;
            case KeyEvent.KEYCODE_F:
                if (explored!=null && event.getRepeatCount()==0) {
                    shaded=!shaded;
                    display.exploration(world,shaded ? explored : null);
                }
                return true;
            case KeyEvent.KEYCODE_P: if(event.getRepeatCount()==0) onTogglePause(); return true;
            case KeyEvent.KEYCODE_U: upgrades(); return true;
            case KeyEvent.KEYCODE_S: stage(); return true;
            case KeyEvent.KEYCODE_V: open(2); return true;
            case KeyEvent.KEYCODE_G: open(3); return true;
            case KeyEvent.KEYCODE_E:
                if(event.getRepeatCount()!=0)return true;
                choiceScene=ChoiceScene.REPORT;
                history.capture(1,RUN,GEAR);history.finish();
                if(reference!=null)reference.menu(13);
                pages.update("Run ended","",RUN,GEAR,new String[]{"Main menu"},new int[]{29},new int[]{0});
                return true;
            case KeyEvent.KEYCODE_J: open(4);return true;
            case KeyEvent.KEYCODE_ESCAPE: case KeyEvent.KEYCODE_M:
                if(combatScene!=0){
                    combatScene=0;route.radarMode=savedRadar;route.bossBars=savedBossBars;
                    display.clearCombat();
                    if(reference!=null)reference.combat(new float[0],new String[0],NONE);
                }
                banished=-1;play();return true;
            case KeyEvent.KEYCODE_R:
                if(event.getRepeatCount()==0) open(pages.currentPage()==1?0:1);
                return true;
            case KeyEvent.KEYCODE_X: return pages.control(KeyEvent.KEYCODE_BUTTON_X);
            case KeyEvent.KEYCODE_0:
                if(turn!=0) rotateTo(0); else open(0);
                return pages.control(KeyEvent.KEYCODE_BUTTON_THUMBL);
            case KeyEvent.KEYCODE_EQUALS: case KeyEvent.KEYCODE_PLUS: return pages.control(KeyEvent.KEYCODE_BUTTON_R1);
            case KeyEvent.KEYCODE_MINUS: return pages.control(KeyEvent.KEYCODE_BUTTON_L1);
            default: return pages.control(key) || super.onKeyDown(key,event);
        }
    }
}
