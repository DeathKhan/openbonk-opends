// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.*;
import static dev.opends.OpenDsBuilds.*;

public final class BuildsTest {
    private static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args) {
        Set<String> names=new HashSet<>();
        for(Plan p:presets()){
            check(names.add(p.name) && !p.gear.isEmpty() && p.gear.containsValue(CORE));
            Plan copy=parse(p.export());
            if(copy==null)throw new AssertionError(p.name);
            check(copy.export().equals(p.export()));
            copy.gear.clear();
            check(!p.gear.isEmpty());
        }
        check(names.size()==10);
        for(String bad:new String[]{"","OpenDS/2|Unknown|Fox","OpenDS/1|Test|Bogus","OpenDS/1|Bad\nname|",
                "OpenDS/1|Test||0:weapon/Unknown","OpenDS/1|Test||3:tome/Damage","OpenDS/1|Test||0:tome/Damage|2:tome/Damage"})
            check(parse(bad)==null);
        Plan p=presets().get(0);
        String context="\nFox\t1\t1\nweapon/FireStaff tome/Silver\ntome/Cooldown tome/Damage weapon/Bow\n";
        check(advise(p,"weapon/FireStaff\t1"+context+"Projectiles").text.equals("Core · More projectiles"));
        check(advise(p,"weapon/FireStaff\t1"+context+"SizeMultiplier").text.equals("Core weapon for Fox"));
        check(advise(p,"weapon/Bow\t"+context).role==BACKUP);
        check(advise(p,"tome/Silver\t1"+context).role==OTHER);
        check(advise(p,"tome/Damage\t"+context).text.equals("Save a slot for Cooldown"));
        check(advise(p,"tome/Cooldown\t"+context).role==CORE);
        check(advise(p,"tome/Damage\t"+context.replace("tome/Cooldown ","")).role==PREFERRED);
        check(advise(p,"tome/Damage\t"+context.replace("tome/Silver","tome/Cooldown")).role==PREFERRED);
        check(advise(p,"tome/Damage\t"+context.replace("1\t1","1\t2")).role==PREFERRED);
        check(advise(p,"item/Backpack\t2"+context).role==PREFERRED);
        check(advise(null,"weapon/Bow\t"+context)==null && advise(p,"")==null);
        Plan history=fromRun("FireStaff    Lv 4\nSilver    Lv 1\nMoldyCheese    ×3\nUnknown    Lv 1","Forest");
        check(history.gear.size()==3 && history.gear.get("item/MoldyCheese")==PREFERRED && history.gear.get("weapon/FireStaff")==CORE);
        check(parse(history.export()).gear.equals(history.gear));
        System.out.println("PASS: 10 presets, sharing, run snapshots, slot protection, availability, hero and stat guidance");
    }
}
