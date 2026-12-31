// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.List;
import java.util.ArrayList;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** A ticket protects a reopened page from delayed replies, including after display replacement. */
final class OpenDsCatalog {
    private static final AtomicInteger generation=new AtomicInteger();
    static final int PLAN=7, EQUIPMENT=8, STATS=9, STANDINGS=10, BANISHED=11, ATTRIBUTES=12;
    static boolean inspecting(int page) {
        return page==EQUIPMENT || page==BANISHED || page==ATTRIBUTES;
    }
    static int ticket(int page) {
        if (page<0 || page>ATTRIBUTES) throw new IllegalArgumentException("Unknown panel page");
        if (page==0) return 0;
        return ((generation.incrementAndGet()&0x07ffffff)<<4) | page;
    }
    static int page(int ticket) {return ticket & 15;}
    static List<Integer> visible(String[] ids,int page,Set<String> planned) {
        ArrayList<Integer> displayed=new ArrayList<>();
        for (int n=0;n<ids.length;n++) if(page!=PLAN || planned.contains(ids[n]))displayed.add(n);
        return displayed;
    }
}
