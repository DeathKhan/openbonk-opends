// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Runtime.InteropServices;
using System.Text;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Inventory__Items__Pickups.Chests;
using Assets.Scripts.Inventory__Items__Pickups.GoldAndMoney;
using EItem = Assets.Scripts.Inventory__Items__Pickups.Items.EItem;
using EChest = Assets.Scripts.Inventory__Items__Pickups.Interactables.EChest;
using Assets.Scripts.Managers;
using Assets.Scripts.Utility;
using UnityEngine;

#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif
namespace OpenDS
{
    internal sealed class OpenDsSurvey
    {
        [StructLayout(LayoutKind.Sequential)]
        private struct Point { internal float x, z; internal int id; }
        [StructLayout(LayoutKind.Sequential)]
        private struct Target { internal float distance, bearing; internal int id; }
        [DllImport("opends")] private static extern int opends_survey(
            [In] byte[] fog, int side, float world, float x, float z, float heading,
            [In] Point[] points, int count, [Out] Target[] targets, int capacity);

        private readonly byte[] fog = new byte[64 * 64];
        private readonly Point[] points = new Point[256];
        private readonly Target[] targets = new Target[256];
        private readonly string[] labels = new string[256];
        private readonly int[] sources = new int[256];
        private float characterHeading;
        private int[] ids = Array.Empty<int>();
        private float[] coordinates = Array.Empty<float>();
        private string[] names = Array.Empty<string>();
        private readonly StringBuilder text = new StringBuilder(512);
        private FullMap map;
        // The full map defines the stage bounds even when its original UI is closed.
        internal Camera OverviewCamera
        {
            get {
                if (!map || lastMap != map.GetInstanceID() || lastWorld <= 0) return null;
                Camera c = map.mapCamera;
                return c && c.orthographic && c.orthographicSize>0 ? c : null;
            }
        }
        internal bool StageLive
        {
            get {
                var c = OverviewCamera;
                if (!c || !c.isActiveAndEnabled) return false;
                var texture = c.targetTexture;
                return texture && texture.IsCreated() && texture.width == texture.height &&
                    texture.width > 0 && texture.width <= 2048;
            }
        }
        private readonly byte[] previousFog = new byte[64*64];
        private int lastMap;
        private float lastWorld;
        private BaseInteractable[] objects;
        private float nextScan;
        private static readonly string[] Directions = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

