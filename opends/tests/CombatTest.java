// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.Arrays;

final class CombatTest {
    static void expect(boolean b) { if (!b) throw new AssertionError(); }
    static void near(float a,float b) { expect(Math.abs(a-b)<.0001f); }
    static void project(OpenDsCombat s,int mode,float turn,float zoom,float panX) {
        s.project(mode,200,180,100,30,15,50,turn,zoom,panX,0,30,15);
    }
    public static void main(String[] args) {
        OpenDsCombat s=new OpenDsCombat();
        String[] none=new String[0];int[] zero=new int[0];
        expect(OpenDsCombat.layers(0,false)==0 && OpenDsCombat.layers(0,true)==2);
        expect(OpenDsCombat.layers(1,false)==1 && OpenDsCombat.layers(3,true)==3);
        expect(s.accept(new float[]{40,15,30,25,30,15,31,15,80,15,Float.NaN,5,7,Float.POSITIVE_INFINITY},none,zero));
        project(s,1,0,1,0);
        expect(s.dotFloats==4);near(s.dots[0],220);near(s.dots[1],180);near(s.dots[2],200);near(s.dots[3],160);
        project(s,1,90,2,.1f);
        near(s.dots[0],220);near(s.dots[1],140);near(s.dots[2],180);near(s.dots[3],180);
        float[] crowd=new float[1024];
        for (int i=0;i<512;i++) {crowd[i*2]=40;crowd[i*2+1]=15;}
        expect(s.accept(crowd,none,zero));
        project(s,2,0,1,0);
        expect(s.heat[6*12+7]==512 && s.directions[0]==512);
        expect(OpenDsCombat.alpha(0)==0 && OpenDsCombat.alpha(1)==35 && OpenDsCombat.alpha(512)==117);
        for(int d=0;d<8;d++) {
            project(s,3,d*45,1,0);
            expect(s.directions[(8-d)%8]==512 && Arrays.stream(s.directions).sum()==512);
        }
        // Distance uses the visible centre, bearings start at the panned player.
        expect(s.accept(new float[]{48,15,47.99f,15,10,15},none,zero));
        project(s,2,0,1,0);
        expect(s.directions[0]==1 && Arrays.stream(s.directions).sum()==1);
        project(s,3,0,2,.28f);
        expect(s.directions[4]==1 && Arrays.stream(s.directions).sum()==1);
        near(OpenDsCombat.fraction(-1),0);near(OpenDsCombat.fraction(1100),1);
        near(OpenDsCombat.segmentStart(.1f,431),0);
        near(OpenDsCombat.segmentStart(.72f,55),.665f);
        expect(s.accept(new float[0],new String[]{"Boss","18","2/3",""},new int[]{180,150,30,0}));
        expect(s.bosses()==1 && s.enemies()==0);
        expect(!s.accept(new float[1],none,zero) && s.bosses()==0);
        expect(!s.accept(new float[1026],none,zero));
        expect(!s.accept(new float[2],new String[4],new int[4]));
        expect(!s.accept(new float[2],new String[4],new int[8]));
        expect(!s.accept(new float[2],new String[16],new int[16]));
        expect(!s.accept(null,none,zero) && s.enemies()==0);
        s.clear();project(s,2,0,1,0);
        expect(s.bosses()==0 && s.dotFloats==0 && Arrays.stream(s.heat).sum()==0);
        System.out.println("PASS: radar projection, density, bearings, combat bounds, panel toggles and boss effects");
    }
}
