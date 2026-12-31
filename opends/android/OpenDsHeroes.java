// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.ArrayList;
import java.util.List;

/** One Unity character menu snapshot. Indices refer only to that snapshot. */
final class OpenDsHeroes {
    static final int OWNED=2, CURRENT=11, LOCKED=12, CURRENT_LOCKED=13,
            IN_SHOP=14, CURRENT_SHOP=15, SHOP=16, HATS=17, CHOOSE=18, BACK=27;
    final List<Integer> roster=new ArrayList<>(), other=new ArrayList<>();
    final int current, back, hats, primary;
    final String[] fields;
    private final int[] kinds;
    private final String[] names;

    OpenDsHeroes(String[] names,int[] kinds) {
        this.names=names;
        this.kinds=kinds;
        int selected=-1, leave=-1, hat=-1, buy=-1, choose=-1;
        boolean ambiguous=false;
        for(int i=0;i<kinds.length;i++) {
            switch(kinds[i]) {
                case CURRENT: case CURRENT_LOCKED: case CURRENT_SHOP:
                    if(selected>=0)ambiguous=true;
                    selected=i;
                    roster.add(i);
                    break;
                case OWNED: case LOCKED: case IN_SHOP: roster.add(i); break;
                case SHOP: buy=i; break;
                case CHOOSE: choose=i; break;
                case HATS: hat=i; break;
                case BACK: leave=i; break;
                default:
                    if(kinds[i]==0 && "Back".equalsIgnoreCase(names[i].trim())) {
                        if(leave<0)leave=i;
                    } else other.add(i);
            }
        }
        String[] data=selected<0 ? new String[0] : names[selected].split("\n",-1);
        // A partial selection must never inherit the last hero's action.
        current=!ambiguous && data.length==8 && !data[0].isEmpty() ? selected : -1;
        fields=current<0 ? new String[0] : data;
        primary=current<0 ? -1 : kinds[current]==CURRENT ? choose : kinds[current]==CURRENT_SHOP ? buy : -1;
        back=leave;
        hats=hat;
    }

    int detailToken(int[] commands,boolean rosterOpen) {
        return !rosterOpen && current>=0 && commands.length==names.length ? commands[current] : 0;
    }

    String name(int i) {
        int end=names[i].indexOf('\n');
        return end<0 ? names[i] : names[i].substring(0,end);
    }
    boolean locked(int i) {return kinds[i]==LOCKED || kinds[i]==CURRENT_LOCKED;}
    boolean purchasable(int i) {return kinds[i]==IN_SHOP || kinds[i]==CURRENT_SHOP;}
    String status(int i) {return locked(i) ? "Locked" : purchasable(i) ? "In shop" : "";}
    int adjacent(int step) {
        if(current<0 || roster.size()<2)return -1;
        return roster.get(Math.floorMod(roster.indexOf(current)+step,roster.size()));
    }
}
