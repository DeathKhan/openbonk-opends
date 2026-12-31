// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/** Combat layers use the map's existing display and render clock. */
final class OpenDsCombatHud {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint type=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF ring=new RectF();
    private final OpenDsSkin skin;
    final OpenDsCombat sample=new OpenDsCombat();
    OpenDsCombatHud(OpenDsSkin skin) {
        this.skin=skin;
        type.setTypeface(skin.type);
        type.setShadowLayer(2,1,2,OpenDsSkin.INK);
    }
    int reservedHeight(int height) {
        int n=sample.bosses();
        return Math.round(height*(n==0?0:n==1?.118f:n==2?.195f:.255f));
    }

    void radar(Canvas canvas,int mode,float cx,float cy,float r,float px,float py,float zoom) {
        if (mode==OpenDsCombat.DOTS) {
            if (sample.dotFloats==0) return;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(Math.max(3,r*.035f));
            paint.setColor(0xee270e12);
            canvas.drawPoints(sample.dots,0,sample.dotFloats,paint);
            paint.setStrokeWidth(Math.max(2,r*.023f));
            paint.setColor(0xffff6a50);
            canvas.drawPoints(sample.dots,0,sample.dotFloats,paint);
            return;
        }
        if (mode==OpenDsCombat.HEAT) {
            paint.setStyle(Paint.Style.FILL);
            float step=r*2/OpenDsCombat.GRID;
            for (int i=0;i<sample.heat.length;i++) {
                if (sample.heat[i]==0) continue;
                paint.setColor((OpenDsCombat.alpha(sample.heat[i])<<24)|0x00ff4821);
                canvas.drawCircle(cx-r+(i%OpenDsCombat.GRID+.5f)*step,
                        cy-r+(i/OpenDsCombat.GRID+.5f)*step,r*.118f,paint);
            }
        }
        float size=r*Math.max(.17f,.124f*zoom);
        ring.set(px-size,py-size,px+size,py+size);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        for (int i=0;i<sample.directions.length;i++) {
            int n=sample.directions[i];
            if (n==0) continue;
            float width=Math.min(34,12+n*5);
            paint.setStrokeWidth(r*.027f);
            paint.setColor(0xdd240d0a);
            canvas.drawArc(ring,45*i-width/2,width,false,paint);
            paint.setStrokeWidth(r*.016f);
            paint.setColor(n<3?0xffffbc61:0xffff553c);
            canvas.drawArc(ring,45*i-width/2,width,false,paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void label(Canvas c,String text,float left,float right,float baseline,int color) {
        if (text.isEmpty() || left>=right) return;
        type.setColor(color);
        if (type.measureText(text)<=right-left) {
            c.drawText(text,left,baseline,type);
            return;
        }
        float dots=type.measureText("...");
        int end=type.breakText(text,true,Math.max(0,right-left-dots),null);
        if (end>0 && Character.isHighSurrogate(text.charAt(end-1))) end--;
        if (end>0) c.drawText(text,0,end,left,baseline,type);
        if (right-left>=dots) c.drawText("...",left+type.measureText(text,0,end),baseline,type);
    }

    void bosses(Canvas c,int w,int height) {
        int count=sample.bosses();
        if (count==0 || height==0) return;
        float row=(float)height/count, margin=w*.026f, width=w-2*margin;
        float left=margin, right=w-margin;
        float headSize=Math.min(w*.052f,row*.51f)*skin.scale;
        paint.setStyle(Paint.Style.FILL);
        for (int i=0;i<count;i++) {
            int index=4*i;
            type.setTextSize(headSize);
            float y=row*i, baseline=y+row*.435f;
            String name=sample.text[index],hp=sample.text[index+1];
            String armor=sample.text[index+2],note=sample.text[index+3];
            float hpWidth=Math.min(width*.35f,type.measureText(hp));
            label(c,hp,right-hpWidth,right,baseline,OpenDsSkin.PAPER);
            float end=right-hpWidth-margin;
            if (!armor.isEmpty()) {
                float aw=Math.min(width*.2f,type.measureText(armor));
                label(c,armor,end-aw,end,baseline,0xff99d8fe);
                end-=aw+margin;
            }
            label(c,name,left,end,baseline,OpenDsSkin.PAPER);
            float top=y+row*.56f,bottom=y+row*.945f;
            paint.setColor(OpenDsSkin.INK);
            c.drawRect(left-3,top-3,right+3,bottom+3,paint);
            paint.setColor(0xff402623);
            c.drawRect(left,top,right,bottom,paint);
            float fraction=OpenDsCombat.fraction(sample.stats[index]);
            paint.setColor(0xff000000|sample.stats[index+3]);
            c.drawRect(left,top,left+width*fraction,bottom,paint);
            for(int effect=2;effect>0;effect--) {
                float start=OpenDsCombat.segmentStart(fraction,sample.stats[index+effect]);
                paint.setColor(effect==2?0xff639637:0xff992053);
                c.drawRect(left+width*start,top,left+width*fraction,bottom,paint);
                fraction=start;
            }
            if (!note.isEmpty()) {
                type.setTextSize(row*.34f*skin.scale);
                float noteWidth=type.measureText(note);
                float at=left+Math.max(0,(width-noteWidth)*.5f);
                float line=(top+bottom-type.ascent()-type.descent())*.5f;
                label(c,note,at,right,line,OpenDsSkin.PAPER);
            }
        }
    }
}
