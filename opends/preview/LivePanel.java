// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

import android.graphics.Bitmap;
import android.net.LocalServerSocket;
import android.net.LocalSocket;
import android.util.Log;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/** Private emulator-only endpoint. adb forward exposes this abstract socket on loopback. */
final class LivePanel implements AutoCloseable {
    final OpenDsPresentation display;
    final OpenDsPages pages;
    final OpenDsRoute route;
    volatile boolean closed;
    volatile LocalServerSocket listener;
    volatile LocalSocket client;
    String scene="";
    int tap,area,previousAck,commandsSent;
    int firstOffer, cardsAtPublish, iconsAtPublish, shrineEffects, shrineLive, shrineReady;
    boolean wideAvailable;
    final OpenDsHistory history;
    LivePanel(OpenDsPresentation d,OpenDsRoute r,OpenDsHistory h) {
        display=d;pages=d.pages;route=r;history=h;
        new Thread(this::serve,"OpenDS live").start();
    }
    void send(int token) {
        if(tap==0){tap=token;commandsSent++;Log.i("OpenDsLive","Command "+tap);}
    }
    public void close(){
        closed=true;
        try{if(client!=null)client.close();}catch(IOException ignored){}
        try{if(listener!=null)listener.close();}catch(IOException ignored){}
    }
    private void serve(){
        try(LocalServerSocket server=new LocalServerSocket("opends.studio")){
            listener=server;
            while(!closed)try(LocalSocket peer=server.accept()){
                if(peer.getPeerCredentials().getUid()!=2000 && peer.getPeerCredentials().getUid()!=0)continue;
                client=peer;
                peer.setSoTimeout(3000);
                Log.i("OpenDsLive","Player connected");
                exchange(new DataInputStream(new BufferedInputStream(peer.getInputStream())),peer.getOutputStream());
            }catch(Exception e){
                if(!closed)Log.w("OpenDsLive","Player disconnected: "+e);
                pages.post(()->{tap=0;display.resetMapFrame();pages.update("Waiting for game","","","",new String[0],new int[0],new int[0]);});
            }
        }catch(IOException e){if(!closed)Log.e("OpenDsLive","Cannot bind preview",e);}
    }
    private void exchange(DataInputStream in,OutputStream out)throws Exception{
        while(!closed){
            ArrayList<Runnable> work=new ArrayList<>();
            int remaining=32<<20;
            for(int size;(size=Integer.reverseBytes(in.readInt()))!=0;){
                if(size<0 || size>remaining || work.size()>130)throw new IOException("Oversize batch");
                remaining-=size;
                byte[] buf=new byte[size];in.readFully(buf);
                work.add(decode(ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN)));
            }
            FutureTask<byte[]> task=new FutureTask<>(()->{
                if(closed)throw new IOException("Activity detached");
                for(Runnable action:work)action.run();
                boolean visible=pages.isShown() && pages.hasWindowFocus();
                int map=(display.mapVisible?1:0)|(route.overview?2:0)|(display.hasCurrentFrame()?4:0)|route.cameraFlags();
                String key=visible?pages.nextIcon():null;
                byte[] icon=key==null?new byte[0]:key.getBytes(StandardCharsets.UTF_8);
                ByteBuffer reply=ByteBuffer.allocate(36+icon.length).order(ByteOrder.LITTLE_ENDIAN);
                reply.putInt(0x53444f31).putInt(visible?1:0).putInt(pages.drawnSetup).putInt(pages.drawnOffer)
                    .putInt(pages.ticket).putInt(map).putInt(display.mapVisible?OpenDsCombat.layers(route.radarMode,route.bossBars || route.autoBossZoom):0)
                    .putInt(tap).putInt(icon.length).put(icon);
                if(previousAck!=pages.drawnSetup)Log.i("OpenDsLive","Setup drawn "+(previousAck=pages.drawnSetup));
                tap=0;
                return reply.array();
            });
            pages.post(task);
            out.write(task.get(2,TimeUnit.SECONDS));
        }
    }
    private static int length(ByteBuffer b){int n=b.getInt();if(n<0 || n>b.remaining())throw new IllegalArgumentException();return n;}
    private static byte[] bytes(ByteBuffer b){byte[] a=new byte[length(b)];b.get(a);return a;}
    private static String text(ByteBuffer b){return new String(bytes(b),StandardCharsets.UTF_8);}
    private static String[] strings(ByteBuffer b){String[] a=new String[length(b)];for(int i=0;i<a.length;i++)a[i]=text(b);return a;}
    private static int[] ints(ByteBuffer b){int[] a=new int[length(b)];for(int i=0;i<a.length;i++)a[i]=b.getInt();return a;}
    private static float[] floats(ByteBuffer b){float[] a=new float[length(b)];for(int i=0;i<a.length;i++)a[i]=b.getFloat();return a;}
    private Runnable decode(ByteBuffer b) throws IOException {
        String method=text(b);
        switch(method){
            case "submitFrame":{
                int w=b.getInt(),h=b.getInt();
                float yaw=b.getFloat(),x=b.getFloat(),z=b.getFloat(),radius=b.getFloat(),facing=b.getFloat(),px=b.getFloat(),pz=b.getFloat();
                boolean wide=b.get()!=0;
                float coverage=b.remaining()==w*h*4+4?b.getFloat():1;
                if(w<=0||h<=0||w>4096||h>4096||w*h*4!=b.remaining())throw new IOException("Frame size");
                int[] pixels=new int[w*h];
                for(int y=h-1;y>=0;y--)for(int i=0;i<w;i++){
                    int rgba=b.getInt();
                    pixels[y*w+i]=0xff000000|((rgba&255)<<16)|(rgba&0xff00)|((rgba>>16)&255);
                }
                Bitmap frame=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
                return ()->display.showFrame(frame,yaw,x,z,radius,facing,px,pz,wide,coverage);
            }
            case "publish":case "publishChoices":{
                String title=text(b),nearby=text(b),run=text(b),gear=text(b);
                String[] labels=strings(b);int[] ids=ints(b),kinds=b.hasRemaining()?ints(b):new int[ids.length];
                int[] colors=b.hasRemaining()?ints(b):null;
                String[] info=b.hasRemaining()?strings(b):null;
                return ()->{
                    if(!title.equals(scene))Log.i("OpenDsLive","Scene "+(scene=title));
                    if(title.isEmpty())history.capture(area,run,gear);
                    // Record before update can bind a fallback or request missing art.
                    int revision=ids.length==0?0:ids[0];
                    if(revision!=firstOffer){
                        firstOffer=revision;
                        cardsAtPublish=iconsAtPublish=0;
                        shrineEffects=shrineLive=shrineReady=0;
                        for(int i=0;i<Math.min(kinds.length,ids.length);i++){
                            if(info!=null && i<info.length && OpenDsOffers.shrine(info[i])) {
                                for(String line:info[i].split("\n")) {
                                    String[] fields=line.split("\t",3);
                                    if(fields.length!=3 || fields[1].isEmpty())continue;
                                    shrineEffects++;
                                    if(fields[1].startsWith("shrine/")) {
                                        shrineLive++;
                                        if(display.icons.live(fields[1])!=null)shrineReady++;
                                    }
                                }
                            }
                            if(!OpenDsOffers.card(kinds[i]) && kinds[i]!=OpenDsOffers.CHEST_TAKE &&
                                kinds[i]!=OpenDsOffers.SETUP_DETAILS_WITH_ART)continue;
                            cardsAtPublish++;
                            if(display.icons.live("choice/"+ids[i])!=null)iconsAtPublish++;
                        }
                    }
                    pages.update(title,nearby,run,gear,labels,ids,kinds,colors,info);
                };
            }
            case "details":return ()->pages.details(b.getInt(),strings(b),strings(b));
            case "publishIcon":return ()->pages.iconReady(text(b),ints(b));
            case "resetMapFrame":return display::resetMapFrame;
            case "overview":return ()->{boolean wide=b.get()!=0;if(wide!=wideAvailable){route.setOverviewAvailable(wideAvailable=wide);pages.mapSourceChanged();}};
            case "exploration":return ()->{b.getInt();display.exploration(b.getFloat(),bytes(b));};
            case "landmarks":return ()->{if(route.update(area=b.getInt(),b.getFloat(),b.getFloat(),b.getFloat(),b.getFloat(),ints(b),floats(b),strings(b)))pages.landmarksChanged();};
            case "combat":return ()->display.combat(floats(b),strings(b),ints(b));
            case "journal":return ()->history.journal(area,strings(b));
            case "endRun":return ()->{history.finish();route.clearStops();route.resetView();display.clearCombat();display.resetMapFrame();};
            case "setPlaying":return ()->{
                if(b.get()==0) {
                    tap=0;display.resetMapFrame();
                    pages.update(scene="Loading…","","","",new String[0],new int[0],new int[0]);
                }
            };
            case "setMenuOpen":return ()->{};
            default:throw new IOException("Unknown message "+method);
        }
    }
}
