// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.SharedPreferences;
import java.util.*;
import static dev.opends.OpenDsBuilds.*;

final class OpenDsBuildStore {
    private final SharedPreferences prefs;
    final List<Plan> presets=OpenDsBuilds.presets(), custom=new ArrayList<>();
    Plan active;

    OpenDsBuildStore(SharedPreferences prefs) {
        this.prefs=prefs;
        if(!prefs.contains("builds.v1")) {
            for(int slot=0;slot<3;slot++) {
                Plan b=new Plan("Plan "+(slot+1));
                for(String id:prefs.getStringSet(slot==0?"pinned":"pinned_"+slot,Collections.emptySet()))
                    if(IDS.contains(id))b.gear.put(id,CORE);
                if(!b.gear.isEmpty()) {
                    custom.add(b);
                    if(prefs.getInt("planSlot",0)==slot)active=b;
                }
            }
            save();
        } else {
            for(String line:prefs.getString("builds.v1","").split("\n")) {
                Plan b=parse(line);
                if(b!=null)custom.add(b);
            }
            String selected=prefs.getString("activeBuild","");
            for(Plan b:all())if(b.name.equals(selected))active=b;
        }
    }
    private List<Plan> all(){List<Plan> list=new ArrayList<>(presets);list.addAll(custom);return list;}
    boolean taken(String name,Plan except) {
        for(Plan b:all())if(b!=except && b.name.equalsIgnoreCase(name))return true;
        return false;
    }
    Plan create(Plan source) {
        String name=source.name;
        for(int i=2;taken(name,null);i++) {
            String tail=" "+i;
            name=source.name.substring(0,Math.min(source.name.length(),32-tail.length()))+tail;
        }
        Plan result=source.copy(name);
        custom.add(result);save();return result;
    }
    void save() {
        StringBuilder out=new StringBuilder();
        for(Plan b:custom)out.append(b.export()).append('\n');
        prefs.edit().putString("builds.v1",out.toString()).putString("activeBuild",active==null?"":active.name).apply();
    }
}
