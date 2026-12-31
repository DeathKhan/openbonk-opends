// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using Assets.Scripts.Inventory__Items__Pickups.Items;
using Assets.Scripts.Managers;
using Assets.Scripts.Menu.Shop;
using Assets.Scripts.UI.InGame.Rewards;
using Assets.Scripts.UI.InGame.Rewards.Effects;
using TMPro;
using UnityEngine;
using UnityEngine.SceneManagement;

namespace OpenDS
{
    internal sealed class OpenDsShrineArt
    {
        internal static string Key(EffectStat effect)
        {
            if (effect.effectType == EEncounterEffect.EGold) return "shrine/gold";
            if (effect.effectType == EEncounterEffect.EHealth) return "shrine/health";
            if (effect.statModifier == null) return "";
            switch (effect.statModifier.stat) {
                case EStat.FallDamageReduction: return "mark/landing";
                case EStat.ExtraJumps: return "mark/doublejump";
                case EStat.EliteDamageMultiplier: return "mark/elitestrike";
                case EStat.PowerupBoostMultiplier: return "mark/powerboost";
                case EStat.PowerupChance: return "mark/powerchance";
                default: return "shrine/" + effect.statModifier.stat;
            }
        }

        private readonly Dictionary<string, RenderTexture> glyphs = new Dictionary<string, RenderTexture>();
        private Texture heart, crown;
        private int hudScene = -1;

        // Currency in the game's reward text is an inline sprite on a shared atlas.
        private Texture Glyph(string name, uint character)
        {
            if (glyphs.TryGetValue(name, out var cached) && cached) return cached;
            var atlas = Resources.Load<TMP_SpriteAsset>("sprite assets/EmojiOne");
            if (!atlas) atlas = TMP_Settings.defaultSpriteAsset;
            if (!atlas || !atlas.spriteSheet) return null;
            int index = atlas.GetSpriteIndexFromName(name);
            // Some Unity exports keep the original character IDs but restore the
            // legacy emoji names. Resolve those IDs only on the game's own sheet.
            if (index < 0 && atlas.spriteSheet.name == "psd_EmojiOne")
                index = atlas.GetSpriteIndexFromUnicode(character);
            if (index < 0) return null;
            var glyph = atlas.spriteCharacterTable[index].glyph;
            if (glyph == null) return null;
            var r = glyph.glyphRect;
            if (r.width <= 0 || r.height <= 0) return null;
            var sheet = atlas.spriteSheet;
            var tile = new RenderTexture(64, 64, 0, RenderTextureFormat.ARGB32) {
                name = "OpenDS inline " + name, filterMode = FilterMode.Point
            };
            var previous = RenderTexture.active;
            try {
                Graphics.Blit(sheet, tile, new Vector2((float)r.width/sheet.width, (float)r.height/sheet.height),
                    new Vector2((float)r.x/sheet.width, (float)r.y/sheet.height));
                glyphs[name] = tile;
                return tile;
            } catch {
                UnityEngine.Object.Destroy(tile);
                throw;
            } finally { RenderTexture.active = previous; }
        }

        private Texture Hud(bool health)
        {
            int scene = SceneManager.GetActiveScene().handle;
            if (hudScene != scene) {
                hudScene = scene;
                heart = crown = null;
                foreach (var texture in Resources.FindObjectsOfTypeAll<Texture2D>()) {
                    if (texture.name == "Heart") heart = texture;
                    else if (texture.name == "Elite") crown = texture;
                    if (heart && crown) break;
                }
            }
            return health ? heart : crown;
        }

        internal Texture Resolve(string key)
        {
            if (key == "shrine/gold") return Glyph("gold", 0x1F60A);
            if (key == "shrine/health") return Hud(true);
            if (key == "shrine/Difficulty") return Glyph("skull", 0x1F604);
            if (key == "shrine/EliteSpawnIncrease") return Hud(false);
            if (key == "shrine/CritDamage") return IconManager.Instance ? IconManager.Instance.bullseyeIcon : null;
            var data = DataManager.Instance;
            if (!data || !Enum.TryParse(key.Substring("shrine/".Length), out EStat stat)) return null;
            if (stat == EStat.JumpHeight)
                return data.TryGetItem(EItem.Feathers, out var feathers) && feathers ? feathers.GetIcon() : null;
            if (data.unsortedTomes != null) foreach (var tome in data.unsortedTomes) {
                if (tome && tome.isEnabled && tome.statModifier != null && tome.statModifier.stat == stat
                    && tome.statModifier.modification != 0f && tome.icon) return tome.icon;
            }
            return null;
        }

        internal void Close()
        {
            foreach (var tile in glyphs.Values) if (tile) UnityEngine.Object.Destroy(tile);
            glyphs.Clear();
        }
    }
}
#endif
