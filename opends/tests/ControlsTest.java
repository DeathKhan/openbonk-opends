// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;
import static dev.opends.OpenDsControlLogic.*;

public final class ControlsTest {
    private static void check(boolean pass) { if(!pass)throw new AssertionError(); }
    public static void main(String[] unused) {
        check(normalized(null).equals(DEFAULT) && normalized("01234566").equals(DEFAULT));
        for(int a=0;a<8;a++)for(int b=0;b<8;b++){
            String map=swap(DEFAULT,a,b);
            check(mapped(map,BUTTONS[a],false)==BUTTONS[b]);
            check(swap(map,b,a).equals(DEFAULT));
        }
        check(mapped("",96,true)==97 && mapped("",97,true)==96 && mapped("",19,true)==19);
        check(command(3,0)==0 && command(-7,0)==0 && command(-2048,2048)==0);
        for(int id:new int[]{1,2,1048574})for(int op:new int[]{0,1,999,1000,1003,2047}){
            int ticket=-(id<<11), cmd=command(ticket,op);
            check(cmd<0 && ((-cmd)&2047)==op && cmd+op==ticket);
        }
        check(slider(-1,0,1)==0 && slider(4,0,1)==1000 && slider(.25f,0,1)==250 && slider(3,3,3)==0);
        Stick stick=new Stick();
        check(new OpenDsControlLogic.Stick().sample(1,0,0,0,0)==22);
        check(stick.sample(0,0,1,0,0)==0);
        check(stick.sample(0,0,.12f,0,1)==0);
        check(stick.sample(0,0,.48f,0,2)==0);
        check(stick.sample(0,0,.8f,0,3)==22);
        check(stick.sample(0,0,.8f,0,367)==0);
        check(stick.sample(0,0,.8f,0,368)==22);
        check(stick.sample(0,0,.8f,0,517)==0);
        check(stick.sample(0,0,.8f,0,518)==22);
        check(stick.sample(0,-1,.8f,0,520)==19);
        // A hat overrides an already held stick. Releasing the D-pad must
        // neither jump into the next item nor suppress the next fresh tap.
        check(stick.sample(0,0,.8f,0,521)==0 && stick.direction==0);
        check(stick.sample(0,0,.8f,0,944)==0);
        check(stick.sample(1,0,.8f,0,945)==22);
        check(stick.sample(0,0,0,0,946)==0 && stick.neutral);
        check(stick.sample(0,0,1,0,947)==22);
        check(stick.sample(1,0,1,0,948)==22);
        check(stick.sample(1,0,1,0,949)==0);
        check(stick.sample(0,0,1,0,950)==0);
        stick.observeGame(0,0,0,0);
        check(stick.sample(0,-1,0,0,951)==19);
        check(stick.sample(0,0,0,0,952)==0 && stick.direction==0);
        check(stick.sample(0,-1,0,0,953)==19);
        OpenDsControlLogic policy=new OpenDsControlLogic();
        policy.toggle(10);policy.toggle(11);policy.toggle(10);
        check(!policy.toggled.contains(10) && policy.toggled.contains(11));
        policy.clear();check(policy.toggled.isEmpty());
        OpenDsPadState capture=new OpenDsPadState();
        capture.select(1,true);capture.capture(1,96);capture.select(1,false);
        check(!capture.release(2,96) && capture.release(1,96) && !capture.release(1,96));
        System.out.println("PASS: settings tickets, slider bounds, remap conflicts, release ownership, analog repeat and focus");
    }
}
