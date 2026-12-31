// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.text.DateFormat;
import java.util.Date;

/** Local, game-process-only snapshots. Never open or modify the actual save files. */
final class OpenDsHistory {
    private final SharedPreferences preferences;
    private JSONArray runs;
    // A saved run can be browsed later, but only a run observed in this session
    // can supply the game-over screen. Rows shift only when a new run starts.
    static final class Session {
        private int active=-1, result=-1;
        int active() { return active; }
        void start(int index) { active=index; result=-1; }
        void finish() { result=active; active=-1; }
        int resultFor(String scene) {
            if ("Run ended".equals(scene)) return result;
            // A prompt or the death-camera transition may temporarily cover the report.
            if (!"Confirm".equals(scene) && !"Loading…".equals(scene)) result=-1;
            return -1;
        }
    }
    private final Session session=new Session();
    private long sampled;
    private JSONObject latest;
    private String last = "";
    OpenDsHistory(Context context) {
        this(context.getSharedPreferences("opends-runs", Context.MODE_PRIVATE));
    }
    OpenDsHistory(SharedPreferences preferences) {
        this.preferences=preferences;
        try { runs = new JSONArray(preferences.getString("runs", "[]")); }
        catch (JSONException bad) { runs = new JSONArray(); }
    }
    static final int MAX_RUNS=20, MAX_FAVORITES=8, MAX_EVENTS=420;
    static int eviction(boolean[] favorites) {
        for(int i=0;i<favorites.length;i++)if(!favorites[i])return i;
        return -1;
    }
    private boolean receivingJournal;
    private void begin(String id)throws JSONException {
        while(runs.length()>=MAX_RUNS) {
            boolean[] pinned=new boolean[runs.length()];
            for(int i=0;i<pinned.length;i++)pinned[i]=favorite(i);
            int oldest=eviction(pinned);
            runs.remove(oldest<0?0:oldest);
        }
        runs.put(new JSONObject().put("start",System.currentTimeMillis()).put("id",id)
                .put("timeline",new JSONArray()).put("events",new JSONArray()));
        session.start(runs.length()-1);
        last="";sampled=0;latest=null;
    }
    private void persist(){preferences.edit().putString("runs",runs.toString()).apply();}
    boolean favorite(int i){JSONObject r=runs.optJSONObject(i);return r!=null && r.optBoolean("favorite");}
    int favorites(){int n=0;for(int i=0;i<count();i++)if(favorite(i))n++;return n;}
    void toggleFavorite(int index){
        JSONObject r=runs.optJSONObject(index);
        if(r==null || (!favorite(index) && favorites()>=MAX_FAVORITES))return;
        try{r.put("favorite",!favorite(index));persist();}catch(JSONException ignored){}
    }
    static boolean eligible(String outcome) {
        return "Victory".equals(outcome) || "Defeat".equals(outcome) || "Run ended".equals(outcome);
    }
    private static String category(JSONObject r) {
        return r.optString("hero")+" · "+r.optString("map")+" T"+r.optString("tier");
    }
    private void record(JSONObject r)throws JSONException {
        if(!eligible(r.optString("outcome")) || !r.has("hero"))return;
        saveBests("best/"+category(r),r);
        saveBests("hero/"+r.optString("hero"),r);
        saveBests("stage/"+stage(r),r);
    }
    private static String stage(JSONObject r){return r.optString("map")+" T"+r.optString("tier");}
    private void saveBests(String key,JSONObject r)throws JSONException {
        JSONObject best=new JSONObject(preferences.getString(key,"{}"));
        for(String metric:new String[]{"kills","damage","peak","bosses","time"})
            best.put(metric,Math.max(best.optDouble(metric,0),r.optDouble(metric,0)));
        best.put("runs",best.optInt("runs")+1);
        if("Victory".equals(r.optString("outcome")))best.put("wins",best.optInt("wins")+1);
        preferences.edit().putString(key,best.toString()).apply();
    }
    String best(int index) {
        JSONObject r=runs.optJSONObject(index);
        if(r==null || !r.has("hero"))return "";
        try {
            JSONObject b=new JSONObject(preferences.getString("best/"+category(r),"{}"));
            if(!b.has("runs"))return "No completed runs yet";
            JSONObject hero=new JSONObject(preferences.getString("hero/"+r.optString("hero"),"{}"));
            JSONObject stage=new JSONObject(preferences.getString("stage/"+stage(r),"{}"));
            return b.optInt("runs")+" runs    "+b.optInt("wins")+" wins\nBest kills    "+b.optLong("kills")+
                "\nMost bosses    "+b.optLong("bosses")+"\nMost damage    "+b.optLong("damage")+
                "\nBiggest hit    "+b.optString("peak")+"\nLongest run    "+clock(b.optLong("time"))+
                "\n\n"+r.optString("hero")+" across stages    "+hero.optLong("kills")+" best kills"+
                "\n"+stage(r)+" across heroes    "+stage.optLong("kills")+" best kills";
        }catch(JSONException bad){return "";}
    }
    private static String clock(long seconds) {return seconds/60+"m "+seconds%60+"s";}
    // Called before the matching endRun action, including while a decision covers the map.
    void journal(int area,String[] f) {
        if(f==null || (f.length!=2 && f.length<13) || f[0].isEmpty())return;
        receivingJournal=true;
        try {
            JSONObject r=runs.optJSONObject(session.active());
            if(f.length==2) {
                if(r!=null && f[0].equals(r.optString("id")))r.put("outcome",f[1]);
                return;
            }
            if(r!=null && !f[0].equals(r.optString("id"))) {
                r.put("outcome","restart".equals(f[12])?"Restarted":"Interrupted");
                finish();r=null;
            }
            if(r==null) {begin(f[0]);r=runs.getJSONObject(session.active());}
            r.put("hero",f[1]).put("map",f[2]).put("tier",f[3]).put("time",f[4])
                .put("kills",f[5]).put("bosses",f[6]).put("damage",f[7]).put("peak",f[8]);
            if(!f[11].isEmpty())r.put("outcome",f[11]);
            JSONArray events=r.getJSONArray("events");
            for(int i=13;i<f.length;i++)events.put(f[i]);
            while(events.length()>MAX_EVENTS)events.remove(0);
            snapshot(area,f[9],f[10],Long.parseLong(f[4]),f.length>13);
        }catch(JSONException|NumberFormatException ignored){}
    }
    private void snapshot(int area,String summary,String gear,long elapsed,boolean changed)throws JSONException {
        long now=System.currentTimeMillis();
        JSONObject current=runs.getJSONObject(session.active());
        latest=new JSONObject().put("at",elapsed).put("run",summary).put("gear",gear);
        if(!changed && now-sampled<15000 && area==current.optInt("area") && gear.equals(last))return;
        sampled=now;last=gear;
        JSONArray line=current.getJSONArray("timeline");
        line.put(latest);
        while(line.length()>60)line.remove(0);
        current.put("area",area);
        persist();
    }
    void capture(int area, String summary, String gear) {
        if(receivingJournal || summary.isEmpty())return;
        try {
            if(session.active()<0)begin("");
            snapshot(area,summary,gear,(System.currentTimeMillis()-runs.getJSONObject(session.active()).getLong("start"))/1000,false);
        } catch(JSONException ignored){ session.start(-1); latest=null; }
    }
    void finish() {
        JSONObject current=runs.optJSONObject(session.active());
        session.finish();
        if (current==null) return;
        try {
            JSONArray line=current.getJSONArray("timeline");
            if (latest!=null && line.optJSONObject(line.length()-1)!=latest) line.put(latest);
            while (line.length()>60) line.remove(0);
            current.put("end",System.currentTimeMillis());
            record(current);
            preferences.edit().putString("runs",runs.toString()).apply();
        } catch (JSONException ignored) { session.start(-1); }
        finally { latest=null; }
    }
    int resultFor(String scene) { return session.resultFor(scene); }
    int count() { return runs.length(); }

