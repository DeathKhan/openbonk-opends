// SPDX-License-Identifier: GPL-3.0-or-later
using System;
using OpenDS;

static void Check(bool value, string message) {
    if (!value) throw new InvalidOperationException(message);
}
var launch=new OpenDsTitleStartup(false);
Check(!launch.Reserve(false,true,0),"single screen must keep upper controls");
launch=new OpenDsTitleStartup(true);
Check(!launch.Reserve(false,false,0),"splash must not start the title timer");
Check(launch.Reserve(false,true,8),"first menu frame precedes Android presentation");
Check(launch.Reserve(false,true,9.24f),"startup deadline must bridge delayed attach");
Check(!launch.Reserve(false,true,9.25f),"failed attach restores native controls");
Check(!launch.Reserve(false,true,10),"startup timeout cannot restart");
launch=new OpenDsTitleStartup(true);
Check(launch.Reserve(false,true,1) && !launch.Reserve(true,true,1.1f),"presentation takes ownership");
Check(!launch.Reserve(false,true,1.2f),"subsequent panel loss restores immediately");
launch=new OpenDsTitleStartup(true);
Check(launch.Reserve(false,true,1) && !launch.Reserve(false,false,1.1f) &&
    !launch.Reserve(false,true,1.2f),"leaving the title cancels the startup wait");
var gate=new OpenDsHandoff();
Check(gate.Reserve(1,0,0,0),"first frame reserved before actions");
Check(gate.Pending(1.24f),"pending during opening");
Check(!gate.Reserve(1,12,11,1.25f),"stale revision must not suppress fallback");
Check(gate.Reserve(1,12,12,2),"matching lower frame acknowledged");
Check(!gate.Reserve(1,12,0,2.01f),"explicit native UI");
Check(gate.Reserve(1,13,12,2.02f),"edits do not flash native controls");
Check(!gate.Reserve(1,14,12,3.26f),"updates cannot extend timeout");
Check(!gate.Reserve(0,0,0,4),"screen removal restores native UI");
Check(gate.Reserve(1,0,0,5),"return starts a fresh deadline");
for (int bits=0;bits<512;bits++) {
    bool Flag(int n) => (bits & (1<<n))!=0;
    var flow = new OpenDsFlow(Flag(0),Flag(1),Flag(2),Flag(3),Flag(4),Flag(5),Flag(6),Flag(7),Flag(8));
    if (Flag(0)) Check(!flow.Panel && !flow.Decisions && !flow.Map,"transition owns both displays");
    else {
        if (Flag(7)||Flag(8)||Flag(1)||Flag(2)||(Flag(6)&&Flag(3)))
            Check(flow.Decisions && flow.Panel,"decision lost with camera or inventory change");
        else Check(!flow.Decisions && flow.Panel==flow.Map,"stray controls");
        if (Flag(1)||Flag(2)||!Flag(3)||!Flag(4)||Flag(5)) Check(!flow.Map,"map layer leaked");
        else Check(flow.Map && flow.Panel,"valid map missed");
    }
}
Check(OpenDsFlow.CanUseTool(1,0,0,false),"free charge");
Check(OpenDsFlow.CanUseTool(1,5,5,false),"exact balance");
Check(!OpenDsFlow.CanUseTool(0,0,42,false),"charge exhausted");
Check(!OpenDsFlow.CanUseTool(1,25,24.99f,false),"price increased");
Check(!OpenDsFlow.CanUseTool(1,5,5,true),"blocked by game");
Check(!OpenDsFlow.CanUseTool(1,5,float.NaN,false),"invalid currency");
Check(!OpenDsFlow.ReportReady(false,false,false,true,true,.97f),"premature fade");
Check(!OpenDsFlow.ReportReady(false,false,false,true,false,1),"Continue missing");
Check(OpenDsFlow.ReportReady(false,false,false,true,true,.99f),"death ready");
Check(OpenDsFlow.ReportReady(false,true,false,false,false,0),"victory");
Check(OpenDsFlow.ReportReady(false,false,true,false,false,0),"stats");
Check(!OpenDsFlow.ReportReady(true,true,true,true,true,1),"leaderboard owns input");
Console.WriteLine("Passed 512 display states, six live tool checks and six report transitions");

var p = new OpenDsPacing();
void Frames(int fps,int count,int enemies=0) {
    for (int i=0;i<count;i++) p.Sample(1f/fps,60,enemies);
}
Frames(30,300);
Check(p.Tier==0 && p.Scale(1440)==1 && p.Target(-1)==-1,"fixed quality changed");
p.Select(1);
Frames(40,80);
Check(p.Tier==0,"single dip");
p.Sample(1,60,0);
Frames(40,80);
Check(p.Tier==0,"pause must clear pending pressure");
Frames(40,360);
Check(p.Tier==3 && p.Scale(1080)==.7f && p.Scale(900)==.8f && p.Scale(540)==1,"resolution floor");
Frames(60,300);
Check(p.Tier==3,"early recovery");
Frames(60,1300);
Check(p.Tier==0,"recovery failed");
Frames(56,180);
Check(p.Tier==0,"normal dead band");
Frames(56,180,200);
Check(p.Tier==1,"crowded wave");
p.Select(1);
for (int i=0;i<300;i++) p.Sample(1f/30,30,300);
Check(p.Tier==0,"respect 30 fps target");
p.Select(2);
Check(p.Target(-1)==60 && p.Target(30)==30 && p.MapHz==20 && p.Scale(1440)==.5f,"eco");
p.Select(3);
Check(p.Target(120)==30 && p.MapHz==15 && p.Scale(900)==.8f,"battery");
p.Select(55);
Check(p.Profile==0 && p.Scale(1080)==1 && p.MapHz==20,"restore");
Console.WriteLine("Passed fixed, adaptive, eco and battery pacing tests");
