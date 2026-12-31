// SPDX-License-Identifier: GPL-3.0-or-later
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX && !UNITY_EDITOR
using System;
using System.Diagnostics;
using System.Globalization;
using Assets.Scripts.Managers;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Actors.Enemies;
using Actors.Enemies;
using UnityEngine;

namespace OpenDS {
    // Stopwatch measures delivered player updates, not GPU time or handheld power.
    internal sealed class StudioBenchmark {
        readonly double[] frames=new double[8192];
        readonly Process process=Process.GetCurrentProcess();
        long start,last,alloc;
        int count,collections,initial,peak;
        double cpu;
        string scenario;
        internal bool Active=>scenario!=null;
        internal void Begin(string key) {
            if(Active || !MyPlayer.Instance || !EnemyManager.Instance)return;
            var manager=EnemyManager.Instance;
            var pos=MyPlayer.Instance.transform.position;
            if(key=="crowd" || key=="boss"){
                var random=new System.Random(7421);
                var data=DataManager.Instance.GetEnemyData(EEnemy.Skeleton);
                int needed=Math.Max(0,220-manager.numEnemies);
                for(int i=0;i<needed;i++){
                    double a=random.NextDouble()*Math.PI*2;
                    float r=55+(float)random.NextDouble()*10;
                    manager.SpawnEnemy(data,pos+new Vector3((float)Math.Cos(a)*r,0,(float)Math.Sin(a)*r),0,true,EEnemyFlag.None,false);
                }
                if(key=="boss")manager.SpawnBoss(EEnemy.MinibossPig,0,EEnemyFlag.Boss,pos+Vector3.forward*45);
            }
            scenario=key;count=0;last=0;peak=0;
            start=Stopwatch.GetTimestamp()+Stopwatch.Frequency;
        }
        internal void Tick() {
            if(!Active)return;
            long now=Stopwatch.GetTimestamp();
            if(now<start)return;
            int enemies=EnemyManager.Instance?EnemyManager.Instance.numEnemies:0;
            peak=Math.Max(peak,enemies);
            if(last==0) {
                last=start=now;initial=enemies;cpu=process.TotalProcessorTime.TotalMilliseconds;
                collections=GC.CollectionCount(0);alloc=GC.GetAllocatedBytesForCurrentThread();return;
            }
            frames[count++]=(now-last)*1000.0/Stopwatch.Frequency;
            last=now;
            double elapsed=(now-start)*1000.0/Stopwatch.Frequency;
            if(!MyPlayer.Instance || MyPlayer.Instance.IsDead() || GameManager.Instance.isGameOver || Time.timeScale<=0) {
                UnityEngine.Debug.LogWarning("Studio sample interrupted "+scenario);scenario=null;return;
            }
            if(elapsed<6000 && count<frames.Length)return;
            long bytes=GC.GetAllocatedBytesForCurrentThread()-alloc;
            double used=process.TotalProcessorTime.TotalMilliseconds-cpu;
            Array.Sort(frames,0,count);
            double P(int percentile)=>frames[(count*percentile-1)/100];
            UnityEngine.Debug.Log(string.Format(CultureInfo.InvariantCulture,
                "Studio bench {0} frames={1} durationMs={2:F1} fps={3:F2} p50={4:F2} p95={5:F2} p99={6:F2} cpuCores={7:F2} allocPerFrame={8} gc={9} startEnemies={10} peakEnemies={11} endEnemies={12} width={13} height={14}",
                scenario,count,elapsed,count*1000/elapsed,P(50),P(95),P(99),used/elapsed,bytes/count,
                GC.CollectionCount(0)-collections,initial,peak,enemies,Screen.width,Screen.height));
            scenario=null;
        }
    }
}
#endif
