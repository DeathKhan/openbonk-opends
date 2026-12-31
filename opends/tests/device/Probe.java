// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends.smoke;
import android.app.Activity;
import android.widget.EditText;
import dev.opends.*;
public class Probe extends Activity {
 OpenDsHost host;
 static { System.loadLibrary("probe"); }
 static native void frame(OpenDsHost host,boolean overview,float x,float z,boolean pattern);
 boolean menu=true, paused, offers;
 int stageNumber,tier;
 protected void onCreate(android.os.Bundle b){
  super.onCreate(b);
  host=new OpenDsHost(this);
  EditText text=new EditText(this);
  text.setHint("OpenDS test field");
  text.setSingleLine();
  setContentView(text);
  host.setPlaying(true);
  host.setMenuOpen(true);
  text.post(new Runnable(){boolean prior;
   public void run(){
    boolean now=host.isPresenting();
    if (prior!=now){prior=now;android.util.Log.e("OpenDsProbe","map="+now);}
    if(now){
     int cmd=host.takeCommand();
     if(cmd!=0)android.util.Log.e("OpenDsProbe","command="+cmd);
     if(cmd==40 || cmd==41) stageNumber=cmd-40;
     if(cmd==42 || cmd==43) tier=cmd-42;
     if(cmd==45) {
      menu=false;
      offers=getIntent().getBooleanExtra("offers",false);
      if(getIntent().getBooleanExtra("fog",false)) {
       byte[] explored=new byte[4096];
       // A hidden strip on the west edge of a north-up world appears below a player facing east.
       for(int i=0;i<explored.length;i++) explored[i]=(byte)((i%64)<18 ? 0 : 255);
       host.exploration(1,128,explored);
      }
     }
     if(cmd>=47 && cmd<=49) offers=false;
     if(cmd==3) paused=true;
     if(cmd==46)paused=false;
     int ticket=host.detailRequest(),req=ticket&15;
     if(req==4)host.details(ticket,new String[]{"weapon/1","weapon/2","weapon/3","weapon/4","weapon/5","weapon/6"},
        new String[]{"Firestaff\nLaunches a burst of flame.\nBurns nearby enemies.","Sword\nClose range","Longbow\nPiercing arrows.","Battle axe\nHeavy strikes.","Dagger\nRapid cuts.","Wand\nArcane burst."});
     else if(req==5)host.details(ticket,new String[]{"tome/1"},new String[]{"Haste\nMove faster."});
     else if(req==6)host.details(ticket,new String[]{"item/1"},new String[]{"Aegis\nBlocks one hit."});
     else if(req==7)host.details(ticket,new String[]{"weapon/1","weapon/2","weapon/3","weapon/4","weapon/5","weapon/6","tome/1","item/1"},
        new String[]{"Firestaff\nLaunches a burst of flame.\nBurns nearby enemies.","Sword\nClose range","Longbow\nPiercing arrows.","Battle axe\nHeavy strikes.","Dagger\nRapid cuts.","Wand\nArcane burst.","Haste\nMove faster.","Aegis\nBlocks one hit."});
     else if(req==8)host.details(ticket,new String[]{"weapon/2","weapon/1","tome/1","item/1"},
         new String[]{"Sword\nLv 2","Firestaff\nLv 1","Haste\nLv 2","Aegis\n×3"});
     else if(req==9)host.details(ticket,new String[]{"map","tier","time","level","gold","hp","max","refresh","skip","banish"},
         new String[]{stageNumber==0?"Forest":"Desert",String.valueOf(tier+1),"3:21","3","10","84","100","2","0","1"});
     else if(req>0)host.details(ticket,new String[]{"a"},new String[]{req==1?"Firestaff   2580    40 DPS":req==2?"Shield     19 s":"Reach the bridge     60%"});
     String icon=host.nextIcon();
     if("weapon/6".equals(icon)){
      int[] preview=new int[64*64];
      for(int n=0;n<preview.length;n++) {
       int dx=Math.abs(n%64-32),dy=Math.abs(n/64-32);
       if(dx+dy<28)preview[n]=dx+dy<15?0xffffd572:0xff267b65;
      }
      host.publishIcon(icon,preview);
     }
     boolean stage=getIntent().getBooleanExtra("stage",false);
     float x=stage?16:0,z=stage?-16:0;
     if (!menu && !stage && getIntent().getBooleanExtra("fog",false))
         host.landmarks(1,x,z,50,90,new int[]{1,2},new float[]{12,7,-13,17},new String[]{"Chest","Shrine"});
     else if (!menu) host.landmarks(1,x,z,50,90,new int[]{1,2,3},
         new float[]{12,7,-13,17,stage?-21:-32,-7},new String[]{"Chest","Shrine","Portal"});
     if (offers) host.publishChoices("Choose an upgrade","","","Sword   Lv 1",
         new String[]{"Sword   Lv 2\nMore damage","Armor   Lv 1\nReduced damage","Firestaff   Lv 1\nFire damage","Reroll   0"},
         new int[]{47,48,49,50},new int[]{1,1,1,7});
     else if (paused) host.publish("Paused","",(stageNumber==0?"Forest":"Desert")+"    Tier "+(tier+1)+"\n3:21    Level 3    Gold 10","Sword    Lv 2",new String[]{"Resume"},new int[]{46});
     else if (menu) host.publishChoices("Stage and tier","",(tier+1)+"x Silver gain","",
         new String[]{"Forest","Desert","Tier 1","Tier 2","Start run"},new int[]{40,41,42,43,45},
         new int[]{stageNumber==0?8:3,stageNumber==1?8:3,tier==0?9:4,tier==1?9:4,10});
     else host.publish("","Chest    14 m",(stageNumber==0?"Forest":"Desert")+"    Tier "+(tier+1)+"\n3:21    Level 3    Gold 10\nHealth 84 / 100","Sword    Lv 2\nFirestaff    Lv 1\nHaste    Lv 2\nAegis    ×3",new String[0],new int[0]);
     if (!menu) {
      int mode=host.mapMode(stage);
      if(mode!=0)frame(host,mode==2,x,z,getIntent().getBooleanExtra("pattern",false));
     }
    }
    if(!isDestroyed())text.postDelayed(this,100);
   }});
 }
 public boolean dispatchKeyEvent(android.view.KeyEvent e){return (host!=null && host.controller(e)) || super.dispatchKeyEvent(e);}
 public void onTopResumedActivityChanged(boolean top) {
  super.onTopResumedActivityChanged(top);
  if(host!=null)host.topResumed(top);
 }
 protected void onResume(){super.onResume();host.resume();}
 protected void onPause(){host.pause();super.onPause();}
}
