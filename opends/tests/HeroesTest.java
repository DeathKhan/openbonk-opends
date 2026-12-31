// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import static dev.opends.OpenDsHeroes.*;

public final class HeroesTest {
    private static void check(boolean ok) { if(!ok)throw new AssertionError(); }
    public static void main(String[] args) {
        String owned="Fox\nRank 2 · 8 Runs\nFast\nSword\nCuts\nDash\nMoves quickly\n";
        String locked="Knight\n\n\n\n\n\n\nFinish runs (3 / 5)";
        String price="Elf\nRank 1 · 0 Runs\n\nBow\nShoots\nAim\nHits\n250 Silver";
        OpenDsHeroes h=new OpenDsHeroes(
            new String[]{"Back",owned,"Hats","Knight","Elf","Choose Fox","View in shop"},
            new int[]{BACK,CURRENT,HATS,LOCKED,IN_SHOP,CHOOSE,SHOP});
        check(h.detailToken(new int[]{8,9,10,11,12,13,14},false)==9);
        check(h.detailToken(new int[]{8,9,10,11,12,13,14},true)==0);
        check(h.detailToken(new int[]{8,9},false)==0);
        check(h.roster.size()==3 && h.current==1 && h.back==0 && h.hats==2 && h.primary==5);
        check(h.fields.length==8 && h.fields[7].isEmpty() && "Moves quickly".equals(h.fields[6]));
        check(h.name(1).equals("Fox") && h.adjacent(-1)==4 && h.adjacent(1)==3);
        check(h.locked(3) && h.purchasable(4) && h.status(1).isEmpty());
        h=new OpenDsHeroes(new String[]{locked,"Choose Fox","View in shop","Back"},
                new int[]{CURRENT_LOCKED,CHOOSE,SHOP,0});
        check(h.primary<0 && h.back==3 && h.fields[7].contains("3 / 5") && h.adjacent(1)<0);
        h=new OpenDsHeroes(new String[]{price,"Choose Fox","View in shop"},
                new int[]{CURRENT_SHOP,CHOOSE,SHOP});
        check(h.primary==2 && h.fields[2].isEmpty() && h.fields[7].equals("250 Silver"));
        h=new OpenDsHeroes(new String[]{"??\n\n\n\n\n\n\n","Hats"},new int[]{CURRENT_LOCKED,HATS});
        check(h.current==0 && h.name(0).equals("??") && h.fields[7].isEmpty());
        for(OpenDsHeroes bad:new OpenDsHeroes[]{
            new OpenDsHeroes(new String[]{"Fox","Choose Fox"},new int[]{OWNED,CHOOSE}),
            new OpenDsHeroes(new String[]{"Fox\n","Choose Fox"},new int[]{CURRENT,CHOOSE}),
            new OpenDsHeroes(new String[]{owned,locked,"Choose Fox"},new int[]{CURRENT,CURRENT_LOCKED,CHOOSE})})
            check(bad.current<0 && bad.primary<0 && bad.adjacent(1)<0);
        for(String key:new String[]{"choice/23","passivepreview/44","weaponpreview/45"})
            check(OpenDsIcons.isChoice(key));
        for(String key:new String[]{null,"","gear/1","weapon/FireStaff","achievement/4"})
            check(!OpenDsIcons.isChoice(key));
        System.out.println("PASS: character roster, locked requirements, prices and authorized actions");
    }
}
