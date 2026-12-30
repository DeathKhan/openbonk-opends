// SPDX-License-Identifier: GPL-3.0-or-later
#if UNITY_ANDROID && !UNITY_EDITOR
using System;
using System.Runtime.InteropServices;
using System.Text;
using Assets.Scripts.Actors.Player;
using Assets.Scripts.Inventory__Items__Pickups.Chests;
using Assets.Scripts.Managers;
using UnityEngine;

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
        private readonly Target[] targets = new Target[12];
        private readonly string[] labels = new string[256];
        private readonly StringBuilder text = new StringBuilder(512);
        private FullMap map;
        private BaseInteractable[] objects;
        private float nextScan;
        private static readonly string[] Directions = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

        internal string Nearby(MyPlayer player, Camera camera)
        {
            if (!map) { map = UnityEngine.Object.FindFirstObjectByType<FullMap>(); objects = null; }
            float world = map ? map.CopyExploration(fog) : 0;
            if (world <= 0) return "Map unavailable";
            if (objects == null || Time.unscaledTime >= nextScan)
            {
                objects = UnityEngine.Object.FindObjectsByType<BaseInteractable>(FindObjectsSortMode.None);
                nextScan = Time.unscaledTime + 3;
            }
            int count = 0;
            foreach (var item in objects)
            {
                if (!item || !item.isActiveAndEnabled || !item.CanInteract()) continue;
                string label;
                if (item is InteractableChest chest)
                {
                    if (!chest.icon || !chest.icon.gameObject.activeInHierarchy || chest.isInCrypt) continue;
                    label = "Chest";
                }
                else
                {
                    string kind = item.GetType().Name;
                    if (kind.Contains("Shrine")) label = "Shrine";
                    else if (kind.Contains("Merchant")) label = "Merchant";
                    else if (kind.Contains("Portal")) label = "Portal";
                    else continue;
                }
                Vector3 pos = item.transform.position;
                labels[count] = label;
                points[count] = new Point { x = pos.x, z = pos.z, id = count };
                if (++count == points.Length) break;
            }
            Vector3 here = player.transform.position;
            int size = opends_survey(fog, 64, world, here.x, here.z, camera.transform.eulerAngles.y,
                points, count, targets, targets.Length);
            if (size <= 0) return "No landmarks discovered nearby";
            text.Clear();
            for (int i = 0; i < size; i++)
            {
                Target t = targets[i];
                text.Append(Directions[Mathf.RoundToInt(t.bearing / 45f) & 7]).Append("    ")
                    .Append(labels[t.id]).Append("    ").Append(Mathf.RoundToInt(t.distance)).AppendLine(" m");
            }
            return text.ToString();
        }

        internal static string Summary(PlayerInventory inv)
        {
            var hp = inv.playerHealth;
            var config = MapController.runConfig;
            string stage = config?.mapData == null ? "" : config.mapData.eMap + "    Tier " + (config.mapTierIndex + 1) + "\n";
            return stage + "Level " + inv.GetCharacterLevel() + "    Gold " + inv.goldInt +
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
