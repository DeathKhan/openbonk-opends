// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using System.Globalization;
using Assets.Scripts.Actors;
using Assets.Scripts.Actors.Enemies;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Managers;
using Assets.Scripts.Saves___Serialization.Progression.Stats;
using Assets.Scripts.Utility;
using UnityEngine;
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif

namespace OpenDS
{
    // Never send per-hit JNI messages. Keep one peak and flush a bounded event batch.
    internal sealed class OpenDsJournal
    {
        private readonly List<string> events = new List<string>();
        private string id, gear, stage;
        private float peak, next;
        private int kills, completed;
        private bool victory, restart;
        private static int Seconds => Mathf.Max(0,Mathf.FloorToInt(MyTime.runTimer));
        internal void Listen(bool on) {
            GameManager.A_RunStarted -= Started;
            Enemy.A_Damage -= Hit;
            Enemy.A_EnemyDied -= Died;
            Enemy.A_EnemySpawned -= Spawned;
            InteractableBossSpawner.A_BossDefeated -= Defeated;
            FinalFightController.A_BossDefeated -= Defeated;
            GraveyardBossRoom.A_BossDied -= GhostDefeated;
            if(!on)return;
            GameManager.A_RunStarted += Started;
            Enemy.A_Damage += Hit;
            Enemy.A_EnemyDied += Died;
            Enemy.A_EnemySpawned += Spawned;
            // Match the game's tier challenge. The final fight and Ghost King
            // can signal a clear independently of the regular stage spawner.
            InteractableBossSpawner.A_BossDefeated += Defeated;
            FinalFightController.A_BossDefeated += Defeated;
            GraveyardBossRoom.A_BossDied += GhostDefeated;
        }
        private void Started() {
            restart=id!=null;
            id=Guid.NewGuid().ToString("N");
            gear=stage=null; peak=next=0; kills=completed=0; victory=false; events.Clear();
        }
        private void Add(string label) {
            if(events.Count<48)events.Add(Seconds+"\t"+label);
        }
        private void Hit(Enemy enemy,DamageContainer hit) {
            if(id!=null && hit!=null && hit.damage>peak && !float.IsInfinity(hit.damage))peak=hit.damage;
        }
        private void GhostDefeated() => Defeated(false);
        private void Defeated(bool portal) {
            if(MapController.IsTierFinalStage())victory=true;
        }
        private void Died(Enemy enemy,DamageContainer hit) {
            if(id!=null && enemy && enemy.IsBoss() && enemy.enemyData)Add("Defeated "+enemy.enemyData.enemyName);
        }
        private void Spawned(Enemy enemy) {
            if(id!=null && enemy && enemy.IsBoss() && enemy.enemyData)Add("Encountered "+enemy.enemyData.enemyName);
        }
        internal void Update(PanelHost host,OpenDsSurvey survey,MyPlayer player,bool menu,bool over,bool transitioning) {
            if(menu) {
                if(id!=null)host.Call("journal",(object)new string[]{id,"Left run"});
                id=null;return;
            }
            if(!player || player.inventory==null || (transitioning && !over)) return;
            if(id==null) { if(over)return; Started(); }
            if(!over && Time.unscaledTime<next)return;
            next=Time.unscaledTime+1f;
            var config=MapController.runConfig;
            if(config?.mapData==null)return;
            var inv=player.inventory;
            string map=config.mapData.eMap.ToString();
            string here=map+" · Stage "+(MapController.index+1);
            if(stage!=here){stage=here;Add(stage);}
            int total=RunStats.GetStat(EMyStat.kills);
            int step=total>=10000?10000:total>=1000?1000:100;
            if(total/step>kills/step)Add((total/step*step).ToString("N0")+" kills");
            kills=total;
            if(RunStats.achievements!=null)
                while(completed<RunStats.achievements.Count) {
                    var quest=RunStats.achievements[completed++];
                    if(quest)Add("Quest completed · "+quest.GetDisplayName());
                }
            string equipment=survey.Gear(inv);
            if(gear!=equipment) {
                var prior=new HashSet<string>((gear??"").Split('\n'));
                foreach(string line in equipment.Split('\n'))if(!prior.Contains(line) && line.Length>0)Add(line);
                gear=equipment;
            }
            double damage=0;
            if(RunStats.damageSources!=null)foreach(var source in RunStats.damageSources.Values)
                if(source!=null && source.damage>0 && !float.IsInfinity(source.damage))damage+=source.damage;
            var data=new List<string>{id,player.character.ToString(),map,(config.mapTierIndex+1).ToString(),
                Seconds.ToString(),kills.ToString(),RunStats.GetStat(EMyStat.bossKills).ToString(),
                damage.ToString("0",CultureInfo.InvariantCulture),peak.ToString("0.##",CultureInfo.InvariantCulture),
                OpenDsSurvey.Summary(inv),gear,over?(victory?"Victory":player.IsDead()?"Defeat":"Run ended"):"",
                restart?"restart":""};
            data.AddRange(events);
            host.Call("journal",(object)data.ToArray());
            events.Clear();restart=false;
            if(over)id=null;
        }
    }
}
#endif
