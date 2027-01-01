// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** UI-thread model. Coordinates are world metres. Unity supplies explored targets. Long presses add manual stops. */
final class OpenDsRoute {
    static final int LIMIT = 6;
    static final class Place {
        final int id;
        final String name, category;
        final float x, z;
        final boolean manual;
        int nearbyMisses;
        Place(int id, String name, float x, float z) { this(id,name,x,z,false); }
        Place(int id, String name, float x, float z, boolean manual) {
            int detail=name.indexOf(" · ");
            category=detail>0 ? name.substring(0,detail) : name;
            this.id=id; this.name=name; this.x=x; this.z=z; this.manual=manual;
        }
        double distance(float px, float pz) { return Math.hypot(x - px, z - pz); }
    }
    final List<Integer> stops = new ArrayList<>();
    final Map<Integer, Place> known = new LinkedHashMap<>();
    private int area, nextPin=Integer.MIN_VALUE;
    float x, z, radius, facing;
    boolean autoClear = true;
    volatile int radarMode=OpenDsCombat.DOTS;
    volatile boolean bossBars=true;
    String filter;
    boolean matches(Place place) { return filter == null || filter.equals(place.category); }
    void cycleFilter() {
        java.util.Set<String> categories = new java.util.TreeSet<>();
        for (Place p : known.values()) if (!p.manual) categories.add(p.category);
        for (String category : categories) {
            if (filter == null || category.compareTo(filter)>0) { filter=category; return; }
        }
        filter=null;
    }
    void clearVisited() {
        stops.removeIf(id -> known.get(id).distance(x, z) <= 2.0);
        known.values().removeIf(p -> p.manual && !stops.contains(p.id));
    }
    void clearStops() {
        stops.clear();
        known.values().removeIf(p -> p.manual);
        if ("Waypoint".equals(filter)) filter=null;
    }
    volatile int profile;
    volatile boolean autoBossZoom=true;
    boolean northUp = true, boss, manualZoom;
    Runnable onPreference;
    volatile float zoom=1;
    float preferredZoom=1,panX,panY,markerScale=1;
    private static final float[] STEPS={1f/3,1f/2.14f,1f/1.55f,1f/1.2f,1,1f/.74f,1f/.60f,1f/.48f,3,4};
    void savePreferences(){if(onPreference!=null)onPreference.run();}
    void restoreZoom(float value){
        preferredZoom=Float.isFinite(value)?Math.max(STEPS[0],Math.min(4,value)):1;
        applyZoom();
    }
    private static float stepped(float value,boolean closer) {
        if(closer) {
            for(float z:STEPS)if(z>value+.001f)return z;
            return 4;
        }
        for(int i=STEPS.length-1;i>=0;i--)if(STEPS[i]<value-.001f)return STEPS[i];
        return STEPS[0];
    }
    void step(boolean closer){
        zoomTo(stepped(zoom,closer));
        if(!overview)savePreferences();
    }
    void boss(boolean present) {
        if(boss==present)return;
        boss=present;manualZoom=false;applyZoom();
    }
    void applyZoom(){
        if(overview)return;
        zoom=boss && autoBossZoom && !manualZoom ? stepped(stepped(preferredZoom,false),false):preferredZoom;
        pan(0,0);
    }
    float minimumZoom(){return overview?1:STEPS[0];}
    int cameraFlags(){return (!overview && zoom<.999f?8:0)|(profile<<4);}
    void recenter(){panX=panY=0;}
    void defaults(){preferredZoom=1;resetView();savePreferences();}
    boolean toolsLeft;
    int markerSize=1;
    void mapLayout(boolean left, int size) {
        toolsLeft=left;
        markerSize=size>=0 && size<=2 ? size : 1;
        markerScale=markerSize==0 ? .8f : markerSize==2 ? 1.6f : 1;
    }
    float markerZoom(float zoom) { return zoom*Math.min(1,markerScale); }
    boolean highlightLandmarks() { return filter!=null || markerScale!=1; }
    int page;
    boolean hasOverview;
    volatile boolean overview;
    void setOverviewAvailable(boolean value) {
        hasOverview=value;
        if (!value && overview) resetView();
    }
    void switchView() {
        boolean wide=hasOverview && !overview;
        resetView();
        overview=wide;
        if(wide)zoom=1;
    }
    boolean update(int nextArea, float px, float pz, float extent, float direction,
                   int[] ids, float[] coordinates, String[] names) {
        // Unity sends a zero instance ID while FullMap is unavailable. Only a
        // valid replacement map (or endRun) can invalidate an existing route.
        if (nextArea == 0) return false;
        if (ids.length > 256 || ids.length != names.length || coordinates.length != ids.length * 2 ||
                !Float.isFinite(px) || !Float.isFinite(pz) || !Float.isFinite(extent) ||
                extent <= 0 || !Float.isFinite(direction)) return false;
        Map<Integer,Place> found = new LinkedHashMap<>();
        for (int i = 0; i < ids.length; ++i) {
            float a = coordinates[2*i], b = coordinates[2*i+1];
            if (names[i] == null || !Float.isFinite(a) || !Float.isFinite(b) ||
                    found.put(ids[i], new Place(ids[i], names[i], a, b)) != null) return false;
        }
        if (nextArea != area) {
            area = nextArea;
            stops.clear(); filter=null;
            resetView();
        }
        x = px; z = pz; radius = extent; facing = direction;
        // Unity can temporarily omit an interactable when a survey is truncated.
        // Keep distant pins. Retire a discovered stop only after two nearby misses.
        for (int id:stops) {
            if (found.containsKey(id)) continue;
            Place previous=known.get(id);
            if (previous==null) continue;
            if (previous.manual || !autoClear || previous.distance(px,pz)>16) previous.nearbyMisses=0;
            else previous.nearbyMisses++;
            if (previous.nearbyMisses<2) found.put(id,previous);
        }
        stops.retainAll(found.keySet());
        known.clear();
        known.putAll(found);
        return true;
    }
    void resetView() { overview=false;recenter();manualZoom=false;applyZoom(); }
    // Time based easing keeps different Android refresh rates in step. A direct
    // pinch stays attached to the fingers, only discrete zoom steps are smoothed.
    static float stepZoom(float from, float target, float millis) {
        if (Math.abs(target-from)<.003f) return target;
        return (float)(target + (from-target)*Math.exp(-Math.max(0,millis)/60f));
    }
    void zoomTo(float value) {
        if(!Float.isFinite(value))return;
        zoom = Math.max(minimumZoom(), Math.min(4, value));
        if(!overview){preferredZoom=zoom;manualZoom=boss;}
        pan(0, 0);
    }
    void pan(float dx, float dy) {
        float max = Math.max(0,(zoom - 1) / 2);
        panX = Math.max(-max, Math.min(max, panX + dx));
        panY = Math.max(-max, Math.min(max, panY + dy));
    }
    static boolean inWorld(float x,float z,float world){
        return Float.isFinite(x) && Float.isFinite(z) && (world<=0 || Math.max(Math.abs(x),Math.abs(z))<=world*.5f);
    }
    boolean pin(float wx,float wz) {
        if (stops.size()>=LIMIT || !Float.isFinite(wx) || !Float.isFinite(wz)) return false;
        for (int id : stops) if (known.get(id).distance(wx,wz)<2) return false;
        while (known.containsKey(nextPin)) nextPin++;
        Place p=new Place(nextPin++,"Waypoint",wx,wz,true);
        known.put(p.id,p);
        stops.add(p.id);
        return true;
    }
    void toggle(int id) {
        Place place=known.get(id);
        if (place!=null && place.manual) {
            stops.remove(Integer.valueOf(id)); known.remove(id); return;
        }
        if (!stops.remove(Integer.valueOf(id)) && stops.size() < LIMIT && known.containsKey(id)) stops.add(id);
    }
    void advance() { if (!stops.isEmpty()) stops.add(stops.remove(0)); }
    void prioritize(int id) { if (stops.remove(Integer.valueOf(id))) stops.add(0, id); }
    Place target() { return stops.isEmpty() ? null : known.get(stops.get(0)); }
    void shortest() {
        if (stops.size() < 2) return;
        List<Integer> best = new ArrayList<>();
        search(x, z, new ArrayList<>(), best, 0, Double.POSITIVE_INFINITY);
        stops.clear(); stops.addAll(best);
    }
    // At most 6! open paths. No approximation or return to the starting point.
    private double search(float px, float pz, List<Integer> path, List<Integer> best, double cost, double bound) {
        if (cost >= bound) return bound;
        if (path.size() == stops.size()) {
            best.clear(); best.addAll(path);
            return cost;
        }
        for (int id : stops) {
            if (path.contains(id)) continue;
            Place p = known.get(id);
            path.add(id);
            bound = search(p.x, p.z, path, best, cost + p.distance(px, pz), bound);
            path.remove(path.size() - 1);
        }
        return bound;
    }
}
