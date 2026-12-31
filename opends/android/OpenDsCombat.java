// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.Arrays;

/** Bounded Unity snapshot and reusable projected buffers, owned by the UI thread. */
final class OpenDsCombat {
    static final int OFF=0, DOTS=1, HEAT=2, DIRECTION=3;
    static final int GRID=12, MAX_ENEMIES=512, MAX_BOSSES=3;
    private static final float[] EMPTY=new float[0];
    private static final String[] NO_TEXT=new String[0];
    private static final int[] NO_STATS=new int[0];
    private float[] positions=EMPTY;
    String[] text=NO_TEXT;
    int[] stats=NO_STATS;
    final int[] heat=new int[GRID*GRID], directions=new int[8];
    final float[] dots=new float[MAX_ENEMIES*2];
    int dotFloats;
    int bosses() { return stats.length/4; }
    int enemies() { return positions.length/2; }
    void clear() { positions=EMPTY; text=NO_TEXT; stats=NO_STATS; }

    // JNI creates new arrays on the Android side for each call. Never retain a
    // malformed packet or let a missed boss row shift the remaining HP values.
    boolean accept(float[] pairs, String[] labels, int[] numbers) {
        if (pairs==null || pairs.length>MAX_ENEMIES*2 || (pairs.length&1)!=0 ||
                labels==null || numbers==null || labels.length!=numbers.length ||
                labels.length>MAX_BOSSES*4 || (labels.length&3)!=0) {
            clear();return false;
        }
        for (String s:labels) {
            if (s==null || s.length()>256) { clear();return false; }
        }
        positions=pairs; text=labels; stats=numbers;
        return true;
    }
    static int layers(int mode,boolean bosses) {
        return (mode>=DOTS && mode<=DIRECTION ? 1 : 0) | (bosses ? 2 : 0);
    }
    static int alpha(int hits) { return hits<=0 ? 0 : Math.min(117,24+11*hits); }
    static float fraction(int value) { return Math.max(0,Math.min(value,1000))*.001f; }
    static float segmentStart(float end, int length) { return Math.max(0,end-fraction(length)); }

    // x,z refer to the centre of the camera texture. cx,cy are the centre of the
    // visible dial, which can be different after a pan. Rotate once per frame.
    void project(int mode, float cx,float cy,float radius, float x,float z,float extent,
                 float heading,float zoom,float panX,float panY,float px,float pz) {
        dotFloats=0;
        if (mode==HEAT) Arrays.fill(heat,0);
        if (mode==DIRECTION || mode==HEAT) Arrays.fill(directions,0);
        if (positions.length==0 || mode==OFF || !(extent>0) || !(radius>0) || !(zoom>0)) return;
        double radians=Math.toRadians(heading);
        float cos=(float)Math.cos(radians), sin=(float)Math.sin(radians);
        float k=zoom/extent, safe=.92f*.92f;
        float playerU=2*panX+k*((px-x)*cos-(pz-z)*sin);
        float playerV=2*panY-k*((px-x)*sin+(pz-z)*cos);
        float danger=18f*k;
        for (int i=0;i<positions.length;i+=2) {
            float dx=positions[i]-x, dz=positions[i+1]-z;
            float u=2*panX+k*(dx*cos-dz*sin), v=2*panY-k*(dx*sin+dz*cos);
            if (!Float.isFinite(u) || !Float.isFinite(v)) continue;
            float du=u-playerU, dv=v-playerV;
            if (mode==DOTS) {
                // Keep the player glyph and the edge of the game sprite clear.
                if (u*u+v*v>safe || du*du+dv*dv<.0049f*zoom*zoom) continue;
                dots[dotFloats++]=cx+u*radius;
                dots[dotFloats++]=cy+v*radius;
                continue;
            }
            if (mode==HEAT && u>=-1 && v>=-1 && u<1 && v<1) {
                int col=Math.min(GRID-1,(int)((u+1)*(GRID/2)));
                int row=Math.min(GRID-1,(int)((v+1)*(GRID/2)));
                heat[row*GRID+col]++;
            }
            if (u*u+v*v<danger*danger && (du!=0 || dv!=0)) {
                int sector=(int)Math.round(Math.atan2(dv,du)*(4/Math.PI))&7;
                directions[sector]++;
            }
        }
    }
}
