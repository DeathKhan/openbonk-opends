// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends.smoke;
import android.app.Activity;
import android.widget.EditText;
import dev.opends.*;
public class Probe extends Activity {
 OpenDsHost host;
 static { System.loadLibrary("probe"); }
 static native void frame(OpenDsHost host);
 boolean menu=true;
 protected void onCreate(android.os.Bundle b){
  super.onCreate(b);
  host=new OpenDsHost(this);
  EditText text=new EditText(this);
  text.setHint("OpenDS test field");
  text.setSingleLine();
  setContentView(text);
  host.setPlaying(true);
  text.post(new Runnable(){boolean prior;
   public void run(){
    boolean now=host.isPresenting();
    if (prior!=now){prior=now;android.util.Log.e("OpenDsProbe","map="+now);}
    if(now){
     int cmd=host.takeCommand();
     if(cmd!=0)android.util.Log.e("OpenDsProbe","command="+cmd);
     if(cmd==45) menu=false;
     host.publish(menu?"Select a stage":"","Chest    14 m","Level 3    Gold 10","Sword    1",new String[]{"Forest","Start run"},new int[]{44,45});
     if (!menu && host.wantsFrames())frame(host);
    }
    if(!isDestroyed())text.postDelayed(this,100);
   }});
 }
 protected void onResume(){super.onResume();host.resume();}
 protected void onPause(){host.pause();super.onPause();}
}
