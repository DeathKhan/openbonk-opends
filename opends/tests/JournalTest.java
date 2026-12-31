// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;

/** JVM test with a memory-only preference store and the real JSON serializer. */
final class JournalTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    private static SharedPreferences preferences(Map<String,String> store) {
        ClassLoader loader=JournalTest.class.getClassLoader();
        SharedPreferences.Editor editor=(SharedPreferences.Editor)Proxy.newProxyInstance(loader,
                new Class<?>[]{SharedPreferences.Editor.class},(self,method,args)->{
            switch(method.getName()){
                case "putString": store.put((String)args[0],(String)args[1]);return self;
                case "apply": return null;
                default: throw new AssertionError(method);
            }
        });
        return (SharedPreferences)Proxy.newProxyInstance(loader,new Class<?>[]{SharedPreferences.class},
                (self,method,args)->{
            switch(method.getName()){
                case "getString":return store.getOrDefault((String)args[0],(String)args[1]);
                case "edit":return editor;
                default:throw new AssertionError(method);
            }
        });
    }
    private static String[] run(int id,int kills,String outcome) {
        return new String[]{"id"+id,"Fox","Forest","1","85",""+kills,"3","4850","223.1",
            "Forest    1\n12","Sword    Lv 2\nBackpack    ×2",outcome,"","45\tDefeated boss "+id};
    }
    public static void main(String[] args)throws Exception {
        OpenDsHistory names=new OpenDsHistory(preferences(new HashMap<>()));
        String[] sample=run(98,1,"Defeat");
        sample[10]="FireStaff    Lv 2\nProjectileSpeed    Lv 1";
        sample[13]="45\tEncountered MinibossGolem";
        names.journal(1,sample);names.finish();
        check(names.label(0).contains("1 kill   ") && names.describe(0,true).contains("Stone Golem"));
        check(names.describe(0,false).contains("Projectile Speed Tome") && names.build(0).gear.containsKey("weapon/FireStaff"));
        Map<String,String> store=new HashMap<>();
        SharedPreferences prefs=preferences(store);
        OpenDsHistory h=new OpenDsHistory(prefs);
        h.journal(1,run(0,78,""));
        h.capture(1,"duplicate","ignore");
        check(h.count()==1 && h.label(0).contains("In progress"));
        h.journal(1,run(0,82,"Victory"));h.finish();
        check(h.resultFor("Run ended")==0 && h.best(0).contains("1 wins") && h.best(0).contains("82"));
        check(h.describe(0,true).contains("0m 45s    Defeated boss 0"));
        check(h.build(0).hero.equals("Fox") && h.build(0).gear.containsKey("weapon/Sword"));
        h.toggleFavorite(0);
        for(int i=1;i<=25;i++) {
            h.journal(1,run(i,i,"Defeat"));h.finish();
            if(i<=8)h.toggleFavorite(i);
        }
        h=new OpenDsHistory(prefs);
        check(h.count()==20 && h.favorites()==8 && h.favorite(0));
        check(h.describe(0,true).contains("Defeated boss 0") && h.best(0).contains("26 runs"));
        check(h.resultFor("Run ended")==-1);
        String[] other=run(26,120,"Victory");
        other[1]="Calcium";h.journal(1,other);h.finish();
        check(h.best(0).contains("Fox across stages    82") && h.best(0).contains("Forest T1 across heroes    120"));
        h.journal(1,run(30,500,""));h.journal(1,new String[]{"id30","Left run"});h.finish();
        check(!h.best(0).contains("500") && h.label(19).contains("Left run"));
        String[] replay=run(31,200,"");
        h.journal(1,replay);
        String[] next=run(32,205,"");next[12]="restart";h.journal(1,next);
        check(h.label(18).contains("Restarted") && h.label(19).contains("In progress"));
        check(new JSONArray(store.get("runs")).length()==20);
        System.out.println("PASS: journal persistence, favorites, record eligibility, timeline, replay build and restarts");
    }
}
