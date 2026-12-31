// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.res.Resources;
import android.graphics.*;
import android.graphics.drawable.BitmapDrawable;
import android.util.LruCache;
import java.util.Locale;

/** Original small, pixel-aligned symbols. Live inventory previews are memory-only. */
final class OpenDsIcons {
    private static final int BLACK=0xff090f15, GOLD=0xfff4b641, SUN=0xffffec9e, RUST=0xff9f5322,
            RED=0xffeb6546, DARK=0xff632e24, BLUE=0xff459bd1, SKY=0xff8be1ff, ICE=0xffd5f6ef,
            STEEL=0xff76909d, SEA=0xff218681, MINT=0xff66ebbd, GREEN=0xff386749, OAK=0xff785533;
    private final LruCache<String,Bitmap> local=new LruCache<>(48);
    private final LruCache<String,Bitmap> live=new LruCache<>(80);
    static boolean isChoice(String id) {
        return id!=null && (id.startsWith("choice/") || id.startsWith("silhouette/") || id.startsWith("weaponpreview/") ||
                id.startsWith("passivepreview/") || id.startsWith("shrine/"));
    }
    Bitmap live(String id) {return id==null?null:live.get(id);}
    void accept(String key, int[] rgba) {
        if (key!=null && rgba!=null && rgba.length==64*64)
            live.put(key,Bitmap.createBitmap(rgba,64,64,Bitmap.Config.ARGB_8888));
    }
    Bitmap symbol(String kind) {
        Bitmap image=local.get(kind);
        if (image!=null) return image;
        image=Bitmap.createBitmap(16,16,Bitmap.Config.ARGB_8888);
        Pixel p=new Pixel(new Canvas(image));
        p.draw(kind.toLowerCase(Locale.ROOT));
        local.put(kind,image);
        return image;
    }
    BitmapDrawable drawable(Resources r,String id,String symbol,int px) {
        Bitmap bmp=live(id);
        BitmapDrawable d=new BitmapDrawable(r,bmp!=null?bmp:symbol(symbol));
        d.setFilterBitmap(false);d.setAntiAlias(false);d.setBounds(0,0,px,px);
        return d;
    }
    static final class Pixel {
        final Canvas c;
        final Paint p=new Paint();
        Pixel(Canvas canvas) {c=canvas;}
        void box(int x,int y,int w,int h,int col) {p.setColor(col);c.drawRect(x,y,x+w,y+h,p);}
        void gem(int x,int y,int r,int col) {
            for(int i=-r;i<=r;i++)box(x-r+Math.abs(i),y+i,(r-Math.abs(i))*2+1,1,col);
        }
        void chevron(int x,int y,int color) {
            for(int i=0;i<3;i++) {box(x-i,y+i,2,2,color);box(x+i,y+i,2,2,color);}
        }
        void crown() {
            box(1,4,2,6,GOLD);box(7,2,2,8,SUN);box(13,4,2,6,GOLD);
            box(3,7,2,4,GOLD);box(11,7,2,4,GOLD);box(3,9,10,3,GOLD);box(3,12,10,1,RUST);
        }
        void pickup() {
            gem(6,8,6,BLACK);gem(6,8,5,BLUE);gem(6,8,3,SKY);box(5,5,2,3,ICE);
        }
        void shrine(String effect) {
            switch(effect) {
                case "gold":
                    gem(8,8,7,BLACK);gem(8,8,6,RUST);gem(8,7,5,GOLD);box(7,4,2,6,SUN);return;
                case "health":case "maxhealth":case "healthregen":case "lifesteal":
                    box(2,3,5,6,RED);box(9,3,5,6,RED);gem(8,8,6,RED);box(3,4,3,2,0xffffae9c);return;
                case "landing":
                    box(6,1,4,5,STEEL);box(6,5,7,3,ICE);box(6,8,8,2,STEEL);
                    box(2,12,3,1,MINT);box(6,13,5,1,MINT);box(12,12,3,1,MINT);return;
                case "doublejump":case "jumpheight":
                    chevron(7,2,ICE);chevron(7,8,SKY);return;
                case "elitestrike":
                    crown();for(int i=0;i<8;i++)box(6+i,12-i,2,2,ICE);box(7,12,3,2,STEEL);return;
                case "elitespawnincrease":case "difficulty":
                    crown();return;
                case "powerboost":case "powerchance":
                    pickup();
                    if(effect.equals("powerboost")){chevron(11,2,SUN);box(11,3,2,7,GOLD);}
                    else {box(9,9,7,7,BLACK);box(10,10,5,5,ICE);box(10,10,1,1,SEA);box(12,12,1,1,SEA);box(14,14,1,1,SEA);}
                    return;
                case "critdamage":case "critchance":
                    gem(8,8,6,RED);gem(8,8,4,BLACK);gem(8,8,1,SUN);
                    box(7,1,2,4,ICE);box(1,7,4,2,ICE);box(12,7,3,2,ICE);box(7,12,2,3,ICE);return;
                case "armor":case "shield":draw("shield");return;
                case "damagemultiplier":case "attackspeed":draw("sword");return;
                case "goldincreasemultiplier":shrine("gold");return;
                default:draw("tome");return;
            }
        }
        void draw(String s) {
            if(s.startsWith("shrine/") || s.startsWith("mark/")) {
                shrine(s.substring(s.indexOf('/')+1));
            } else if(s.equals("chest") || s.equals("saves")) {
                box(1,4,14,11,BLACK);box(3,2,10,2,BLACK);
                box(2,5,12,8,RUST);box(3,4,10,3,GOLD);box(3,4,10,1,SUN);
                box(3,10,10,3,DARK);box(3,10,10,1,RED);
                for(int i:new int[]{3,11}) {box(i,4,2,10,GOLD);box(i,4,1,8,SUN);}
                box(1,8,14,1,BLACK);box(6,7,4,5,BLACK);box(7,8,2,3,SUN);box(8,9,1,1,RUST);
            } else if(s.equals("shrine")||s.equals("microwave")) {
                box(2,12,12,3,BLACK);box(4,9,8,4,BLACK);box(3,12,10,2,STEEL);box(5,10,6,2,ICE);
                gem(8,5,5,BLACK);gem(8,5,4,SEA);gem(8,4,3,MINT);gem(8,3,1,ICE);
            } else if(s.equals("portal")||s.equals("coffin")) {
                box(3,3,10,11,BLACK);box(5,1,6,14,BLACK);
                box(4,4,8,9,BLUE);box(6,2,4,12,SKY);box(5,4,6,8,MINT);
                box(6,5,4,7,SEA);box(7,5,3,6,BLACK);box(4,7,1,3,ICE);box(6,2,4,1,ICE);
                box(2,13,12,2,BLACK);box(4,13,8,1,STEEL);
            } else if(s.equals("boss")||s.equals("leave game")) {
                box(2,3,12,8,BLACK);box(4,1,8,13,BLACK);box(5,2,6,11,RED);box(3,4,10,6,RED);
                box(4,6,3,3,BLACK);box(9,6,3,3,BLACK);box(4,6,2,1,SUN);box(10,6,2,1,SUN);
                box(6,11,1,3,DARK);box(9,11,1,3,DARK);
            } else if(s.equals("merchant")||s.equals("gold")) {
                gem(8,9,6,BLACK);gem(8,9,5,RUST);gem(8,8,4,GOLD);
                box(5,1,6,4,BLACK);box(6,2,4,2,RED);box(5,5,6,1,SUN);box(7,7,2,4,SUN);
            } else if(s.equals("desert")) {
                box(6,1,5,14,BLACK);box(7,2,3,12,GREEN);box(7,2,1,11,MINT);
                box(2,5,3,6,BLACK);box(3,6,1,4,MINT);box(3,9,4,2,GREEN);
                box(11,4,3,6,BLACK);box(12,5,1,4,MINT);box(9,8,4,2,GREEN);
                box(3,14,11,1,GOLD);box(8,1,2,2,RED);
            } else if(s.equals("longbow")) {
                for(int i=0;i<12;i++){
                    box(4,2+i,1,1,ICE);
                    box(5+(5-Math.abs(i-5))/2,2+i,3,1,RUST);
                    box(5+(5-Math.abs(i-5))/2,2+i,1,1,GOLD);
                }
                box(2,7,13,1,SUN);gem(13,7,2,STEEL);
            } else if(s.equals("battle axe")) {
                for(int i=0;i<10;i++)box(2+i,13-i,2,2,RUST);
                box(5,2,9,4,STEEL);box(9,4,5,6,STEEL);
                box(5,2,9,1,ICE);box(13,4,1,6,ICE);box(9,4,2,3,GOLD);
            } else if(s.equals("forest")||s.equals("stage")) {
                box(6,9,4,7,BLACK);box(7,11,2,4,OAK);
                for(int y=0;y<3;y++){
                    int row=1+y*3;
                    for(int i=0;i<5;i++){
                        box(7-i-y,row+i,2+2*i+2*y,2,BLACK);
                        box(8-i-y,row+i,2*i+2*y,1,i<2?MINT:GREEN);
                    }
                }
            } else if(s.equals("armor")||s.equals("aegis")||s.equals("shield")||s.equals("gear")) {
                gem(8,8,7,BLACK);box(1,2,14,7,BLACK);
                gem(8,8,6,GOLD);box(2,3,12,6,GOLD);gem(8,8,4,BLUE);box(4,4,8,4,BLUE);
                box(4,4,4,4,SKY);box(8,4,1,8,STEEL);box(2,3,12,1,SUN);
            } else if(s.equals("tome")||s.equals("quests")||s.equals("book")) {
                box(2,1,12,14,BLACK);box(3,2,10,10,RED);box(3,12,10,2,SUN);
                box(4,2,2,10,DARK);box(4,2,1,10,GOLD);gem(9,6,2,GOLD);gem(9,6,1,SUN);
            } else if(s.equals("firestaff")||s.equals("staff")) {
                for(int i=0;i<10;i++) {
                    box(i+1,13-i,3,3,BLACK);
                }
                for(int i=0;i<10;i++)box(i+2,14-i,1,1,i%3==0?SUN:GOLD);
                gem(11,5,5,BLACK);gem(11,5,4,RED);gem(11,5,2,SUN);box(12,1,2,3,RED);
            } else if(s.equals("item")||s.equals("effects")||s.equals("potion")) {
                box(5,1,6,7,BLACK);box(6,2,4,2,RUST);box(6,5,4,3,ICE);
                box(3,8,10,5,BLACK);box(5,6,6,9,BLACK);box(4,8,8,5,ICE);
                box(5,9,6,4,SEA);box(6,13,4,1,SEA);box(5,9,6,1,MINT);box(6,8,1,2,ICE);
            } else if(s.equals("resume") || s.equals("start run")) {
                for(int n=0;n<7;n++){
                    box(3,1+n,3+n,1,BLACK);box(3,14-n,3+n,1,BLACK);
                    box(4,2+n,1+n,1,SUN);box(4,13-n,1+n,1,GOLD);
                }
            } else if(s.equals("sword")||s.equals("dagger")) {
                for(int i=0;i<10;i++)box(4+i,9-i,4,4,BLACK);
                for(int i=0;i<9;i++) {box(5+i,10-i,2,2,STEEL);box(5+i,9-i,2,1,ICE);}
                box(3,8,2,2,BLACK);box(7,12,2,2,BLACK);
                for(int i=0;i<6;i++)box(3+i,8+i,2,1,GOLD);
                box(1,12,3,3,BLACK);box(2,13,2,1,SUN);box(3,11,2,2,OAK);
            } else {
                gem(8,8,7,BLACK);gem(8,8,6,STEEL);gem(8,8,5,SEA);
                gem(8,8,3,MINT);gem(7,7,1,ICE);
            }
        }
    }
}
