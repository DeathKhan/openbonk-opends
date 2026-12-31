// SPDX-License-Identifier: GPL-3.0-or-later
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX && !UNITY_EDITOR
using System;
using System.IO;
using Assets.Scripts.Managers;
using Assets.Scripts.Inventory__Items__Pickups.Chests;
using EChest=Assets.Scripts.Inventory__Items__Pickups.Interactables.EChest;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Inventory__Items__Pickups;
using Assets.Scripts.Inventory__Items__Pickups.Items;
using Assets.Scripts.Inventory__Items__Pickups.GoldAndMoney;
using Assets.Scripts.UI.InGame.Rewards;
using Assets.Scripts.Inventory__Items__Pickups.Stats;
using Assets.Scripts.Inventory__Items__Pickups.Upgrades;
using Assets.Scripts.Menu.Shop;
using Assets.Scripts.UI.InGame.Rewards.Effects;
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace OpenDS {
    // Only the worker owns the socket. Never wait for Android on Unity's render thread.
    internal sealed class StudioHost : IDisposable {
        readonly object gate = new object();
        readonly Queue<byte[]> queue = new Queue<byte[]>();
        readonly Queue<string> icons = new Queue<string>();
        byte[] latest, spare;
        volatile bool closed;
        volatile int ack, offer, ticket, command, map, layers;
        long received;
        static long Now => (long)(System.Diagnostics.Stopwatch.GetTimestamp() * (1000.0 / System.Diagnostics.Stopwatch.Frequency));
        bool Online => Now - Interlocked.Read(ref received) < 500 && Interlocked.Read(ref received) != 0;
        internal StudioHost() {
            new Thread(Connect) { IsBackground=true, Name="OpenDS studio" }.Start();
        }
        readonly string control = Environment.GetEnvironmentVariable("OPENDS_STUDIO_CONTROL");
        long nextPoll;
        bool virtualTools;
        InteractableShadyGuy standIn;
        int initialGold=-1;
        internal readonly StudioBenchmark Benchmark=new StudioBenchmark();
        InteractableMicrowave machine;
        string pending;
        void Microwave() {
            var inventory=MyPlayer.Instance.inventory;
            foreach(var item in DataManager.Instance.unsortedItems) {
                if(inventory.itemInventory.GetUniqueItemsInRarity(machine.rarity)>=2)break;
                if(item && item.rarity==machine.rarity && !inventory.itemInventory.items.ContainsKey(item.eItem))
                    inventory.itemInventory.AddItem(item.eItem);
            }
            inventory.ChangeGold(machine.GetPrice());
            machine.Interact();
        }
        void Report(string key) {
            var inv=MyPlayer.Instance.inventory;
            int items=0;
            foreach(var entry in inv.itemInventory.items.Values)if(entry!=null)items+=entry.amount;
            UnityEngine.Debug.Log($"Studio inventory {key} gold={inv.goldInt} items={items} weapons={inv.weaponInventory.GetNumWeapons()} tomes={inv.tomeInventory.GetNumTomes()}");
        }
        void Merchant(){
            // Enter through an existing vendor when available. Some seeds have
            // none, so prepare stock on an inactive component for the picker.
            var inventory=MyPlayer.Instance.inventory;
            inventory.ChangeGold(500);
            initialGold=inventory.goldInt;
            foreach(var vendor in UnityEngine.Object.FindObjectsByType<InteractableShadyGuy>(UnityEngine.FindObjectsSortMode.None)){
                if(vendor.CanInteract() && vendor.items!=null && vendor.items.Count>0){
                    vendor.Interact();
                    return;
                }
            }
            var stock=new UnityEngine.GameObject("Studio merchant");
            stock.SetActive(false);
            standIn=stock.AddComponent<InteractableShadyGuy>();
            standIn.items=InventoryUtility.GetRandomItemsShadyGuy(EItemRarity.Common);
            standIn.prices=standIn.items.ConvertAll(item=>MoneyUtility.GetItemPriceShadyGuy(item.rarity));
            InteractableShadyGuy.currentlyInteracting=standIn;
            UiManager.Instance.encounterWindows.AddEncounter(EEncounter.ShadyGuy);
        }
        private static string PauseControls() {
            var p = UiManager.Instance ? UiManager.Instance.pause : null;
            var output = new StringBuilder("Pause controls\n");
            if (!p || !p.isActiveAndEnabled) return output.ToString();
            var column = p.main.transform.Find("Pause and Buttons/Buttons");
            var dialog = OpenDsChoices.PauseWindow(p) as Assets.Scripts.UI.DynamicWindows.DWindowPrompt;
            void Inspect(string name, Component target) {
                if (!target || !target.gameObject.activeInHierarchy) return;
                bool visible = true, raycasts = true;
                foreach (var group in target.GetComponentsInParent<CanvasGroup>()) {
                    visible &= group.alpha > 0;
                    raycasts &= group.blocksRaycasts;
                    if (group.ignoreParentGroups) break;
                }
                output.AppendLine(string.Join("\t", name, visible ? 1 : 0, raycasts ? 1 : 0));
            }
            Inspect("actions", column);
            Inspect("inventory", p.inventory);
            Inspect("prompt", dialog);
            Inspect("map", p.map.transform);
            Inspect("options", p.options.transform);
            if (p.map.activeInHierarchy) {
                var button = p.map.GetComponentInChildren<Button>();
                if (button) {
                    var canvas = button.GetComponentInParent<Canvas>();
                    var rect = (RectTransform)button.transform;
                    var point = RectTransformUtility.WorldToScreenPoint(canvas.renderMode == RenderMode.ScreenSpaceOverlay ?
                        null : canvas.worldCamera,rect.TransformPoint(rect.rect.center));
                    output.AppendLine(string.Join("\t", "back", Mathf.RoundToInt(point.x), Screen.height-Mathf.RoundToInt(point.y)));
                }
            }
            return output.ToString();
        }
        // Geometry only. Tests click the live upper window using its normal
        // input path; this observation cannot select a tile or start a run.
        private static string SetupControls() {
            var stage = UnityEngine.Object.FindFirstObjectByType<MapSelectionUi>();
            var character = UnityEngine.Object.FindFirstObjectByType<CharacterMenu>();
            var challenges = UnityEngine.Object.FindFirstObjectByType<ChallengesUi>();
            UnityEngine.Component root = challenges ? (UnityEngine.Component)challenges : stage ? (UnityEngine.Component)stage : character;
            var output = new StringBuilder("Setup controls\n");
            var warning = UnityEngine.Object.FindFirstObjectByType<PhotosensWarning>();
            if (warning && warning.window && warning.window.activeInHierarchy && warning.btn) root = warning.window.transform;
            if (!root) return output.ToString();
            var config = stage ? stage.runConfig : challenges && challenges.mapSelectionUi ? challenges.mapSelectionUi.runConfig : null;
            if (config != null && config.mapData) output.AppendLine("state\t" + config.mapData.GetName() + "\t" +
                (config.mapTierIndex + 1) + "\t" + (config.challenge ? config.challenge.GetDisplayName() : ""));
            var menu = root.GetComponentInParent<MainMenu>();
            var viewport = menu && menu.menuCamera && menu.menuCamera.camera ? menu.menuCamera.camera.rect : new Rect(0,0,1,1);
            bool split = false;
            foreach (Transform child in root.transform)
                if (child.name == "OpenDS run setup" && child.gameObject.activeInHierarchy) split = true;
            output.AppendLine(string.Join("\t","layout",Screen.width,Screen.height,split?1:0,Mathf.RoundToInt(viewport.xMin*Screen.width)));
            var arrow = AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            if (arrow && arrow.renderer)
                output.AppendLine("native-cursor\t" + (arrow.renderer.isActiveAndEnabled ? "1" : "0"));
            foreach (var button in root.GetComponentsInChildren<Button>(false)) {
                string key = null;
                var map = button.GetComponent<MapEntry>();
                var tier = button.GetComponent<SelectionGroupToggleSingleButtonTier>();
                var hero = button.GetComponent<MyButtonCharacter>();
                var challenge = button.GetComponent<SelectionGroupToggleSingleButtonChallenge>();
                if (warning && warning.btn && warning.btn.GetButton()==button) key="warning";
                else if (challenges) {
                    if (challenge && challenge.challengeData) key = "challenge/" + challenge.challengeData.GetDisplayName();
                    else if (challenges.btn_confirm && challenges.btn_confirm.GetButton() == button) key = "done";
                } else if (stage) {
                    if (map && map.mapData) key = "map/" + map.mapData.GetName();
                    else if (tier && stage.mapStatsWindow) key = "tier/" + (Array.IndexOf(stage.mapStatsWindow.tierButtons, tier) + 1);
                    else if (stage.btnConfirm && stage.btnConfirm.GetButton() == button) key = "start";
                    else if (stage.mapStatsWindow && stage.mapStatsWindow.btnChallenges && stage.mapStatsWindow.btnChallenges.GetButton() == button) key = "challenges";
                } else if (character) {
                    if (hero && hero.characterData) key = "hero/" + hero.characterData.GetName();
                    else if (character.b_confirm && character.b_confirm.GetButton() == button) key = "confirm";
                    else if (character.b_back && character.b_back.GetButton() == button) key = "back";
                    else if (character.b_hats && character.b_hats.GetButton() == button) key = "hat";
                    else if (button.GetComponent<SkinContainer>()) key = "skin/" + button.transform.GetSiblingIndex();
                    else if (button.GetComponentInParent<HatSelectionPopupWindow>() && button.GetComponent<BackEscape>()) key = "hat-back";
                }
                for (int i=0; key==null && i<button.onClick.GetPersistentEventCount(); i++) {
                    var method=button.onClick.GetPersistentMethodName(i);
                    if (method==nameof(MainMenu.GoToCharacterSelection)) key="back";
                    if (method==nameof(ChallengesUi.SetNone)) key="none";
                    if (method==nameof(MusicSelectionUi.Flip)) key=button.name=="B_Prev" ? "music-prev" : "music-next";
                }
                if (key==null) continue;
                var canvas=button.GetComponentInParent<UnityEngine.Canvas>();
                var rect=(UnityEngine.RectTransform)button.transform;
                var camera=canvas.renderMode==UnityEngine.RenderMode.ScreenSpaceOverlay ? null : canvas.worldCamera;
                var corners = new Vector3[4]; rect.GetWorldCorners(corners);
                var lo = RectTransformUtility.WorldToScreenPoint(camera, corners[0]);
                var hi = RectTransformUtility.WorldToScreenPoint(camera, corners[2]);
                output.AppendLine(string.Join("\t","bounds",key,Mathf.RoundToInt(lo.x),Screen.height-Mathf.RoundToInt(hi.y),
                    Mathf.RoundToInt(hi.x),Screen.height-Mathf.RoundToInt(lo.y)));
                var point=UnityEngine.RectTransformUtility.WorldToScreenPoint(camera, rect.TransformPoint(rect.rect.center));
                var pointer=new PointerEventData(EventSystem.current){position=point};
                var results=new List<RaycastResult>();
                EventSystem.current.RaycastAll(pointer,results);
                bool hit=results.Count>0 && results[0].gameObject.GetComponentInParent<Button>()==button;
                output.AppendLine(string.Join("\t", "control", key.Replace("\t"," ").Replace("\n"," "),
                    UnityEngine.Mathf.RoundToInt(point.x),UnityEngine.Screen.height-UnityEngine.Mathf.RoundToInt(point.y),
                    hit ? 1 : 0, button.IsInteractable() ? 1 : 0,
                    EventSystem.current.currentSelectedGameObject==button.gameObject ? 1 : 0));
            }
            return output.ToString();
        }

        internal void Poll() {
            if(string.IsNullOrEmpty(control) || Now < nextPoll)return;
            nextPoll=Now+150;
            if(UiManager.Instance && UiManager.Instance.encounterWindows && !UiManager.Instance.encounterWindows.HasEncounter()){
                if(virtualTools){OpenBonkOfferTools.SetEnabled(false);virtualTools=false;}
                if(initialGold>=0 && MyPlayer.Instance && MyPlayer.Instance.inventory!=null){
                    UnityEngine.Debug.Log($"Studio merchant gold: {initialGold} -> {MyPlayer.Instance.inventory.goldInt}");
                    initialGold=-1;
                }
                if(standIn){
                    if(InteractableShadyGuy.currentlyInteracting==standIn)InteractableShadyGuy.currentlyInteracting=null;
                    UnityEngine.Object.Destroy(standIn.gameObject);
                }
            }
            if(pending!=null && MyPlayer.Instance && UiManager.Instance && UiManager.Instance.encounterWindows &&
               !UiManager.Instance.encounterWindows.HasEncounter()) {
                if(pending=="prepare") {
                    Microwave();
                    Report("microwave-before");pending="microwave";
                    File.WriteAllText(Path.Combine(control,"result"),UiManager.Instance.encounterWindows.HasEncounter()?"Queued microwave":"Microwave unavailable");
                } else {
                    Report(pending+"-after");pending=null;
                }
            }
            var file=Path.Combine(control,"request");
            if(!File.Exists(file))return;
            try {
                string key=File.ReadAllText(file).Trim();
                File.Delete(file);
                if(key=="pause-controls") {
                    File.WriteAllText(Path.Combine(control,"result"),PauseControls());return;
                }
                if(key=="shrine-art") {
                    var art=new OpenDsShrineArt();
                    try {
                        var report=new StringBuilder("Shrine art:");
                        var stats=new SortedSet<EStat>(EncounterUtility.upgradableStatsShrines);
                        var balance=typeof(EncounterUtility).GetField("upgradableStatsBalanceShrine",
                            System.Reflection.BindingFlags.NonPublic | System.Reflection.BindingFlags.Static);
                        stats.UnionWith((List<EStat>)balance.GetValue(null));
                        void Check(EffectStat effect) {
                            string id=OpenDsShrineArt.Key(effect);
                            var texture=id.StartsWith("shrine/",StringComparison.Ordinal) ? art.Resolve(id) : null;
                            report.Append('\n').Append(id).Append('\t').Append(texture ? texture.name
                                : id.StartsWith("mark/",StringComparison.Ordinal) ? "drawn" : "missing");
                        }
                        Check(new EffectStat {effectType=EEncounterEffect.EGold});
                        Check(new EffectStat {effectType=EEncounterEffect.EHealth});
                        foreach (var stat in stats)Check(new EffectStat {statModifier=new StatModifier {stat=stat}});
                        File.WriteAllText(Path.Combine(control,"result"),report.ToString());
                    } finally {art.Close();}
                    return;
                }
                if(key=="setup-controls") {
                    File.WriteAllText(Path.Combine(control,"result"),SetupControls());return;
                }
                if(key=="quest-ready" || key=="quest-state") {
                    var menu=UnityEngine.Object.FindFirstObjectByType<MainMenu>();
                    var save=SaveManager.Instance;
                    var data=DataManager.Instance;
                    if(!menu || !menu.tabMenu.activeInHierarchy || !save || save.progression==null || !data) {
                        File.WriteAllText(Path.Combine(control,"result"),"Open the title dashboard first.");return;
                    }
                    var progress=save.progression;
                    string state=$"Quest fixture:\t{progress.silver}\t{progress.claimedAchievements.Count}";
                    if(key=="quest-ready") {
                        foreach(var quest in data.unsortedAchievements) {
                            if(!OpenDsQuestVisibility.Listed(quest) || quest.IsClaimed() ||
                                string.IsNullOrEmpty(quest.internalName) || quest.GetSilverReward()<=0) continue;
                            if(!quest.IsCompleted())progress.CompleteAchievement(quest);
                            state+=$"\t{quest.GetSilverReward()}\t{OpenDsHeroes.Plain(quest.MenuTitle(true))}";
                            break;
                        }
                    }
                    File.WriteAllText(Path.Combine(control,"result"),state);return;
                }
                if(key=="stages-unlocked") {
                    var stage=UnityEngine.Object.FindFirstObjectByType<MapSelectionUi>();
                    if(!stage || !stage.isActiveAndEnabled || !SaveManager.Instance) {
                        File.WriteAllText(Path.Combine(control,"result"),"Open stage selection first.");return;
                    }
                    var progression=SaveManager.Instance.progression;
                    foreach(var entry in stage.GetComponentsInChildren<MapEntry>(true)) {
                        if(!entry || !entry.mapData)continue;
                        var requirement=entry.mapData.achievementRequirement;
                        if(requirement && !progression.achievements.Contains(requirement.internalName))
                            progression.achievements.Add(requirement.internalName);
                        progression.menuMeta.SetTierCompletion(entry.mapData.eMap,0);
                        entry.Set(entry.mapData);
                    }
                    stage.mapStatsWindow.RefreshTiers();
                    MapSelectionUi.A_RunConfigChanged?.Invoke(stage.runConfig);
                    File.WriteAllText(Path.Combine(control,"result"),"Stage fixture: unlocked");return;
                }
                if(key=="fresh" || key=="saved" || key=="leaderboard" || key=="progressed"){
                    var menu=UnityEngine.Object.FindFirstObjectByType<MainMenu>();
                    if(!menu || !menu.tabMenu || !menu.tabMenu.activeInHierarchy)
                        File.WriteAllText(Path.Combine(control,"result"),"Return to the title first.");
                    else {
                        if(key=="saved")menu.GoToMenu();
                        else {
                            menu.btnUnlocks.SetActive(key!="fresh");
                            menu.btnQuests.SetActive(key=="progressed");
                            menu.leaderboards.SetActive(key!="fresh");
                            menu.quickQuests.SetActive(false);
                            menu.btnShop.SetActive(false);
                        }
                        File.WriteAllText(Path.Combine(control,"result"),"Title preview: "+key);
                    }
                    return;
                }
                var ui=UiManager.Instance;
                string result="Start a run and close any open menus first.";
                if(ui && ui.encounterWindows && !ui.encounterWindows.HasEncounter() &&
                    GameManager.Instance && GameManager.Instance.IsPlaying() && !GameManager.Instance.cutscene &&
                    !LoadingScreen.isLoading && UnityEngine.Time.timeScale>0) {
                    EEncounter kind;
                    switch(key){
                        case "levelup":case "banish":kind=EEncounter.Levelup;break;
                        case "cameraonly":case "northeast":case "westnorthwest":
                            float yaw=key=="northeast"?45f:292.5f;
                            var input=MyPlayer.Instance.playerInput;
                            var direction=UnityEngine.Quaternion.Euler(0,yaw,0)*UnityEngine.Vector3.forward;
                            if(key=="cameraonly")input.SetSpawnDirection(direction,input.cameraRotation.x);
                            else typeof(PlayerRenderer).GetField("lastValidMoveDirection",
                                System.Reflection.BindingFlags.NonPublic|System.Reflection.BindingFlags.Instance)
                                .SetValue(MyPlayer.Instance.playerRenderer,direction);
                            File.WriteAllText(Path.Combine(control,"result"),"Turned to "+yaw);return;
                        case "victory":case "defeat":
                            if(key=="victory") {
                                // Exercise the final fight's separate event without
                                // granting a win directly to the journal or Android.
                                if(!MapController.IsTierFinalStage()) {
                                    File.WriteAllText(Path.Combine(control,"result"),"Use a tier-final stage for this fixture.");return;
                                }
                                FinalFightController.A_BossDefeated?.Invoke(false);
                            }
                            MyPlayer.Instance.inventory.playerHealth.KillPlayer();
                            File.WriteAllText(Path.Combine(control,"result"),"Queued "+key);return;
                        case "bench":case "crowd":case "boss":
                            if(Benchmark.Active)result="Benchmark running";
                            else {Benchmark.Begin(key);result="Queued "+key;}
                            File.WriteAllText(Path.Combine(control,"result"),result);return;
                        case "normal":kind=EEncounter.ChestNormal;break;
                        case "evil":kind=EEncounter.ChestEvil;break;
                        case "crypt":kind=EEncounter.ChestFreeCrypt;break;
                        case "ghost":kind=EEncounter.ChestGhost;break;
                        case "random":
                            var shrine=UnityEngine.Object.FindFirstObjectByType<ChargeShrine>();
                            if(!shrine){File.WriteAllText(Path.Combine(control,"result"),"No charge shrine in this stage");return;}
                            ChargeShrine.lastRewardShrine=shrine;
                            kind=EEncounter.RandomStats;break;
                        case "balance":kind=EEncounter.BalanceShrine;break;
                        case "microwave":
                            if(machine && machine.isCooking) {File.WriteAllText(Path.Combine(control,"result"),"Cooking");return;}
                            if(machine)UnityEngine.Object.Destroy(machine.gameObject);
                            machine=new UnityEngine.GameObject("Studio microwave").AddComponent<InteractableMicrowave>();
                            pending="prepare";return;
                        case "chest":case "queue":kind=EEncounter.ChestFree;break;
                        case "merchant":kind=EEncounter.ShadyGuy;break;
                        case "shrine":kind=EEncounter.Moai;break;
                        case "greed":kind=EEncounter.GreedAltar;break;
                        default:return;
                    }
                    if(key=="banish" && !OpenBonkOfferTools.Enabled){OpenBonkOfferTools.SetEnabled(true);virtualTools=true;}
                    if(key=="normal" || key=="evil" || key=="ghost" || key=="crypt"){
                        var chest=new UnityEngine.GameObject("Studio chest").AddComponent<InteractableChest>();
                        chest.chestType=key=="normal"?EChest.Normal:key=="evil"?EChest.Corrupt:key=="ghost"?EChest.Ghost:EChest.FreeCrypt;
                        MyPlayer.Instance.inventory.ChangeGold(MoneyUtility.GetChestPrice());
                        Report(key+"-before");
                        chest.Interact();
                    } else {
                        Report(key+"-before");
                        if(kind==EEncounter.ShadyGuy)Merchant();
                        else ui.encounterWindows.AddEncounter(kind);
                        if(key=="queue")ui.encounterWindows.AddEncounter(EEncounter.Levelup);
                    }
                    pending=key;
                    result="Queued "+key;
                }
                File.WriteAllText(Path.Combine(control,"result"),result);
            }catch(Exception e){
                UnityEngine.Debug.LogException(e);
                if(!(e is IOException))File.WriteAllText(Path.Combine(control,"result"),"Scenario failed: "+e.Message);
            }
        }
        public void Dispose() {closed=true;}
        readonly int fixedProfile=ReadProfile();
        static int ReadProfile()=>int.TryParse(Environment.GetEnvironmentVariable("OPENDS_STUDIO_PROFILE"),out int profile) &&
            profile>=0 && profile<=3 ? profile : -1;
        internal T Call<T>(string method,params object[] args) {
            bool online=Online;
            object value;
            switch(method) {
                case "isPresenting":value=online;break;
                case "isDrawingMap":value=online && (map&4)!=0;break;
                case "drawnSetup":value=online?ack:0;break;
                case "drawnOffer":value=online?offer:0;break;
                case "detailRequest":value=online?ticket:0;break;
                case "combatLayers":value=online?layers:0;break;
                case "takeCommand":value=online?Interlocked.Exchange(ref command,0):0;break;
                case "nextIcon":lock(gate)value=online && icons.Count>0?icons.Dequeue():null;break;
                case "performanceProfile":value=fixedProfile>=0?fixedProfile:(map>>4)&3;break;
                case "mapMode":
                    Call("overview",args);
                    value=!online || (map&1)==0?0:((bool)args[0] && (map&2)!=0?2:1|(map&8));break;
                default:throw new NotSupportedException(method);
            }
            return (T)value;
        }
        static void Text(BinaryWriter writer,string text) {
            byte[] data=Encoding.UTF8.GetBytes(text??"");writer.Write(data.Length);writer.Write(data);
        }
        static void Put(BinaryWriter w,object arg) {
            if(arg is int i)w.Write(i);
            else if(arg is float f)w.Write(f);
            else if(arg is bool b)w.Write(b);
            else if(arg is string s)Text(w,s);
            else if(arg is byte[] bytes){w.Write(bytes.Length);w.Write(bytes);}
            else if(arg is Array a){w.Write(a.Length);foreach(var v in a)Put(w,v);}
            else throw new NotSupportedException(arg?.GetType().Name);
        }
        internal void Call(string method,params object[] args) {
            if(!Online)return;
            using(var buffer=new MemoryStream())
            using(var writer=new BinaryWriter(buffer)){
                Text(writer,method);
                if(method=="submitFrame"){
                    // The readback pointer is valid for the duration of this callback only.
                    int bytes=checked((int)args[1]*(int)args[2]*4);
                    if(bytes<=0 || bytes>16777216)return;
                    for(int i=1;i<args.Length;i++)Put(writer,args[i]);
                    int offset=(int)buffer.Position;
                    // Reuse only unsent or fully written frames. The worker owns any
                    // frame it removed from latest until the socket write completes.
                    byte[] frame;
                    lock(gate) {
                        frame=latest ?? spare;
                        if(latest==null)spare=null;
                        latest=null;
                    }
                    if(frame==null || frame.Length!=offset+bytes)frame=new byte[offset+bytes];
                    Buffer.BlockCopy(buffer.GetBuffer(),0,frame,0,offset);
                    Marshal.Copy(new IntPtr((long)args[0]),frame,offset,bytes);
                    lock(gate)latest=frame;
                } else {
                    foreach(var a in args)Put(writer,a);
                    lock(gate) {
                        if(method=="resetMapFrame" || method=="endRun")latest=null;
                        if(queue.Count<128)queue.Enqueue(buffer.ToArray());
                    }
                }
            }
        }
        void Connect(){
            while(!closed){
                try {
                    using(var client=new TcpClient()){
                        client.NoDelay=true;client.ReceiveTimeout=1000;client.SendTimeout=1000;
                        client.Connect(IPAddress.Loopback,35884);
                        using(var stream=client.GetStream())
                        using(var input=new BinaryReader(stream))
                        using(var output=new BinaryWriter(stream)){
                            while(!closed){
                                byte[][] batch;
                                byte[] frame;
                                lock(gate){
                                    batch=queue.ToArray();queue.Clear();
                                    frame=latest;latest=null;
                                }
                                foreach(var msg in batch){output.Write(msg.Length);output.Write(msg);}
                                if(frame!=null){
                                    output.Write(frame.Length);output.Write(frame);
                                    lock(gate)spare=frame;
                                }
                                output.Write(0);
                                if(input.ReadInt32()!=0x53444f31)throw new IOException("Unexpected preview protocol");
                                int visible=input.ReadInt32();
                                ack=input.ReadInt32();offer=input.ReadInt32();ticket=input.ReadInt32();
                                map=input.ReadInt32();layers=input.ReadInt32();
                                int tap=input.ReadInt32();
                                int size=input.ReadInt32();
                                if(size<0 || size>4096)throw new IOException("Invalid icon key");
                                if(size>0){var key=Encoding.UTF8.GetString(input.ReadBytes(size));lock(gate)if(icons.Count<128)icons.Enqueue(key);}
                                if(visible!=0 && tap!=0)Interlocked.CompareExchange(ref command,tap,0);
                                if(visible==0)command=0;
                                Interlocked.Exchange(ref received,visible==0?0:Now);
                                Thread.Sleep(15);
                            }
                        }
                    }
                }catch(Exception e)when(e is SocketException || e is IOException || e is ObjectDisposedException){}
                finally {Interlocked.Exchange(ref received,0);command=0;lock(gate){queue.Clear();icons.Clear();latest=null;}}
                Thread.Sleep(250);
            }
        }
    }
}
#endif