        internal string Nearby(MyPlayer player, Camera camera, PanelHost host)
        {
            if (!map) { map = UnityEngine.Object.FindFirstObjectByType<FullMap>(); objects = null; }
            float world = map ? map.CopyExploration(fog) : 0;
            if (world <= 0)
            {
                lastWorld = 0;
                host.Call("landmarks", 0, 0f, 0f, 1f, 0f, Array.Empty<int>(), Array.Empty<float>(), Array.Empty<string>());
                return "Map unavailable";
            }
            int level = map.GetInstanceID();
            bool changed = level != lastMap || lastWorld != world;
            for (int i=0; !changed && i<fog.Length; i++) changed = fog[i] != previousFog[i];
            if (changed) {
                lastMap=level; lastWorld=world;
                Buffer.BlockCopy(fog,0,previousFog,0,fog.Length);
                host.Call("exploration",level,world,fog);
            }
            if (objects == null || Time.unscaledTime >= nextScan)
            {
                objects = UnityEngine.Object.FindObjectsByType<BaseInteractable>(FindObjectsSortMode.None);
                nextScan = Time.unscaledTime + 3;
            }
            Vector3 here = player.transform.position;
            int count = 0;
            for (int index=0; index<objects.Length; index++)
            {
                var item=objects[index];
                // Charge shrines trigger by proximity and always reject manual interaction.
                if (!item || !item.isActiveAndEnabled || (!(item is ChargeShrine) && !item.CanInteract())) continue;
                string label;
                if (item is InteractableChest chest)
                {
                    if (!chest.icon || !chest.icon.gameObject.activeInHierarchy || chest.isInCrypt || chest.chestType == EChest.FreeCrypt) continue;
                    label = chest.chestType == EChest.Free ? "Chest · Free" :
                        chest.chestType == EChest.Ghost ? "Chest · Ghost" :
                        chest.chestType == EChest.Corrupt ? "Chest · Corrupt" : "Chest";
                }
                else
                {
                    if (item is InteractableMicrowave microwave && microwave.minimapIcon && microwave.minimapIcon.activeInHierarchy) label = "Microwave";
                    else if (item is InteractableCoffin coffin && coffin.minimapIcon && coffin.minimapIcon.activeInHierarchy) label = "Coffin";
                    else if (item is InteractableShrineChallenge challenge && Visible(challenge.minimapIcon)) label = "Shrine · Challenge";
                    else if (item is InteractableShrineBalance balance && Visible(balance.minimapIcon)) label = "Shrine · Balance";
                    else if (item is InteractableShrineMoai moai && Visible(moai.minimapIcon)) label = "Shrine · Moai";
                    else if (item is InteractableShrineGreed greed && Visible(greed.minimapIcon)) label = "Shrine · Greed";
                    else if (item is InteractableShrineCursed cursed && Visible(cursed.minimapIcon)) label = "Shrine · Cursed";
                    else if (item is InteractableShrineMagnet magnet && Visible(magnet.minimapIcon)) label = "Shrine · Magnet";
                    else if (item is ChargeShrine charge && Visible(charge.minimapIcon)) label = "Shrine · Charge";
                    else if (item is InteractableShadyGuy) {
                        Vector3 d = item.transform.position - here;
                        if (d.x*d.x+d.z*d.z > 35*35) continue;
                        label = "Merchant";
                    }
                    else if (item is InteractablePortalFinal) label = "Portal · Final";
                    else if (item is InteractablePortal) label = "Portal";
                    else if (item is InteractableCrypt) label = "Crypt";
                    else if (item is InteractableBossSpawnerFinal) label = "Boss · Final";
                    else if (item is InteractableBossSpawner boss && Visible(boss.minimapIcon)) label = "Boss";
                    else continue;
                }
                Vector3 pos = item.transform.position;
                labels[count] = label;
                sources[count] = index;
                points[count] = new Point { x = pos.x, z = pos.z, id = count };
                if (++count == points.Length) break;
            }
            // Match the map's character-facing heading even when the camera moves independently.
            Vector3 forward = player.playerRenderer ? player.playerRenderer.transform.forward : player.transform.forward;
            if (forward.x*forward.x + forward.z*forward.z > .0001f)
                characterHeading = Mathf.Atan2(forward.x,forward.z)*Mathf.Rad2Deg;
            int size = opends_survey(fog, 64, world, here.x, here.z, characterHeading,
                points, count, targets, targets.Length);
            size = Mathf.Max(size, 0);
            if (ids.Length != size)
            {
                ids = new int[size]; names = new string[size]; coordinates = new float[2 * size];
            }
            string paidChest = null;
            for (int i = 0; i < size; i++)
            {
                int n = targets[i].id;
                var item=objects[sources[n]];
                ids[i] = item.GetInstanceID();
                string name=labels[n];
                // Only inspect the economy for explored locations. Chest type, not
                // presentation text, determines whether this purchase costs gold.
                if (item is InteractableChest chest && chest.chestType!=EChest.Free && chest.chestType!=EChest.FreeCrypt) {
                    if (paidChest==null) paidChest=Price(MoneyUtility.GetChestPrice(),player.inventory.gold);
                    name+=paidChest;
                } else if (item is InteractableMicrowave microwave) {
                    // The game's Take prompt omits the gold sprite when collection is free.
                    string prompt=microwave.GetInteractString();
                    name+=prompt!=null && prompt.Contains("<sprite name=gold>")
                        ? Price(microwave.GetPrice(),player.inventory.gold) : " · Collect";
                } else if (item is InteractableCrypt && player.inventory.itemInventory!=null) {
                    int keys=player.inventory.itemInventory.GetAmount(EItem.CryptKey);
                    name+=keys>=4 ? " · Open" : " · "+keys+"/4 keys";
                }
                names[i]=name;
                coordinates[2*i] = points[n].x;
                coordinates[2*i+1] = points[n].z;
            }
            host.Call("landmarks", map.GetInstanceID(), here.x, here.z, camera.orthographicSize,
                characterHeading, ids, coordinates, names);
            if (size == 0) return "No landmarks discovered nearby";
            text.Clear();
            for (int i = 0; i < Math.Min(12, size); i++)
            {
                Target t = targets[i];
                text.Append(Directions[Mathf.RoundToInt(t.bearing / 45f) & 7]).Append("    ")
                    .Append(names[i]).Append("    ").Append(Mathf.RoundToInt(t.distance)).AppendLine(" m");
            }
            return text.ToString();
        }

        private static string Price(int price, float gold)
        {
            if (price<=0) return price==0 ? " · Free" : "";
            string cost=" · "+price+" gold";
            return price>gold ? cost+" · Need "+Mathf.CeilToInt(price-gold)+" more" : cost;
        }

        private static bool Visible(GameObject icon) => icon && icon.activeInHierarchy;

        internal static string Summary(PlayerInventory inv)
        {
            var hp = inv.playerHealth;
            var config = MapController.runConfig;
            string stage = config?.mapData == null ? "" : config.mapData.eMap + "    Tier " + (config.mapTierIndex + 1) + "\n";
            int seconds = Mathf.Max(0, Mathf.FloorToInt(MyTime.runTimer));
            return stage + (seconds/60) + ":" + (seconds%60).ToString("D2") + "    Level " + inv.GetCharacterLevel() + "    Gold " + inv.goldInt +
                (hp == null ? "" : "\nHealth " + hp.hp + " / " + hp.maxHp) +
                "\nRefreshes " + inv.refreshes + "    Skips " + inv.skips + "    Banishes " + inv.banishes;
        }

        internal string Gear(PlayerInventory inv)
        {
            text.Clear();
            if (inv.weaponInventory != null)
                foreach (var pair in inv.weaponInventory.weapons)
                    if (pair.Value != null) text.Append(pair.Key).Append("    Lv ").AppendLine(pair.Value.level.ToString());
            if (inv.tomeInventory != null)
                foreach (var pair in inv.tomeInventory.tomeLevels)
                    text.Append(pair.Key).Append("    Lv ").AppendLine(pair.Value.ToString());
            if (inv.itemInventory != null)
                foreach (var pair in inv.itemInventory.items)
                    if (pair.Value != null) text.Append(pair.Key).Append("    ×").AppendLine(pair.Value.amount.ToString());
            return text.Length == 0 ? "No equipment yet" : text.ToString();
        }
    }
}
#endif
