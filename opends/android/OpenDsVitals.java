// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Map;
import static dev.opends.OpenDsSkin.*;

/** Update values without replacing held buttons or resetting the controller cursor. */
final class OpenDsVitals extends LinearLayout {
    private final OpenDsSkin skin;
    private final Map<String,TextView> fields=new HashMap<>();
    private final Health health;
    private final TextView heading;

    OpenDsVitals(Context context,OpenDsSkin skin) {
        super(context);this.skin=skin;
        setOrientation(VERTICAL);
        heading=label(this,30,PAPER);
        group(new String[]{"time","level","gold"},new String[]{"Time","Level","Gold"},30);
        health=new Health(context);
        skin.font(health,22,PAPER);
        health.setGravity(Gravity.CENTER);
        LayoutParams p=new LayoutParams(-1,skin.dp(36));
        p.setMargins(skin.dp(22),skin.dp(16),skin.dp(22),skin.dp(5));
        addView(health,p);
        group(new String[]{"refresh","skip","banish"},new String[]{"Refreshes","Skips","Banishes"},25);
    }
    private TextView label(LinearLayout parent,int size,int color) {
        TextView t=new TextView(getContext());
        skin.font(t,size,color);t.setGravity(Gravity.CENTER);
        parent.addView(t,new LayoutParams(-1,-2));
        return t;
    }
    private void group(String[] keys,String[] titles,int size) {
        LinearLayout line=new LinearLayout(getContext());
        line.setBaselineAligned(false);
        line.setPadding(0,skin.dp(16),0,0);
        addView(line,new LayoutParams(-1,-2));
        for(int i=0;i<keys.length;i++) {
            LinearLayout column=new LinearLayout(getContext());column.setOrientation(VERTICAL);
            line.addView(column,new LayoutParams(0,-2,1));
            label(column,20,MUTED).setText(titles[i]);
            fields.put(keys[i],label(column,size,keys[i].equals("gold")?GOLD:PAPER));
        }
    }
    private static void update(TextView t,String value) {
        if(!value.contentEquals(t.getText()))t.setText(value);
    }
    void bind(String[] keys,String[] values) {
        Map<String,String> data=new HashMap<>();
        for(int i=0;i<keys.length;i++)data.put(keys[i],values[i]);
        String area=data.getOrDefault("map","");
        if(data.containsKey("tier"))area+="    Tier "+data.get("tier");
        heading.setVisibility(area.isEmpty()?GONE:VISIBLE);
        update(heading,area);
        for(Map.Entry<String,TextView> cell:fields.entrySet())
            update(cell.getValue(),data.getOrDefault(cell.getKey(),"–"));
        health.bind(data.get("hp"),data.get("max"));
    }
    private static final class Health extends TextView {
        private final Paint paint=new Paint();
        private float fraction;
        Health(Context context){super(context);}
        void bind(String hp,String max) {
            int current,limit;
            try {current=Integer.parseInt(hp);limit=Integer.parseInt(max);}
            catch(NumberFormatException unavailable){setVisibility(GONE);return;}
            if(limit<=0){setVisibility(GONE);return;}
            setVisibility(VISIBLE);
            fraction=Math.max(0,Math.min(1,current/(float)limit));
            update(this,"Health    "+hp+" / "+max);
        }
        @Override protected void onDraw(Canvas c) {
            float w=getWidth(),h=getHeight(),p=Math.max(1,Math.round(h/16));
            paint.setColor(INK);c.drawRect(0,0,w,h,paint);
            paint.setColor(0xff302523);c.drawRect(p,p,w-p,h-p,paint);
            float right=p+(w-2*p)*fraction;
            paint.setColor(0xff984134);c.drawRect(p,p,right,h-p,paint);
            paint.setColor(0xffd97453);c.drawRect(p,p,right,2*p,paint);
            super.onDraw(c);
        }
    }
}
