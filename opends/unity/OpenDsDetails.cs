// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using System.Text.RegularExpressions;
using Assets.Scripts.Managers;
using Assets.Scripts.Utility;
using Assets.Scripts.Menu.Shop;
using Assets.Scripts.Inventory__Items__Pickups;
using Assets.Scripts.UI.Localization;
using Assets.Scripts.Saves___Serialization.Progression.Achievements;
using Assets.Scripts.Saves___Serialization.Progression.Stats;
using UnityEngine;

#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif
namespace OpenDS
{
    // Called on the Unity thread only while the matching page is open.
    // No write path into the player's inventory or the game's quest tracker.
    internal sealed class OpenDsDetails
    {
        private readonly Dictionary<string,UnlockableBase> catalog = new Dictionary<string,UnlockableBase>();
        private readonly Dictionary<string,MyAchievement> questIcons = new Dictionary<string,MyAchievement>();
        internal readonly List<KeyValuePair<string,MyAchievement>> ClaimableQuests = new List<KeyValuePair<string,MyAchievement>>();
        internal Texture Icon(string key)
        {
            if (questIcons.TryGetValue(key, out var quest)) {
                if (!quest || (key.StartsWith("done/",StringComparison.Ordinal) && !quest.IsCompleted() && !quest.IsClaimed())) return null;
                return OpenDsQuestVisibility.Icon(quest);
            }
            return catalog.TryGetValue(key,out var item) && item ? item.GetIcon() : null;
        }
        private readonly List<string> ids = new List<string>();
        private readonly List<string> lines = new List<string>();
        private static readonly Regex Tags = new Regex("</?[a-zA-Z][^>]*>");
        private static string Plain(string text) => Tags.Replace(text ?? "", "").Trim();

        private void Add(string id, string text)
        {
            if (string.IsNullOrEmpty(text)) return;
            ids.Add(id); lines.Add(text);
        }

        private void Catalog(string category, IEnumerable<UnlockableBase> all)
        {
            if (all == null) return;
            foreach (var item in all)
            {
                if (item == null) continue;
                var requirement = item.GetUnlockRequirement();
                if (requirement != null && !requirement.IsCompleted()) continue;
                string name = Plain(item.GetName());
                if (name.Length == 0) continue;
                string description=Plain(item.GetDescription());
                if(item is ItemData consumable && consumable.maxAmountPerRun>0)
                    description += "\nStack limit   " + consumable.maxAmountPerRun;
                string key=category + "/" + item.GetInternalName();
                catalog[key]=item;
                Add(key, name + "\n" + description);
            }
        }

        private void Equipped(string type, UnlockableBase entry, string amount)
        {
            if(!entry) return;
            string id=type+"/"+entry.GetInternalName();
            catalog[id]=entry;
            Add(id, Plain(entry.GetName())+"\n"+amount);
        }

        private void Gear(PlayerInventory inv, DataManager data)
        {
            if(inv == null || data == null) return;
            if(inv.weaponInventory != null)
                foreach(var pair in inv.weaponInventory.weapons)
                    if(pair.Value != null)
                        Equipped("weapon", data.GetWeapon(pair.Key), "Lv "+pair.Value.level);
            if(inv.tomeInventory != null)
                foreach(var pair in inv.tomeInventory.tomeLevels)
                    if(pair.Value>0)
                        Equipped("tome", data.GetTome(pair.Key), "Lv "+pair.Value);
            if(inv.itemInventory != null)
                foreach(var pair in inv.itemInventory.items)
                    if(pair.Value != null && pair.Value.amount>0 && data.TryGetItem(pair.Key,out var item))
                        Equipped("item", item, "×"+pair.Value.amount);
        }

        // Preserve the in-game stats ordering and formatting, including percentages and multipliers.
        private static readonly EStat[] visibleStats = {
            EStat.MaxHealth, EStat.HealthRegen, EStat.Overheal, EStat.Shield, EStat.Armor, EStat.Evasion,
            EStat.Lifesteal, EStat.Thorns, EStat.DamageMultiplier, EStat.CritChance, EStat.CritDamage,
            EStat.AttackSpeed, EStat.Projectiles, EStat.ProjectileBounces, EStat.SizeMultiplier,
            EStat.ProjectileSpeedMultiplier, EStat.DurationMultiplier, EStat.EliteDamageMultiplier,
            EStat.KnockbackMultiplier, EStat.MoveSpeedMultiplier, EStat.ExtraJumps, EStat.JumpHeight,
            EStat.Luck, EStat.Difficulty, EStat.PickupRange, EStat.XpIncreaseMultiplier,
            EStat.GoldIncreaseMultiplier, EStat.SilverIncreaseMultiplier, EStat.EliteSpawnIncrease,
            EStat.PowerupBoostMultiplier, EStat.PowerupChance
        };
        private void Run(PlayerInventory inv)
        {
            if(inv == null) return;
            var config=MapController.runConfig;
            if(config?.mapData!=null) {
                Add("map",config.mapData.eMap.ToString());
                Add("tier",(config.mapTierIndex+1).ToString());
            }
            int seconds=Mathf.Max(0,Mathf.FloorToInt(MyTime.runTimer));
            Add("time",seconds/60+":"+(seconds%60).ToString("D2"));
            Add("level",inv.GetCharacterLevel().ToString());
            Add("gold",inv.goldInt.ToString());
            var hp=inv.playerHealth;
            if(hp!=null) {
                Add("hp",hp.hp.ToString());
                Add("max",hp.maxHp.ToString());
            }
            Add("refresh",inv.refreshes.ToString());
            Add("skip",inv.skips.ToString());
            Add("banish",inv.banishes.ToString());
        }

