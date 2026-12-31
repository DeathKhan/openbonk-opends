// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.HashMap;
import java.util.Map;

/** Pure input policy shared by the Android host and JVM regression suite. */
final class OpenDsControlLogic {
    static final int[] BUTTONS={96,97,99,100,102,103,106,107};
    static final String[] NAMES={"A","B","X","Y","L1","R1","L3","R3"};
    static int index(int code) {
        for(int i=0;i<BUTTONS.length;i++)if(BUTTONS[i]==code)return i;
        return -1;
    }
    static final String DEFAULT="01234567";
    static String normalized(String map) {
        if(map==null || map.length()!=8)return DEFAULT;
        for(int i=0;i<8;i++)if(map.indexOf('0'+i)<0)return DEFAULT;
        return map;
    }
    static String swap(String map,int left,int right) {
        char[] chars=normalized(map).toCharArray();
        char tmp=chars[left];chars[left]=chars[right];chars[right]=tmp;
        return String.valueOf(chars);
    }
    static int mapped(String map,int code,boolean swapAB) {
        int i=index(code);
        if(i<0)return code;
        int logical=normalized(map).charAt(i)-'0';
        return BUTTONS[swapAB && logical<2?1-logical:logical];
    }
    static int command(int ticket,int operation) {
        return ticket>=0 || (ticket&2047)!=0 || operation<0 || operation>2047?0:ticket-operation;
    }
    static int slider(float value,float min,float max) {
        return max<=min?0:Math.min(1000,Math.max(0,Math.round((value-min)*1000f/(max-min))));
    }
    static final class Stick {
        int direction;
        long next;
        boolean neutral,queued,hat;
        void observeGame(float hx,float hy,float x,float y) {
            direction=0;
            hat=Math.max(Math.abs(hx),Math.abs(hy))>.5f;
            neutral=!hat && Math.max(Math.abs(x),Math.abs(y))<.2f;
        }
        int sample(float hx,float hy,float x,float y,long now) {
            // A fresh D-pad edge wins immediately, even over a moving stick.
            // Its release must not turn held gameplay movement into a second step.
            boolean digital=Math.abs(hx)>.5f || Math.abs(hy)>.5f;
            if(digital!=hat){direction=0;neutral=digital;hat=digital;}
            if(digital){x=hx;y=hy;neutral=true;}
            float magnitude=Math.max(Math.abs(x),Math.abs(y));
            if(magnitude<.2f) {neutral=true;direction=0;return 0;}
            if(!neutral || magnitude<.55f){direction=0;return 0;}
            int key=Math.abs(x)>Math.abs(y)?(x<0?21:22):(y<0?19:20);
            if(direction==key && now<next)return 0;
            next=now+(direction==key?150:365);direction=key;return key;
        }
    }
    final Map<Integer,Stick> sticks=new HashMap<>();
    final java.util.Set<Integer> toggled=new java.util.HashSet<>();
    void toggle(int device){if(!toggled.remove(device))toggled.add(device);sticks.remove(device);}
    void clear(){sticks.clear();toggled.clear();}
}
