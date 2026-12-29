#!/usr/bin/env python3
"""Exercise the real game activity with JVM Android/Unity fakes (no device required).

Set OPENBONK_JAVAC and OPENBONK_JAVA if javac/java are not on PATH.
This verifies event routing/state/lifecycle, not Android platform behavior.
"""
import os
from pathlib import Path
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[2]
STUBS = {
'android/content/pm/PackageManager.java': '''package android.content.pm;
public class PackageManager { public static final String FEATURE_VULKAN_HARDWARE_VERSION="vulkan"; public boolean hasSystemFeature(String s){return false;} }''',
'android/os/Build.java': '''package android.os; public class Build { public static String MANUFACTURER="test", DEVICE="test"; public static class VERSION { public static int SDK_INT=35; } }''',
'android/os/Bundle.java': 'package android.os; public class Bundle {}',
'android/util/Log.java': 'package android.util; public class Log { public static int i(String a,String b){return 0;} }',
'android/view/accessibility/AccessibilityEvent.java': 'package android.view.accessibility; public class AccessibilityEvent { public static final int TYPE_WINDOW_CONTENT_CHANGED=1; }',
'android/view/accessibility/AccessibilityNodeProvider.java': 'package android.view.accessibility; public class AccessibilityNodeProvider {}',
'android/view/InputDevice.java': '''package android.view; import java.util.*;
public class InputDevice { public static final int SOURCE_KEYBOARD=0x101, SOURCE_JOYSTICK=0x1000010, SOURCE_GAMEPAD=0x401, SOURCE_DPAD=0x201, SOURCE_CLASS_JOYSTICK=0x10;
 public static final Map<Integer,InputDevice> connected=new TreeMap<>();
 public static int[] getDeviceIds(){int[] ids=new int[connected.size()];int i=0;for(int id:connected.keySet())ids[i++]=id;return ids;}
 public static InputDevice getDevice(int id){return connected.get(id);}
 public final List<MotionRange> ranges=new ArrayList<>(); public boolean buttonC;
 // Android gives X, Y, Z, RX, RY, RZ and the hat -1 to 1 and every other axis 0 to 1, whatever they are attached to.
 public InputDevice axis(int axis,float flat){ranges.add(new MotionRange(axis,SOURCE_JOYSTICK,flat));return this;}
 public InputDevice axes(int... axes){for(int axis:axes)axis(axis,0);return this;}
 public List<MotionRange> getMotionRanges(){return ranges;}
 public boolean[] hasKeys(int... keys){return new boolean[]{buttonC && keys[0]==KeyEvent.KEYCODE_BUTTON_C};}
 public static class MotionRange {final int axis,source;final float flat;public MotionRange(int a,int s,float f){axis=a;source=s;flat=f;}
  public int getAxis(){return axis;}public int getSource(){return source;}public float getFlat(){return flat;}}
}''',
'android/view/ViewGroup.java': 'package android.view; public class ViewGroup { public static class LayoutParams { public LayoutParams(int w,int h){} } }',
'android/view/View.java': '''package android.view;
import android.view.accessibility.AccessibilityNodeProvider; import com.unity3d.player.UnityPlayerGameActivity;
public class View {
 public static final int IMPORTANT_FOR_ACCESSIBILITY_NO=2; public static View focused;
 public int requests,releases; public boolean captured,focusable,attached,draws=true;
 public View(UnityPlayerGameActivity a){}
 public void setFocusable(boolean value){} public void setFocusableInTouchMode(boolean value){focusable=value;}
 public void setDefaultFocusHighlightEnabled(boolean value){} public void setImportantForAccessibility(int mode){} public void setWillNotDraw(boolean value){draws=!value;}
 public boolean requestFocus(){if(focusable&&attached)focused=this;return hasFocus();} public boolean hasFocus(){return focused==this;}
 // Only editable views can feed physical keys to the active keyboard app.
 public boolean editable(){return false;}
 public boolean dispatchCapturedPointerEvent(MotionEvent event){return hasFocus()&&captured&&onCapturedPointerEvent(event);}
 public void requestPointerCapture(){requests++;captured=true;onPointerCaptureChange(true);}
 public void releasePointerCapture(){releases++;captured=false;onPointerCaptureChange(false);}
 public void onPointerCaptureChange(boolean b){} public boolean onCapturedPointerEvent(MotionEvent e){return false;}
 public AccessibilityNodeProvider getAccessibilityNodeProvider(){return null;}
 public boolean dispatchHoverEvent(MotionEvent e){return false;}
 public void sendAccessibilityEvent(int e){}
}''',
'android/view/KeyEvent.java': '''package android.view;
public class KeyEvent {
 public static final int KEYCODE_DPAD_UP=19, KEYCODE_DPAD_DOWN=20, KEYCODE_DPAD_LEFT=21, KEYCODE_DPAD_RIGHT=22, ACTION_DOWN=0, ACTION_UP=1;
 public static final int KEYCODE_BUTTON_A=96, KEYCODE_BUTTON_B=97, KEYCODE_BUTTON_X=99, KEYCODE_BUTTON_Y=100, KEYCODE_BUTTON_L1=102, KEYCODE_BUTTON_R1=103, KEYCODE_BUTTON_L2=104, KEYCODE_BUTTON_R2=105, KEYCODE_BUTTON_THUMBL=106, KEYCODE_BUTTON_THUMBR=107, KEYCODE_BUTTON_C=98;
 public static final int FLAG_SOFT_KEYBOARD=2;
 public int source=InputDevice.SOURCE_DPAD, code, action, repeat, id=1, flags; public boolean system;
 public int getFlags(){return flags;} public boolean isSystem(){return system;}
 public boolean isFromSource(int s){return (source&s)==s;}
 public int getRepeatCount(){return repeat;} public int getKeyCode(){return code;} public int getAction(){return action;} public int getDeviceId(){return id;}
}''',
'android/view/MotionEvent.java': '''package android.view;
public class MotionEvent {
 public static final int ACTION_MOVE=2, AXIS_X=0, AXIS_Y=1, AXIS_Z=11, AXIS_RX=12, AXIS_RY=13, AXIS_RZ=14, AXIS_HAT_X=15, AXIS_HAT_Y=16, AXIS_LTRIGGER=17, AXIS_RTRIGGER=18, AXIS_THROTTLE=19, AXIS_RUDDER=20, AXIS_WHEEL=21, AXIS_GAS=22, AXIS_BRAKE=23, AXIS_GENERIC_1=32, BUTTON_SECONDARY=2;
 public int source=InputDevice.SOURCE_JOYSTICK, action=ACTION_MOVE, id=1, buttons;
 public InputDevice device=new InputDevice().axes(0,1,11,14,15,16); public InputDevice getDevice(){return device;}
 public float[] axes=new float[48]; public float x,y; public float[][] history=new float[0][];
 public boolean isFromSource(int s){return (source&s)==s;}
 public int getActionMasked(){return action;} public int getDeviceId(){return id;}
 public float getAxisValue(int a){return axes[a];} public float getX(){return x;} public float getY(){return y;}
 public int getHistorySize(){return history.length;} public float getHistoricalX(int i){return history[i][0];} public float getHistoricalY(int i){return history[i][1];}
 public int getButtonState(){return buttons;}
}''',
'android/hardware/input/InputManager.java': '''package android.hardware.input;
public class InputManager {
 public interface InputDeviceListener { void onInputDeviceAdded(int id); void onInputDeviceChanged(int id); void onInputDeviceRemoved(int id); }
 public InputDeviceListener listener;
 public void registerInputDeviceListener(InputDeviceListener l,Object h){listener=l;}
 public void unregisterInputDeviceListener(InputDeviceListener l){listener=null;}
}''',
'com/unity3d/player/UnityPlayerGameActivity.java': '''package com.unity3d.player;
import android.os.Bundle; import android.view.*; import android.view.accessibility.*;
import android.content.pm.PackageManager; import android.hardware.input.InputManager;
public class UnityPlayerGameActivity {
 public static final String INPUT_SERVICE="input";
 public InputEnabledSurfaceView mSurfaceView; public InputManager manager=new InputManager();
 public boolean focus=true; public int motions,keys,keyDowns,keyUps,viewKeys;
 public View content;
 protected void onCreate(Bundle b){View.focused=null;mSurfaceView=createSurfaceView();mSurfaceView.attached=true;}
 public void addContentView(View view,ViewGroup.LayoutParams p){content=view;view.attached=true;}
 protected void onPause(){} protected void onDestroy(){}
 protected String updateUnityCommandLineArguments(String s){return s;}
 protected InputEnabledSurfaceView createSurfaceView(){return new InputEnabledSurfaceView(this);}
 public Object getSystemService(String s){return manager;} public PackageManager getPackageManager(){return new PackageManager();}
 public void runOnUiThread(Runnable r){r.run();} public boolean hasWindowFocus(){return focus;}
 public boolean isFinishing(){return false;} public boolean isDestroyed(){return false;}
 public void onWindowFocusChanged(boolean b){focus=b;}
 public boolean dispatchGenericMotionEvent(MotionEvent e){motions++;return false;}
 public boolean dispatchKeyEvent(KeyEvent e){
  viewKeys++;
  if(mSurfaceView.hasFocus() && e.getAction()==KeyEvent.ACTION_UP)return true;
  return e.getAction()==KeyEvent.ACTION_DOWN?onKeyDown(e.getKeyCode(),e):onKeyUp(e.getKeyCode(),e);
 }
 public boolean onKeyDown(int code,KeyEvent e){keys++;keyDowns++;return true;}
 public boolean onKeyUp(int code,KeyEvent e){keys++;keyUps++;return true;}
 public static class InputEnabledSurfaceView extends View {
  public InputEnabledSurfaceView(UnityPlayerGameActivity a){super(a);}
  @Override public boolean editable(){return true;}
 }
}''',
'com/megabonk/launcher/InputCheck.java': '''package com.megabonk.launcher;
import android.view.*; import android.os.Bundle;
public class InputCheck {
 static int checks;
 static void check(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
 static void near(float a,float b,String why){check(Math.abs(a-b)<.0001,why);}
 static final int X=0,Y=1,Z=11,RX=12,RY=13,RZ=14,HX=15,HY=16,LT=17,RT=18,GAS=22,BRAKE=23;
 /** Sends one event and checks look X, look Y, left and right trigger. */
 static void reads(OpenBonkGameActivity a,MotionEvent e,float x,float y,float left,float right,String why){
  a.dispatchGenericMotionEvent(e);float[] s=a.pollOpenBonkInput();
  near(s[8],x,why+": look X "+s[8]);near(s[9],y,why+": look Y "+s[9]);near(s[12],left,why+": left trigger "+s[12]);near(s[13],right,why+": right trigger "+s[13]);
 }
 static MotionEvent event(int id,InputDevice device){MotionEvent e=new MotionEvent();e.id=id;e.device=device;return e;}
 static MotionEvent set(MotionEvent e,Object... axes){e.axes=new float[48];for(int i=0;i<axes.length;i+=2)e.axes[(Integer)axes[i]]=((Number)axes[i+1]).floatValue();return e;}
 static OpenBonkGameActivity activity(){OpenBonkGameActivity a=new OpenBonkGameActivity();a.onCreate(new Bundle());return a;}

 static void layouts(){
  OpenBonkGameActivity a=activity();
  // Pads with an Android key layout: Z/RZ is the stick and the triggers have their own axes.
  MotionEvent e=event(1,new InputDevice().axes(X,Y,Z,RZ,HX,HY,LT,RT));
  reads(a,set(e,Z,.8,RZ,-.6),.8f,-.6f,0,0,"mapped Xbox pad");
  reads(a,set(e,LT,.7,RT,1),0,0,.7f,1,"mapped Xbox triggers");
  reads(a,set(event(2,new InputDevice().axes(X,Y,Z,RZ,HX,HY,GAS,BRAKE)),Z,-1,BRAKE,.4,GAS,.9),-1,0,.4f,.9f,"brake is left and gas is right");
  // #80: an Xbox-style pad without a layout. Linux only gives its sticks a flat zone.
  InputDevice xpad=new InputDevice().axis(X,.004f).axis(Y,.004f).axis(Z,0).axis(RX,.004f).axis(RY,.004f).axis(RZ,0).axes(HX,HY);
  e=event(3,xpad);
  reads(a,set(e,RX,-.7,RY,.4),-.7f,.4f,0,0,"unmapped Xbox pad before touching a trigger");
  reads(a,set(e,Z,-1,RZ,-1),0,0,0,0,"released unmapped triggers rest at -1 without turning the camera");
  reads(a,set(e,Z,1,RZ,-1,RX,.5),.5f,0,1,0,"left trigger does not turn the camera");
  reads(a,set(e,Z,-1,RZ,.25),0,0,0,.5f,"right trigger presses just past half travel");
  // Flat zones decide even against the C button, which an original Xbox pad also has.
  InputDevice original=new InputDevice().axis(X,.004f).axis(Y,.004f).axis(Z,0).axis(RX,.004f).axis(RY,.004f).axis(RZ,0).axes(HX,HY);original.buttonC=true;
  reads(a,set(event(11,original),RX,.3,Z,1,RZ,-1),.3f,0,1,0,"original Xbox pad");
  InputDevice flatZ=new InputDevice().axis(X,.004f).axis(Y,.004f).axis(Z,.004f).axis(RX,0).axis(RY,0).axis(RZ,.004f).axes(HX,HY);
  reads(a,set(event(12,flatZ),Z,.3,RX,1,RY,-1),.3f,0,1,0,"flat zones on Z/RZ only");
  // No flat zones to compare: only the generic HID driver has a C button, and it keeps the stick on Z/RZ.
  reads(a,set(event(4,new InputDevice().axes(X,Y,Z,RX,RY,RZ,HX,HY)),RX,.3,RZ,1),.3f,0,0,1,"four axes without a C button");
  InputDevice hid=new InputDevice().axes(X,Y,Z,RX,RY,RZ,HX,HY);hid.buttonC=true;
  reads(a,set(event(5,hid),Z,.3,RZ,.2,RX,1,RY,-1),.3f,.2f,1,0,"generic HID pad");
  reads(a,set(event(6,new InputDevice().axes(X,Y,Z,RX,RY,RZ,HX,HY,GAS,BRAKE)),Z,.3,RZ,.2,RX,1),.3f,.2f,0,0,"dedicated triggers leave Z/RZ to the stick");
  reads(a,set(event(7,new InputDevice().axes(X,Y,RX,RY,HX,HY)),RX,-.7,RY,.4),-.7f,.4f,0,0,"RX/RY only");
  e=event(8,new InputDevice().axes(X,Y,HX,HY));reads(a,set(e,Z,1),0,0,0,0,"no right stick");
  near(a.pollOpenBonkInput()[11],0,"no right stick retains Unity fallback");
  // Another source for the same axis number says nothing about a stick.
  InputDevice other=new InputDevice().axes(X,Y);other.ranges.add(new InputDevice.MotionRange(Z,0x2002,0));other.ranges.add(new InputDevice.MotionRange(RZ,0x2002,0));
  reads(a,set(event(9,other),Z,1),0,0,0,0,"ranges of other sources are ignored");

  // #68: events from a virtual device that lists no axes, with the real controller connected.
  a=activity();InputDevice.connected.put(3,new InputDevice());InputDevice.connected.put(4,xpad);
  e=event(20,new InputDevice());
  reads(a,set(e,Z,-1,RZ,1,RX,.6),.6f,0,0,1,"virtual device uses the connected controller's layout");
  e=event(21,null);reads(a,set(e,RX,.6,RY,-.2),.6f,-.2f,0,0,"missing device uses the connected controller's layout");
  InputDevice.connected.clear();a.manager.listener.onInputDeviceRemoved(4);
  reads(a,set(e,Z,.6,RZ,-.2),.6f,-.2f,0,0,"unknown device follows Z/RZ");
  reads(a,set(e,RX,.6,RY,-.2),.6f,-.2f,0,0,"unknown device follows RX/RY");
  near(a.pollOpenBonkInput()[11],1,"unknown device still turns the camera");
  reads(a,set(e,LT,1,BRAKE,.2),0,0,1,0,"unknown device keeps dedicated triggers");

  // The player's own choice wins, but only on a controller that has those axes.
  a=activity();a.setOpenBonkRightStick(Z,RZ,true,false);
  reads(a,set(event(3,xpad),Z,.5,RZ,.25,RX,1),-.5f,.25f,1,0,"chosen axes, inverted X, other pair becomes triggers");
  reads(a,set(event(7,new InputDevice().axes(X,Y,RX,RY)),RX,.5),.5f,0,0,0,"a controller without the chosen axes is automatic, directions included");
  a.setOpenBonkRightStick(RY,RX,false,true);
  reads(a,set(event(3,xpad),RX,.5,RY,.25,RZ,1),.25f,-.5f,0,1,"swapped axes, inverted Y");
  a.setOpenBonkRightStick(Z,RX,false,false);
  reads(a,set(event(5,hid),Z,.5,RX,.75,RY,1,RZ,.25),.5f,.75f,1,.5f,"a chosen pair across Z/RZ and RX/RY leaves the other two to the triggers");
  InputDevice odd=new InputDevice().axes(X,Y,Z,RX,RY,RZ,32,33);a.setOpenBonkRightStick(32,33,false,false);
  reads(a,set(event(10,odd),32,.5,33,-.5,Z,1,RX,1),.5f,-.5f,0,0,"a chosen stick elsewhere does not guess the triggers");
  a.setOpenBonkRightStick(-1,-1,true,true);
  reads(a,set(event(3,xpad),RX,.5,RY,.25),.5f,.25f,0,0,"automatic ignores old directions");
  a.setOpenBonkRightStick(RX,RY,false,false);reads(a,set(event(22,null),Z,1,RX,.5),.5f,0,0,0,"chosen axes on an unknown device");
 }

 static void stickAndButtonDevices(){
  OpenBonkGameActivity a=activity();
  a.dispatchGenericMotionEvent(set(event(20,new InputDevice().axes(X,Y,Z,RZ)),X,1,Z,1));
  KeyEvent k=new KeyEvent();k.id=5;k.source=InputDevice.SOURCE_GAMEPAD;
  int revision=a.getOpenBonkControllerRevision();
  k.code=KeyEvent.KEYCODE_BUTTON_THUMBL;k.action=KeyEvent.ACTION_DOWN;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==1<<8,"L3 press");
  k.code=KeyEvent.KEYCODE_BUTTON_THUMBR;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==3<<8,"R3 press with L3 held");
  float[] s=a.pollOpenBonkInput();near(s[0],1,"button on another device keeps the held stick");near(s[8],1,"button on another device keeps the camera");
  a.dispatchGenericMotionEvent(set(event(20,new InputDevice().axes(X,Y,Z,RZ)),X,-1));check(a.getOpenBonkControllerButtons()==3<<8,"stick on another device keeps held buttons");
  check(a.getOpenBonkControllerRevision()==revision,"split devices do not cancel tap/hold rules");
  k.code=KeyEvent.KEYCODE_BUTTON_THUMBL;k.action=KeyEvent.ACTION_UP;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==1<<9,"L3 release");
  a.manager.listener.onInputDeviceRemoved(5);check(a.getOpenBonkControllerButtons()==0,"button device removal");near(a.pollOpenBonkInput()[0],-1,"button device removal keeps the stick");
  a.manager.listener.onInputDeviceRemoved(20);near(a.pollOpenBonkInput()[0],0,"stick device removal");
  k.code=KeyEvent.KEYCODE_BUTTON_A;k.action=KeyEvent.ACTION_DOWN;a.dispatchKeyEvent(k);revision=a.getOpenBonkControllerRevision();
  k.id=6;k.code=KeyEvent.KEYCODE_BUTTON_B;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==2 && a.getOpenBonkControllerRevision()!=revision,"second button device replaces the first");
 }

 static void detector(){
  InputDevice pad=new InputDevice();LauncherStickDetector d=new LauncherStickDetector();MotionEvent e=event(1,pad);
  check(!d.sample(set(e,Z,-1,RZ,-1,RX,.05)),"first event only sets the rest position");
  check(!d.sample(set(e,Z,-1,RZ,-1,X,1,Y,1,HX,1,LT,1,GAS,1)),"left stick, D-pad and dedicated triggers are ignored");
  check(!d.sample(set(e,Z,-1,RZ,-1,RX,.5)),"half travel is not enough");
  check(d.sample(set(e,Z,-1,RZ,-1,RX,1,RY,.2)) && d.x==RX && !d.invertX && !d.done(),"right push finds the first axis");
  check(!d.sample(set(e,Z,-1,RZ,-1,RX,.9,RY,.9)),"waits for release before the second step");
  d.sample(set(e,Z,-1,RZ,-1,RX,.1));
  check(!d.sample(set(e,Z,-1,RZ,-1,RX,1)),"repeating the first push does not finish");
  check(d.sample(set(e,Z,-1,RZ,-1,RX,.1,RY,.95)) && d.done() && d.y==RY && !d.invertY,"down push finds the second axis");
  check(!d.sample(set(e,Z,1)) && d.x==RX && d.y==RY,"finished result does not change");
  d=new LauncherStickDetector();d.sample(set(e));d.sample(set(e,Z,-1));d.sample(set(e));d.sample(set(e,RZ,-1));
  check(d.done() && d.x==Z && d.y==RZ && d.invertX && d.invertY,"reversed directions are recorded");
  d=new LauncherStickDetector();d.sample(set(e));d.sample(set(e,RX,1));e=event(2,pad);d.sample(set(e));check(d.x==-1,"another controller starts over");
  d.sample(set(e,32,1));d.sample(set(e));d.sample(set(e,47,1));check(d.x==32 && d.y==47,"generic axes");
  d=new LauncherStickDetector();e=event(1,pad);d.sample(set(e,RX,1));d.sample(set(e,RX,.4));d.sample(set(e));check(d.x==-1,"letting go of a push already under way is not a movement");
  d.sample(set(e,RX,1));check(d.x==RX && !d.invertX,"the next push is recorded in its own direction");
 }

 public static void main(String[] args){
  OpenBonkGameActivity a=new OpenBonkGameActivity(); a.onCreate(new Bundle());
  int revision=a.getOpenBonkControllerRevision();a.manager.listener.onInputDeviceRemoved(99);check(a.getOpenBonkControllerRevision()!=revision,"disconnect invalidates rules even without prior axis motion");
  revision=a.getOpenBonkControllerRevision();a.onPause();check(a.getOpenBonkControllerRevision()!=revision,"pause invalidates controller rules");
  MotionEvent e=new MotionEvent(); e.axes[0]=.6f;e.axes[1]=-.8f;e.axes[15]=-1;e.axes[16]=1;
  check(!a.dispatchGenericMotionEvent(e),"forward event to Unity");
  float[] s=a.pollOpenBonkInput();near(s[0],.6f,"stick x");near(s[1],.8f,"stick y inverted");near(s[2],-1,"hat x");near(s[3],-1,"hat y inverted");
  e.source=0x1002;e.axes[0]=999;a.dispatchGenericMotionEvent(e);near(a.pollOpenBonkInput()[0],.6f,"ignore touch coordinates");
  e.source=InputDevice.SOURCE_JOYSTICK;e.axes=new float[48];a.dispatchGenericMotionEvent(e);
  KeyEvent k=new KeyEvent();k.code=KeyEvent.KEYCODE_DPAD_UP;a.dispatchKeyEvent(k);near(a.pollOpenBonkInput()[3],1,"key dpad up");
  k.code=KeyEvent.KEYCODE_DPAD_DOWN;a.dispatchKeyEvent(k);near(a.pollOpenBonkInput()[3],0,"opposite directions cancel");
  k.action=KeyEvent.ACTION_UP;a.dispatchKeyEvent(k);near(a.pollOpenBonkInput()[3],1,"release opposite direction");
  a.manager.listener.onInputDeviceRemoved(99);near(a.pollOpenBonkInput()[3],1,"unrelated device removal");
  a.manager.listener.onInputDeviceRemoved(1);near(a.pollOpenBonkInput()[3],0,"disconnect clears input");
  e.axes[0]=1;a.dispatchGenericMotionEvent(e);a.onWindowFocusChanged(false);near(a.pollOpenBonkInput()[0],0,"focus clears stick");
  a.setOpenBonkPointerCapture(true);check(a.content.requests==0,"cannot capture unfocused");
  a.onWindowFocusChanged(true);check(a.content.requests==1,"capture on regain focus");
  check(View.focused==a.content && !View.focused.editable(),"a run never gives focus to the text-editing surface");
  check(!a.content.draws,"the focused view leaves nothing to composite over the game");
  a.setOpenBonkPointerCapture(true);check(a.content.requests==1,"avoid repeated capture requests");
  MotionEvent mouse=new MotionEvent();mouse.x=10;mouse.y=-3;mouse.history=new float[][]{{2,1},{4,-2}};mouse.buttons=2;
  check(a.content.dispatchCapturedPointerEvent(mouse),"captured event consumed");
  s=a.pollOpenBonkInput();near(s[4],16,"sum mouse history x");near(s[5],-4,"sum mouse history y");near(s[6],1,"capture flag");near(s[7],1,"right mouse held");
  s=a.pollOpenBonkInput();near(s[4],0,"consume delta exactly once");near(s[7],1,"button persists between polls");
  mouse.buttons=0;mouse.action=12;a.content.dispatchCapturedPointerEvent(mouse);s=a.pollOpenBonkInput();near(s[4],0,"button event does not replay delta");near(s[7],0,"right mouse release");
  a.setOpenBonkPointerCapture(false);near(a.pollOpenBonkInput()[6],0,"menu releases capture");
  check(!a.content.dispatchCapturedPointerEvent(mouse),"ignore captured events after release");
  a.setOpenBonkPointerCapture(true);a.onPause();near(a.pollOpenBonkInput()[6],0,"pause releases capture");
  a.onDestroy();check(a.manager.listener==null,"unregister device listener");
  check(a.motions==4 && a.keys==3,"all events forwarded to Unity");
  a=new OpenBonkGameActivity();a.onCreate(new Bundle());
  k.source=InputDevice.SOURCE_GAMEPAD;k.code=KeyEvent.KEYCODE_BUTTON_R1;k.action=KeyEvent.ACTION_DOWN;
  a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==32,"RB native press");
  k.action=KeyEvent.ACTION_UP;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==0,"RB native release");
  k.action=KeyEvent.ACTION_DOWN;a.dispatchKeyEvent(k);a.onWindowFocusChanged(false);check(a.getOpenBonkControllerButtons()==0,"focus clears native buttons");
  k.repeat=1;a.dispatchKeyEvent(k);check(a.getOpenBonkControllerButtons()==0,"auto-repeat cannot restart held button after focus loss");k.repeat=0;
  a.dispatchKeyEvent(k);a.onPause();check(a.getOpenBonkControllerButtons()==0,"pause clears native buttons");
  a.dispatchKeyEvent(k);a.manager.listener.onInputDeviceRemoved(1);check(a.getOpenBonkControllerButtons()==0,"disconnect clears native buttons");
  a.onWindowFocusChanged(true);a.setOpenBonkPointerCapture(true);
  int downs=a.keyDowns,ups=a.keyUps,views=a.viewKeys;
  for(int n=0;n<3;n++){k.action=KeyEvent.ACTION_DOWN;a.dispatchKeyEvent(k);k.action=KeyEvent.ACTION_UP;a.dispatchKeyEvent(k);}
  check(a.keyDowns-downs==3 && a.keyUps-ups==3,"a run forwards every controller edge exactly once");
  check(a.viewKeys==views,"controller releases bypass consuming view dispatch");
  k.source=InputDevice.SOURCE_KEYBOARD;
  // Focus during and after a run, then with the surface focused by typing in a menu.
  for(int focus=0;focus<3;focus++){
   boolean captured=focus==0;a.setOpenBonkPointerCapture(captured);
   if(focus==2){a.mSurfaceView.setFocusableInTouchMode(true);a.mSurfaceView.requestFocus();check(a.mSurfaceView.hasFocus(),"text entry focuses the surface");}
   for(int code:new int[]{51,29,47,32,111,19,20,21,22,62}){
    k.code=code;downs=a.keyDowns;ups=a.keyUps;views=a.viewKeys;
    for(int n=0;n<3;n++){
     k.action=KeyEvent.ACTION_DOWN;k.repeat=0;a.dispatchKeyEvent(k);
     k.repeat=1;a.dispatchKeyEvent(k);
     k.action=KeyEvent.ACTION_UP;k.repeat=0;a.dispatchKeyEvent(k);
    }
    check(a.keyDowns-downs==6 && a.keyUps-ups==3,"keyboard edges/repeats forwarded exactly once: "+code+" focus="+focus);
    check(a.viewKeys==views,"focused view cannot consume keyboard edges");
   }
  }
  near(a.pollOpenBonkInput()[3],0,"keyboard arrows do not enter controller D-pad state");
  check(a.getOpenBonkControllerButtons()==0,"keyboard cannot activate controller rules");
  views=a.viewKeys;k.system=true;k.code=24;k.action=KeyEvent.ACTION_DOWN;a.dispatchKeyEvent(k);
  check(a.viewKeys==views+1,"system volume key retains Android dispatch");k.system=false;
  views=a.viewKeys;k.flags=KeyEvent.FLAG_SOFT_KEYBOARD;a.dispatchKeyEvent(k);
  check(a.viewKeys==views+1,"IME events retain view dispatch");k.flags=0;
  views=a.viewKeys;k.action=2;a.dispatchKeyEvent(k);
  check(a.viewKeys==views+1,"ACTION_MULTIPLE retains view dispatch");k.action=0;
  views=a.viewKeys;View.focused=null;a.dispatchKeyEvent(k);
  check(a.viewKeys==views+1,"keyboard retains view dispatch when another view owns focus");
  views=a.viewKeys;k.source=0;a.mSurfaceView.requestFocus();a.dispatchKeyEvent(k);
  check(a.viewKeys==views+1,"unknown sources retain view dispatch");
  a=new OpenBonkGameActivity();a.onCreate(new Bundle());e=new MotionEvent();
  check(a.pollOpenBonkInput().length==14,"native snapshot includes right stick, availability and triggers");
  near(a.pollOpenBonkInput()[10],0,"no axes before first joystick event");
  e.axes[11]=.8f;e.axes[14]=-.6f;a.dispatchGenericMotionEvent(e);
  s=a.pollOpenBonkInput();near(s[8],.8f,"right stick X");near(s[9],-.6f,"right stick Y retains camera convention");near(s[10],1,"native axes available");
  s=a.pollOpenBonkInput();near(s[8],.8f,"held look persists between samples");
  e.axes[11]=e.axes[14]=0;a.dispatchGenericMotionEvent(e);s=a.pollOpenBonkInput();near(s[8],0,"look X release");near(s[9],0,"look Y release");near(s[10],1,"neutral native sample remains authoritative");
  e.axes[11]=1;a.dispatchGenericMotionEvent(e);a.manager.listener.onInputDeviceRemoved(99);near(a.pollOpenBonkInput()[8],1,"unrelated device does not clear look");
  a.manager.listener.onInputDeviceRemoved(1);s=a.pollOpenBonkInput();near(s[8],0,"disconnect clears look");near(s[10],0,"disconnect clears availability");
  a.dispatchGenericMotionEvent(e);a.onWindowFocusChanged(false);near(a.pollOpenBonkInput()[8],0,"focus loss clears look");
  a.onWindowFocusChanged(true);a.dispatchGenericMotionEvent(e);a.onPause();near(a.pollOpenBonkInput()[8],0,"pause clears look");
  a.dispatchGenericMotionEvent(e);e.id=2;e.axes[11]=0;a.dispatchGenericMotionEvent(e);near(a.pollOpenBonkInput()[8],0,"replacement controller cannot inherit look");
  e.source=0x2002;e.axes[11]=1;a.dispatchGenericMotionEvent(e);near(a.pollOpenBonkInput()[8],0,"mouse cannot change controller look");
  layouts();stickAndButtonDevices();detector();
  System.out.println("Android input lifecycle: "+checks+" checks passed");
 }
}'''
}

def main():
    with tempfile.TemporaryDirectory(prefix='openbonk-input-check-') as tmp:
        out = Path(tmp)
        sources = []
        for name, content in STUBS.items():
            path = out / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(content)
            sources.append(str(path))
        sources += [str(ROOT / 'unity/OpenBonk/Assets/AndroidSplitLauncher' / name) for name in
                    ('OpenBonkGameActivity.java', 'OpenBonkControllerAxes.java', 'LauncherStickDetector.java')]
        subprocess.run([os.environ.get('OPENBONK_JAVAC', 'javac'), '-d', str(out), *sources], check=True)
        subprocess.run([os.environ.get('OPENBONK_JAVA', 'java'), '-cp', str(out), 'com.megabonk.launcher.InputCheck'], check=True)

if __name__ == '__main__':
    main()