        internal void Publish(PanelHost host, int revision, PlayerInventory inv)
        {
            int page=revision & 15;
            ids.Clear(); lines.Clear(); catalog.Clear(); questIcons.Clear();
            var data = DataManager.Instance;
            switch (page)
            {
                case 1:
                    if (RunStats.damageSources != null)
                        foreach (var source in RunStats.damageSources.Values)
                            if (source != null && source.damage > 0 && !string.IsNullOrEmpty(source.damageSource))
                            {
                                float elapsed=Mathf.Max(1f, MyTime.time-source.addedAtTime);
                                Add(source.damageSource, source.damageSource + "    " + Mathf.RoundToInt(source.damage) +
                                    "    " + (source.damage/elapsed).ToString("0.#") + " DPS");
                            }
                    break;
                case 2:
                    if (inv?.statusEffects?.statusEffects != null)
                        foreach (var pair in inv.statusEffects.statusEffects) {
                            if (pair.Value == null) continue;
                            float remaining=pair.Value.expirationTime-MyTime.time;
                            string label=pair.Key.ToString();
                            Add(label,label + (remaining>0 && remaining<86400 ? "    " + Mathf.CeilToInt(remaining) + " s" : ""));
                        }
                    break;
                case 3:
                    ClaimableQuests.Clear();
                    if (data != null && data.unsortedAchievements != null)
                        foreach (var quest in data.unsortedAchievements)
                            if (OpenDsQuestVisibility.Listed(quest)) {
                                bool claimed=quest.IsClaimed(), complete=claimed || quest.IsCompleted();
                                string status=claimed ? "Claimed" : complete ? "Complete" :
                                    quest.IsTrackingStat() && quest.targetValue>0 ?
                                    string.Format("{0:N0} / {1:N0}", Mathf.Clamp(MyStats.GetStat(quest.statName),0f,quest.targetValue),quest.targetValue) :
                                    Mathf.Min(99,Mathf.RoundToInt(100*Mathf.Clamp01(quest.GetProgress())))+"%";
                                string key=string.IsNullOrEmpty(quest.internalName) ? quest.name : quest.internalName;
                                key=(complete ? "done/" : "quest/")+key;
                                questIcons[key]=quest;
                                if (complete && !claimed) ClaimableQuests.Add(new KeyValuePair<string,MyAchievement>(key,quest));
                                Add(key, Plain(quest.MenuTitle(complete))+"    "+status+"\n"+Plain(quest.MenuSubtitle(complete)));
                            }
                    break;
                case 4: if (data != null) Catalog("weapon", data.unsortedWeapons); break;
                case 5: if (data != null) Catalog("tome", data.unsortedTomes); break;
                case 6: if (data != null) Catalog("item", data.unsortedItems); break;
                case 7:
                    if(data!=null) {
                        Catalog("weapon",data.unsortedWeapons);
                        Catalog("tome",data.unsortedTomes);
                        Catalog("item",data.unsortedItems);
                    }
                    break;
                case 8: Gear(inv,data); break;
                case 9: Run(inv); break;
                case 10:
                    var board=OpenDsChoices.Board;
                    if(board)board.ReadStandings(Add);
                    break;
                case 11:
                    if(inv==null)break;
                    if(RunUnlockables.banishedUpgradables!=null)
                        foreach(var entry in RunUnlockables.banishedUpgradables)
                            Equipped(entry is WeaponData ? "weapon" : "tome",entry,"");
                    if(RunUnlockables.banishedItems!=null)
                        foreach(var entry in RunUnlockables.banishedItems)Equipped("item",entry,"");
                    break;
                case 12:
                    if(inv?.playerStats!=null)
                        foreach(EStat stat in visibleStats)
                            Add(stat.ToString(),Plain(LocalizationUtility.GetStatName(stat))+"\n"+
                                Plain(StatsUi.FormatStat(stat,inv.playerStats.GetStat(stat))));
                    break;
                default: return;
            }
            host.Call("details", revision, ids.ToArray(), lines.ToArray());
        }
    }
}
#endif
