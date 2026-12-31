// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Globalization;
using System.Reflection;
using System.Text.RegularExpressions;
using Assets.Scripts.Actors.Enemies;
using Assets.Scripts.Game.Combat.EnemyDebuffs;
using Assets.Scripts.Game.Combat.EnemySpecialAttacks;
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
    // All game objects are read on Unity's main thread. Only primitive snapshots cross JNI.
    internal sealed class OpenDsCombat
    {
        private const int EnemyLimit = 512, BossLimit = 3;
        private struct Point
        {
            internal float x, z, distance2;
        }
        private readonly Point[] nearest = new Point[EnemyLimit];
        private float[] positions = Array.Empty<float>();
        private string[] text = Array.Empty<string>();
        private int[] stats = Array.Empty<int>();
        private readonly TargetOfInterestPrefab[] bosses = new TargetOfInterestPrefab[BossLimit];
        private TargetOfInterestUi hud;
        private float nextSample, nextSearch;
        private bool sent, warned;

        internal void Clear(PanelHost host)
        {
            nextSample = 0;
            if (!sent) return;
            sent = false;
            try { host.Call("combat", Array.Empty<float>(), Array.Empty<string>(), Array.Empty<int>()); }
            catch (Exception error) { Warn(error); }
        }

        internal void Tick(PanelHost host, Transform player)
        {
            float now = Time.unscaledTime;
            if (now < nextSample) return;
            try
            {
                int layers = host.Call<int>("combatLayers") & 3;
                if (layers == 0) { Clear(host); nextSample = now + .25f; return; }
                var manager = EnemyManager.Instance;
                nextSample = now + (manager && manager.numEnemies >= 180 ? .44f : .25f);
                float[] xy = (layers & 1) != 0 && manager ? Enemies(manager, player.position) : Array.Empty<float>();
                int count = (layers & 2) != 0 ? Bosses(now) : 0;
                if (!sent && xy.Length == 0 && count == 0) return;
                host.Call("combat", xy, count == 0 ? Array.Empty<string>() : text, count == 0 ? Array.Empty<int>() : stats);
                sent = xy.Length > 0 || count > 0;
            }
            catch (Exception error)
            {
                // A partial scene or older host must never stop the normal map readback.
                Warn(error);
                Clear(host);
                nextSample = now + 3f;
            }
        }

        private void Warn(Exception error)
        {
            if (warned) return;
            warned = true;
            Debug.LogWarning("OpenDS combat layer unavailable: " + error.GetType().Name);
        }

        // The common case is a single unsorted pass. Only build a max heap when
        // the collection exceeds the wire limit, then retain the closest 512.
        private float[] Enemies(EnemyManager manager, Vector3 player)
        {
            int count = 0;
            bool heap = false;
            foreach (var pair in manager.enemies)
            {
                Enemy enemy = pair.Value;
                if (!enemy || enemy.IsDeadOrDyingNextFrame() || !enemy.isActiveAndEnabled) continue;
                Vector3 p = enemy.GetCenterPosition();
                float dx = p.x - player.x, dz = p.z - player.z;
                float distance2 = dx * dx + dz * dz;
                if (float.IsNaN(distance2) || float.IsInfinity(distance2)) continue;
                var point = new Point { x = p.x, z = p.z, distance2 = distance2 };
                if (count < EnemyLimit) { nearest[count++] = point; continue; }
                if (!heap)
                {
                    for (int i = count / 2 - 1; i >= 0; i--) Sink(i);
                    heap = true;
                }
                if (distance2 >= nearest[0].distance2) continue;
                nearest[0] = point;
                Sink(0);
            }
            if (count == 0) return Array.Empty<float>();
            if (positions.Length != count * 2) positions = new float[count * 2];
            for (int i = 0; i < count; i++)
            {
                positions[2*i] = nearest[i].x;
                positions[2*i+1] = nearest[i].z;
            }
            return positions;
        }

        private void Sink(int parent)
        {
            Point value = nearest[parent];
            while (parent < EnemyLimit / 2)
            {
                int child = 2 * parent + 1;
                if (child + 1 < EnemyLimit && nearest[child+1].distance2 > nearest[child].distance2) child++;
                if (nearest[child].distance2 <= value.distance2) break;
                nearest[parent] = nearest[child];
                parent = child;
            }
            nearest[parent] = value;
        }

        private static readonly Regex Tags = new Regex("</?[a-zA-Z][^>]*>");
        private static string Plain(string value) => Tags.Replace(value ?? "", "").Trim();
        private static int Fill(UnityEngine.UI.RawImage bar)
        {
            if (!bar || !bar.isActiveAndEnabled) return 0;
            float ratio = bar.transform.localScale.x;
            return ratio > 0 ? Mathf.RoundToInt(Mathf.Min(1f, ratio) * 1000f) : 0;
        }

        // The TMP field normally contains only shield and broken-shield sprites.
        private static string Armor(string source)
        {
            if (string.IsNullOrEmpty(source)) return "";
            int whole = 0, total = 0;
            for (int i = 0; (i = source.IndexOf("<sprite name=Shield", i, StringComparison.Ordinal)) >= 0; i++)
            {
                int end = i + "<sprite name=Shield".Length;
                if (end < source.Length && source[end] == '>') whole++;
                total++;
            }
            return total == 0 ? Plain(source) : whole + "/" + total;
        }

        private int Bosses(float now)
        {
            if (!hud && now >= nextSearch)
            {
                nextSearch = now + 2f;
                hud = UnityEngine.Object.FindFirstObjectByType<TargetOfInterestUi>();
            }
            if (!hud || !hud.isActiveAndEnabled || hud.prefabs == null) return 0;
            int count = 0;
            foreach (var row in hud.prefabs)
            {
                if (!row || !row.isActiveAndEnabled || !row.hpBar || !row.hpBar.isActiveAndEnabled ||
                    (row.canvasGroup && row.canvasGroup.alpha <= 0f) || !row.t_name || !row.t_hp ||
                    string.IsNullOrEmpty(row.t_name.text)) continue;
                bosses[count++] = row;
                if (count == BossLimit) break;
            }
            if (count == 0) return 0;
            if (text.Length != count * 4) { text = new string[count * 4]; stats = new int[count * 4]; }
            for (int n = 0; n < count; n++)
            {
                var row = bosses[n];
                bosses[n] = null;
                int i = n * 4;
                text[i] = Plain(row.t_name.text);
                text[i+1] = Plain(row.t_hp.text);
                text[i+2] = row.t_armor && row.t_armor.isActiveAndEnabled ? Armor(row.t_armor.text) : "";
                text[i+3] = Note(row);
                stats[i] = Fill(row.hpBar);
                stats[i+1] = Mathf.Min(stats[i], Fill(row.bloodmark));
                stats[i+2] = Mathf.Min(stats[i] - stats[i+1], Fill(row.poison));
                Color32 c = row.hpBar.color;
                stats[i+3] = (c.a << 24) | (c.r << 16) | (c.g << 8) | c.b;
            }
            return count;
        }

        // Attack timing is optional. Losing a private field in another game build
        // must not remove health bars or enemy samples.
        private const BindingFlags Hidden = BindingFlags.NonPublic | BindingFlags.Instance;
        private static readonly FieldInfo Owner = typeof(TargetOfInterestPrefab).GetField("enemy", Hidden);
        private static readonly FieldInfo Controller = typeof(Enemy).GetField("specialAttackController", Hidden);
        private static readonly FieldInfo Active = typeof(SpecialAttackController).GetField("isAttacking", Hidden);
        private static readonly FieldInfo End = typeof(SpecialAttackController).GetField("attackOverAtTime", Hidden);
        private static readonly FieldInfo Attack = typeof(SpecialAttackController).GetField("currentAttack", Hidden);
        private static string Timer(string label, float seconds) =>
            label + " " + (Mathf.Ceil(seconds * 10f) / 10f).ToString("0.0", CultureInfo.InvariantCulture) + "s";

        private static string Note(TargetOfInterestPrefab row)
        {
            try
            {
                var enemy = Owner?.GetValue(row) as Enemy;
                if (!enemy) return "";
                object controller = Controller?.GetValue(enemy);
                if (controller != null && Active?.GetValue(controller) is bool active && active &&
                    Attack?.GetValue(controller) is EnemySpecialAttack attack && End?.GetValue(controller) is float end)
                {
                    float remaining = end - attack.endLag - MyTime.time;
                    if (remaining > 0 && !float.IsInfinity(remaining)) return Timer("Attack", remaining);
                }
                if (enemy.debuffs.TryGetValue(EDebuff.Freeze, out var freeze) && freeze.ticksLeft > 0)
                    return Timer("Frozen", (float)freeze.ticksLeft / DebuffUtility.debuffTicksPerSecond);
                if (enemy.debuffs.TryGetValue(EDebuff.Stun, out var stun) && stun.ticksLeft > 0)
                    return Timer("Stunned", (float)stun.ticksLeft / DebuffUtility.debuffTicksPerSecond);
            }
            catch (Exception) { /* The optional attack state may disappear between builds. */ }
            return "";
        }
    }
}
#endif
