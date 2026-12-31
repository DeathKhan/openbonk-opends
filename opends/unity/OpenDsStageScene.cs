// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using Assets.Scripts.Managers;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace OpenDS
{
    // Read the upper window's focus. Inspecting a locked map or tier must
    // never select it, change the run configuration or unlock its contents.
    internal static class OpenDsStageScene
    {
        private static string Plain(string value) => OpenDsHeroes.Plain(value);
        private static string VisibleText(TMP_Text label) =>
            label && label.isActiveAndEnabled ? Plain(label.text) : "";

        private static string Record(string value) =>
            string.IsNullOrWhiteSpace(value) || value.Trim() == "-" ? "—" : Plain(value);

        internal static string Map(MapSelectionUi stage, out Button art)
        {
            art = null;
            var config = stage.runConfig;
            var group = stage.mapSelectionGroup;
            if (config == null || !config.mapData || !group) return "";

            var focus = ButtonManager.GetCurrentButton();
            if (focus && !focus.transform.IsChildOf(stage.transform)) focus = null;
            var entry = focus ? focus.GetComponent<MapEntry>() : null;
            if (!entry) {
                var selected = group.GetButton(group.GetSelectedIndex());
                if (selected) entry = selected.GetComponent<MapEntry>();
            }
            if (!entry || !entry.mapData) return "";

            var map = entry.mapData;
            bool locked = entry.buttonScript && !entry.buttonScript.canSelect;
            string name = Plain(entry.mapData.GetName());
            string description = entry.t_description ? Plain(entry.t_description.text) : "";
            if (locked)
                return string.Join("\t", name.Length == 0 || name.StartsWith("?") ? "Locked stage" : name,
                    "Locked", description, "", "", "", "");
            art = map.icon ? entry.GetComponent<Button>() : null;

            var meta = SaveManager.Instance?.progression?.menuMeta;
            bool selectedMap = map == config.mapData;
            int tier = selectedMap ? config.mapTierIndex : meta?.GetLastSelectedTier(map.eMap) ?? 0;
            var focusTier = focus as SelectionGroupToggleSingleButtonTier;
            var tiers = stage.mapStatsWindow ? stage.mapStatsWindow.tierButtons : null;
            if (focusTier && tiers != null) {
                int index = System.Array.IndexOf(tiers, focusTier);
                if (index >= 0) tier = index;
            }
            int count = map.stages == null ? 0 : map.stages.Length;
            tier = Mathf.Clamp(tier, 0, Mathf.Max(0, count - 1));
            string tierName = "Tier " + (tier + 1);
            if (focusTier && !focusTier.canSelect)
                return string.Join("\t", Plain(map.GetName()), tierName + " · Locked", description,
                    "Complete Tier " + tier + " to open " + tierName + ".", "", "", "");

            var progress = meta?.GetMapProgress(map.eMap);
            int runs = progress?.GetNumTierRuns(tier) ?? 0;
            bool activeTier = selectedMap && config.mapTierIndex == tier;
            string setup = (tier + 1) + (tier == 0 ? " stage" : " stages");
            if (activeTier) setup += "  ·  " + config.GetFormattedSilverMultiplier() + "× silver";
            return string.Join("\t", Plain(map.GetName()), tierName + "  ·  " + runs + (runs == 1 ? " run" : " runs"),
                description, setup, Record(progress?.GetTierHighscoreString(tier)),
                Record(progress?.GetTierFastestTimeString(tier)),
                activeTier && config.challenge ? Plain(config.challenge.GetDisplayName()) : "");
        }

        internal static string Challenge(ChallengesUi window)
        {
            var stage = window.mapSelectionUi;
            var config = stage ? stage.runConfig : null;
            string context = config != null && config.mapData
                ? Plain(config.mapData.GetName()) + "  ·  Tier " + (config.mapTierIndex + 1) : "";
            string name = VisibleText(window.t_name);
            return string.Join("\t", name.Length == 0 ? "Challenges" : name, context,
                VisibleText(window.t_description), VisibleText(window.t_winCondition),
                VisibleText(window.t_silver), VisibleText(window.t_reward), VisibleText(window.t_stats),
                VisibleText(window.t_completed), VisibleText(window.t_author), VisibleText(window.t_leaderboards));
        }
    }
}
#endif