    /** Only completed runs on this stage and tier. Ignore partial records and older formats. */
    String recent(String stage,String tier) {
        String prefix=stage+"    "+tier+"\n";
        int matches=0;
        String last="";
        for(int i=runs.length()-1;i>=0;i--) {
            JSONObject record=runs.optJSONObject(i);
            if(record==null || !record.has("end") || (record.has("hero") && !eligible(record.optString("outcome"))))continue;
            JSONArray line=record.optJSONArray("timeline");
            if(line==null || line.length()==0)continue;
            JSONObject finish=line.optJSONObject(line.length()-1);
            if(finish==null)continue;
            String summary=finish.optString("run");
            if(!summary.startsWith(prefix))continue;
            if(matches++==0) {
                int stop=summary.indexOf('\n',prefix.length());
                last=summary.substring(prefix.length(),stop<0?summary.length():stop);
            }
        }
        if(matches==0)return "No completed runs on this tier yet";
        return matches+(matches==1?" recent run":" recent runs")+" on this tier\nLast run    "+last;
    }
    // Keep IDs in snapshots so Save build can still resolve the original gear.
    private static String readable(String line) {
        int end=line.indexOf("    ");
        if(end>0 && (line.startsWith("    Lv ",end) || line.startsWith("    ×",end))) {
            String id=line.substring(0,end);
            String name=OpenDsBuilds.display(id);
            if(OpenDsBuilds.IDS.contains("tome/"+id))
                name=("Regeneration".equals(id)?"Regen":name)+" Tome";
            return name+line.substring(end);
        }
        if(line.equals("Encountered MinibossGolem"))return "Encountered Stone Golem";
        if(line.startsWith("Encountered Miniboss"))
            return "Encountered "+OpenDsBuilds.display(line.substring("Encountered Miniboss".length()));
        return line;
    }
    String[] heroRecord(String name) {
        try {
            JSONObject b=new JSONObject(preferences.getString("hero/"+name,"{}"));
            if(!b.has("runs"))return null;
            return new String[]{String.valueOf(b.optLong("wins")),String.valueOf(b.optLong("kills")),clock(b.optLong("time"))};
        } catch(JSONException badRecord) { return null; }
    }
    String[] results(int index) {
        JSONObject r=runs.optJSONObject(index);
        if(r==null || !r.has("hero"))return null;
        return new String[]{r.optString("outcome","Run ended"),category(r),clock(r.optLong("time")),
            r.optString("kills"),r.optString("bosses"),r.optString("damage"),r.optString("peak")};
    }
    String label(int index) {
        JSONObject r=runs.optJSONObject(index);
        if (r==null) return "";
        if(r.has("hero"))return category(r)+"   "+r.optString("kills")+(r.optInt("kills")==1?" kill   ":" kills   ")+
            (index==session.active()?"In progress":r.optString("outcome","Interrupted"));
        return DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(r.optLong("start"))) +
                (index == session.active() ? "   In progress" : r.has("end") ? "" : "   Interrupted");
    }
    String describe(int index, boolean timeline) {
        JSONObject r = runs.optJSONObject(index);
        if (r==null) return "";
        JSONArray snapshots=r.optJSONArray("timeline");
        if (snapshots==null || snapshots.length()==0) return "";
        StringBuilder text = new StringBuilder();
        JSONArray events=r.optJSONArray("events");
        if(timeline && events!=null && events.length()>0) {
            for(int i=events.length()-1;i>=0;i--){
                String[] event=events.optString(i).split("\t",2);
                if(event.length==2)try{text.append(clock(Long.parseLong(event[0]))).append("    ").append(readable(event[1])).append('\n');}
                catch(NumberFormatException ignored){}
            }
            return text.toString().trim();
        }
        if(!timeline && r.has("damage"))text.append(r.optString("damage")).append(" damage    ")
            .append(r.optString("peak")).append(" biggest hit    ").append(r.optString("bosses")).append(" bosses\n");
        for(int i=timeline ? 0 : snapshots.length()-1; i<snapshots.length(); i++) {
            JSONObject s=snapshots.optJSONObject(i);
            if (s==null) continue;
            long elapsed=s.optLong("at");
            text.append(elapsed/60).append("m ").append(elapsed%60).append("s\n").append(s.optString("run"))
                    .append("\n");
            for(String line:s.optString("gear").split("\n"))text.append(readable(line)).append('\n');
            text.append('\n');
        }
        return text.toString().trim();
    }
    OpenDsBuilds.Plan build(int index) {
        OpenDsBuilds.Plan plan=OpenDsBuilds.fromRun(gear(index),"Run "+(index+1));
        JSONObject run=runs.optJSONObject(index);
        String hero=run==null?"":run.optString("hero");
        if(java.util.Arrays.asList(OpenDsBuilds.HEROES).contains(hero))plan.hero=hero;
        return plan;
    }
    String gear(int index) {
        JSONObject r=runs.optJSONObject(index);
        JSONArray line=r==null?null:r.optJSONArray("timeline");
        JSONObject snapshot=line==null?null:line.optJSONObject(line.length()-1);
        return snapshot==null?"":snapshot.optString("gear");
    }
    void pin(int index) { preferences.edit().putString("pin",label(index)+"\n"+describe(index,false)).apply(); }
    String pinned() { return preferences.getString("pin",""); }
}
