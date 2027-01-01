// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System.Text.RegularExpressions;
using Assets.Scripts.Saves___Serialization.Progression.Stats;
using Assets.Scripts.Saves___Serialization.Progression.Achievements;
using Assets.Scripts.Saves___Serialization.Progression.Unlocks;
using Assets.Scripts.UI.Localization;
using UnityEngine;

namespace OpenDS
{
    internal static class OpenDsHeroes
    {
        // The menu stores the hovered tile here even for a locked hero. Its static
        // selectedCharacter instead keeps the last character eligible for play.
        internal static MyButtonCharacter Focused(CharacterMenu menu)
        {
            if (!menu || !menu.b_confirm) return null;
            if (menu.FocusedCharacter && menu.FocusedCharacter.isActiveAndEnabled) return menu.FocusedCharacter;
            var confirm = menu.b_confirm.GetButton();
            var left = confirm ? confirm.navigation.selectOnLeft : null;
            if (!left || !left.isActiveAndEnabled || left.GetComponentInParent<CharacterMenu>() != menu) return null;
            return left.GetComponent<MyButtonCharacter>();
        }

        private static bool Valid(MyButtonCharacter tile) =>
            tile && tile.isActiveAndEnabled && tile.characterData && tile.characterData.isEnabled &&
            SaveManager.Instance && SaveManager.Instance.progression != null;

        private static readonly Regex InlineObjects = new Regex(@"<\s*(?:sprite|br)\b[^>]*>|[\uE000-\uF8FF\uFFFC]", RegexOptions.IgnoreCase);
        private static readonly Regex Tags = new Regex(@"</?[a-zA-Z#][^>]*>");
        private static readonly Regex Spaces = new Regex(@"\s+");
        internal static string Plain(string value)
        {
            if (string.IsNullOrEmpty(value)) return "";
            return Spaces.Replace(Tags.Replace(InlineObjects.Replace(value, " "), ""), " ").Trim();
        }

        private static string Name(MyButtonCharacter tile)
        {
            string name = tile.t_name ? Plain(tile.t_name.text) : "";
            return name.Length > 0 && name != "??" && name != "???" ? name : Plain(tile.characterData.GetName());
        }

        internal static Texture Icon(MyButtonCharacter tile, string source)
        {
            if (!Valid(tile)) return null;
            var data = tile.characterData;
            if (!MyAchievements.IsUnlocked(data, out _))
                return source=="hero" ? data.GetIcon() : null;
            switch (source) {
                case "hero": return data.GetIcon();
                case "weapon": return data.weapon ? data.weapon.GetIcon() : null;
                case "passive": return data.passive ? data.passive.icon : null;
                default: return null;
            }
        }

        internal static string Requirement(UnlockableBase data, string fallback)
        {
            var achievement = data.GetUnlockRequirement();
            string missing = "";
            if (achievement && !achievement.IsVisible()) return "??";
            if (achievement && !MyAchievements.IsUnlocked(achievement)) {
                missing = achievement.GetUnlockRequirement();
                if (achievement.IsTrackingStat() && achievement.targetValue > 0) {
                    float value = Mathf.Min(MyStats.GetStat(achievement.statName), achievement.targetValue);
                    missing += string.Format(" ({0:N0} / {1:N0})", value, achievement.targetValue);
                }
            }
            var prerequisite = data.GetUnlockableRequirement();
            if (prerequisite && !MyAchievements.IsPurchased(prerequisite)) {
                if (missing.Length > 0) missing += " · ";
                missing += prerequisite.IsUndiscoveredInMenus() ? "??" :
                    LocalizationUtility.GetLocalizedString("Main Menu", "BUTTON_BUY_PURCHASE", "Purchase", false)
                    + " " + prerequisite.GetUnlockableTypeDisplayString() + " - " + prerequisite.GetName();
            }
            if (string.IsNullOrWhiteSpace(missing)) missing = fallback;
            return Plain(missing);
        }

        internal static string Describe(MyButtonCharacter tile, CharacterMenu menu, out bool focused,
            out bool unlocked, out bool purchased)
        {
            focused = unlocked = purchased = false;
            if (!tile || !tile.isActiveAndEnabled || !SaveManager.Instance || SaveManager.Instance.progression == null) return "";
            focused = Focused(menu) == tile;
            var data = tile.characterData;
            if (!data || !data.isEnabled) return focused ? "???\n\n\n\n\n\n\n" : "";
            unlocked = MyAchievements.IsUnlocked(data, out string requirements);
            purchased = unlocked && MyAchievements.IsPurchased(data);
            bool hidden = !unlocked && data.IsBlackedOutInCharacterSelectionScreen();
            string name = hidden ? "??" : Name(tile);
            if (!focused) return name;

            // Always send eight fields, including empty fields for undisclosed details.
            var fields = new string[8];
            fields[0] = name;
            if (unlocked) {
                var progress = SaveManager.Instance.progression.GetCharacterProgression(data.eCharacter);
                string runs=LocalizationUtility.GetLocalizedString("Other", "RUNS", "Runs", false);
                if(progress.numRuns==1 && runs=="Runs")runs="Run";
                fields[1] = Plain(LocalizationUtility.GetLocalizedString("Other", "RANK", "Rank", false) + " "
                    + data.GetDisplayRank() + " · " + progress.numRuns + " "
                    + runs);
                if (purchased) fields[2] = Plain(data.GetDescription());
                if (data.weapon) {
                    fields[3] = Plain(data.weapon.GetName());
                    fields[4] = Plain(data.weapon.GetDescription());
                }
                if (data.passive) {
                    fields[5] = Plain(data.passive.GetName());
                    fields[6] = Plain(data.passive.GetDescription());
                }
                if (!purchased) fields[7] = Plain(data.GetPrice().ToString("N0") + " "
                    + LocalizationUtility.GetLocalizedString("Other", "SILVER", "Silver", false));
            } else if (!hidden) {
                fields[7] = Requirement(data, string.IsNullOrWhiteSpace(requirements) ? tile.cantUseCharacterReason : requirements);
            }
            return string.Join("\n", fields);
        }

        internal static string ActionLabel(CharacterMenu menu, bool shop)
        {
            var tile = Focused(menu);
            if (!Valid(tile) || !tile.canUseCharacter || !MyAchievements.IsUnlocked(tile.characterData, out _)) return "";
            bool purchased = MyAchievements.IsPurchased(tile.characterData);
            if (shop) return purchased ? "" : "View in shop";
            return purchased ? "Choose " + Name(tile) : "";
        }

        internal static string HatLabel(CharacterMenu menu)
        {
            var hats = menu.GetComponentInChildren<HatSelection>(true);
            string name = hats && hats.t_hatName ? Plain(hats.t_hatName.text) : "";
            return name.Length == 0 ? "Hats" : "Hats · " + name;
        }
    }
}
#endif
