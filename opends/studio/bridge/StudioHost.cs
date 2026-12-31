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
using System.Net;
using System.Net.Sockets;
using System.Text;
using System.Threading;
using System.Collections.Generic;
using System.Runtime.InteropServices;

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
