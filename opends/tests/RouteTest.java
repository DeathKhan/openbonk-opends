package dev.opends;
import java.util.Arrays;
final class RouteTest {
    private static void check(boolean v) { if (!v) throw new AssertionError(); }
    public static void main(String[] args) {
        for (int half : new int[]{100,240,360,480,720}) {
            for(float width : new float[]{.042f,.074f,.18f}) {
                double d = Math.hypot(width*half,.063f*half)*.5*OpenDsCompass.scale(half,width*half,.063f*half);
                double orbit=OpenDsCompass.LABEL_CENTRE*half;
                check(orbit-d >= (OpenDsCompass.RIM+OpenDsCompass.STROKE/2+OpenDsCompass.GAP)*half-.001);
                check(orbit+d <= (1-OpenDsCompass.EDGE)*half+.001);
            }
        }
        // All headings, all marker sizes and the zoom range keep the
        // number inside the visible rim, exactly one marker radius away.
        for(int deg=0;deg<360;deg+=3) for(float scale:new float[]{.8f,1,1.6f})
            for(float zoom:new float[]{1,2,4}) for(float d:new float[]{0,.4f,.7f,OpenDsCompass.RIM}) {
                double angle=Math.toRadians(deg);
                float x=(float)Math.cos(angle)*d, y=(float)Math.sin(angle)*d;
                float safe=OpenDsCompass.RIM-.048f*scale-.02f, offset=.076f*Math.max(zoom*Math.min(1,scale),scale);
                double a=OpenDsCompass.badgeAngle(x,y,offset,safe);
                check(Math.hypot(x+Math.cos(a)*offset,y+Math.sin(a)*offset)<=safe+.0001f);
            }
        float half=OpenDsRoute.stepZoom(1,2,16);
        check(half>1 && half<2);
        check(Math.abs(OpenDsRoute.stepZoom(half,2,16)-OpenDsRoute.stepZoom(1,2,32))<.0001f);
        check(OpenDsRoute.stepZoom(1.001f,1,10)==1);
        OpenDsPadState pads=new OpenDsPadState();
        pads.select(3,true);pads.capture(3,100);
        check(!pads.active(4) && !pads.release(4,100));
        pads.select(4,true);pads.capture(4,100);
        pads.select(3,false);
        check(!pads.active(3) && pads.captured(3,100) && pads.release(3,100));
        check(!pads.release(3,100) && pads.captured(4,100));
        pads.clear();
        check(!pads.active(4) && !pads.captured(4,100));
        OpenDsRoute marks=new OpenDsRoute();
        check(!marks.highlightLandmarks());
        marks.filter="Chest";
        check(marks.highlightLandmarks());
        marks.filter=null;
        check(!marks.toolsLeft && marks.markerSize==1 && marks.markerScale==1);
        marks.mapLayout(true,2);
        check(marks.highlightLandmarks() && marks.markerScale==1.6f);
        marks.mapLayout(true,0);
        marks.resetView();
        check(marks.toolsLeft && marks.markerScale==.8f && marks.markerZoom(1)==.8f);
        marks.mapLayout(false,9);
        check(!marks.toolsLeft && marks.markerSize==1 && !marks.highlightLandmarks());
        int[] points={11,12,13};
        float[] positions={30,0,40,0,50,0};
        String[] names={"Chest · 25 gold","Chest · Free","Shrine · Balance"};
        check(marks.update(1,0,0,50,0,points,positions,names));
        marks.cycleFilter();
        check("Chest".equals(marks.filter) && marks.matches(marks.known.get(11))
                && marks.matches(marks.known.get(12)) && !marks.matches(marks.known.get(13)));
        marks.toggle(11);
        names[0]="Chest · 40 gold";
        check(marks.update(1,0,0,50,0,points,positions,names));
        check(marks.target().name.equals(names[0]) && marks.matches(marks.target()));
        marks.cycleFilter();
        check("Shrine".equals(marks.filter) && marks.matches(marks.known.get(13)));
        marks.cycleFilter();
        check(marks.filter==null);
        // Live costs and subtype information must not change filter membership
        // or invalidate a selected stop while its price or availability changes.
        OpenDsRoute discovered=new OpenDsRoute();
        String[] locations={"Chest · Ghost · 120 gold · Need 7 more","Microwave · 41 gold","Crypt · 3/4 keys",
                "Shrine · Magnet","Shrine · Charge","Portal · Final","Boss · Final"};
        int[] keys={31,32,33,34,35,36,37};
        float[] poiPositions={11,1,22,2,33,3,44,4,55,5,66,6,77,7};
        check(discovered.update(42,0,0,50,45,keys,poiPositions,locations));
        discovered.toggle(31);
        check(discovered.target().name.equals(locations[0]) && discovered.target().category.equals("Chest"));
        discovered.filter="Shrine";
        check(discovered.matches(discovered.known.get(34)) && discovered.matches(discovered.known.get(35)));
        check(!discovered.matches(discovered.known.get(36)));
        locations[0]="Chest · Ghost · 120 gold";
        locations[1]="Microwave · Collect";
        locations[2]="Crypt · Open";
        check(discovered.update(42,0,0,50,-67.5f,keys,poiPositions,locations));
        check(discovered.target().name.equals(locations[0]) && discovered.facing==-67.5f);
        for(int n=0;n<keys.length;n++)check(discovered.known.get(keys[n]).name.equals(locations[n]));
        int old=OpenDsCatalog.ticket(4);
        check(OpenDsCatalog.page(old)==4 && OpenDsCatalog.ticket(4)!=old);
        check(OpenDsCatalog.ticket(0)==0);
        for(int page=1;page<=10;page++) {
            int first=OpenDsCatalog.ticket(page);
            check(OpenDsCatalog.page(first)==page && OpenDsCatalog.ticket(page)!=first);
        }
        for(int page:new int[]{8,11,12})check(OpenDsCatalog.inspecting(OpenDsCatalog.page(OpenDsCatalog.ticket(page))));
        try {OpenDsCatalog.ticket(13);throw new AssertionError();}
        catch(IllegalArgumentException expected) {}
        String[] all={"weapon/1","weapon/2","tome/1","item/1"};
        java.util.Set<String> chosen=new java.util.HashSet<>(Arrays.asList("item/1","weapon/1"));
        check(OpenDsCatalog.visible(all,7,chosen).equals(Arrays.asList(0,3)));
        check(OpenDsCatalog.visible(all,4,chosen).size()==4);
        OpenDsRoute camera=new OpenDsRoute();
        check(!camera.northUp && camera.profile==0 && camera.cameraFlags()==0);
        camera.boss(true);
        check(Math.abs(camera.zoom-1f/1.55f)<.001f && camera.cameraFlags()==8);
        camera.boss(false);
        check(camera.zoom==1);
        camera.boss(true);camera.step(true);
        float manualZoom=camera.zoom;
        camera.boss(true);camera.boss(false);
        check(camera.zoom==manualZoom);
        for(int k=0;k<10;k++)camera.step(false);
        check(camera.zoom==1f/3);
        camera.setOverviewAvailable(true);camera.switchView();
        check(camera.zoom==1 && camera.cameraFlags()==0);
        camera.switchView();
        check(camera.zoom==1f/3);
        camera.defaults();
        camera.autoBossZoom=false;
        camera.boss(true);
        check(camera.zoom==1);
        camera.restoreZoom(Float.NaN);
        camera.profile=3;
        check(camera.cameraFlags()==48 && camera.zoom==1);
        check(OpenDsRoute.inWorld(-100,100,200) && !OpenDsRoute.inWorld(-101,100,200));
        check(!OpenDsRoute.inWorld(Float.NaN,100,0));
        OpenDsRoute r = new OpenDsRoute();
        int[] ids = {1,2,3,4,5,6,7};
        float[] coords = {40,0, 9,0, 20,0, 70,0, 90,0, 95,0, 120,0};
        String[] labels = {"A","B","C","D","E","F","G"};
        check(r.update(1,0,0,50,90,ids,coords,labels));
        for (int id : ids) r.toggle(id);
        check(r.stops.size()==6);
        r.shortest();
        check(r.stops.equals(Arrays.asList(2,3,1,4,5,6)));
        r.advance(); check(r.target().id==3);
        r.prioritize(4); check(r.target().id==4);
        r.toggle(4); check(r.target().id==3);
        r.switchView();check(!r.overview);
        r.setOverviewAvailable(true);r.switchView();check(r.overview);
        r.zoomTo(2);r.pan(.3f,.1f);r.setOverviewAvailable(false);
        check(!r.overview && r.zoom==1 && r.panX==0 && r.stops.size()==5);
        r.setOverviewAvailable(true);r.switchView();
        r.zoomTo(9); r.pan(4,-3); check(r.zoom==4 && r.panX==1.5f && r.panY==-1.5f);
        check(r.update(1,20,0,50,90,ids,coords,labels)); check(r.stops.contains(3) && r.zoom==4);
        check(!r.update(1,0,0,50,90,ids,new float[0],labels));
        check(!r.update(0,0,0,1,0,new int[0],new float[0],new String[0]));
        check(r.stops.contains(3) && r.zoom==4 && r.x==20 && r.radius==50);
        check(r.update(1,20,0,50,90,ids,coords,labels) && r.stops.contains(3));
        check(r.update(2,20,0,50,90,ids,coords,labels)); check(r.stops.isEmpty() && r.zoom==1 && !r.overview);
        r.autoClear=false; r.toggle(3); r.update(2,20,0,50,90,ids,coords,labels); check(r.target().id==3);
        r.cycleFilter();check(r.matches(r.known.get(1)) && !r.matches(r.known.get(2)));
        for (int i=0;i<7;i++) r.cycleFilter();
        check(r.filter==null);r.clearVisited();check(r.target()==null);
        r.toggle(4);
        int[] none=new int[0];float[] absent=new float[0];String[] empty=new String[0];
        for (int i=0;i<3;i++) r.update(2,70,0,50,90,none,absent,empty);
        check(r.target().id==4); // Manual clearing
        r.autoClear=true;
        r.update(2,70,0,50,90,none,absent,empty);
        check(r.target().id==4);
        r.update(2,70,0,50,90,ids,coords,labels); // Reappeared, reset the miss count
        r.update(2,70,0,50,90,none,absent,empty);
        check(r.target().id==4);
        r.update(2,100,0,50,90,none,absent,empty);
        r.update(2,70,0,50,90,none,absent,empty);
        check(r.target().id==4);
        r.update(2,70,0,50,90,none,absent,empty);
        check(r.target()==null);
        check(!r.pin(Float.NaN,5));
        check(r.pin(23,5));
        for (int i=0;i<3;i++) r.update(2,23,5,50,90,none,absent,empty);
        check(r.target().manual);
        int manual=r.target().id;
        r.toggle(manual);
        check(r.stops.isEmpty() && !r.known.containsKey(manual));
        check(r.pin(0,0) && !r.pin(1.99f,0) && !r.pin(0,0));
        for(int i=1;i<OpenDsRoute.LIMIT;i++)check(r.pin(2*i,0));
        check(!r.pin(99,99));
        r.clearStops();check(r.known.isEmpty() && r.stops.isEmpty());
        check(r.pin(1,2));
        r.update(3,0,0,50,90,none,absent,empty);check(r.known.isEmpty() && r.stops.isEmpty());
        System.out.println("PASS: route ordering, visit, zoom, area and target changes");
    }
}
