// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using Assets.Scripts.Managers;
using Assets.Scripts.UI.DynamicWindows;
using Assets.Scripts.UI.Localization;
using Assets.Scripts.UI.InGame.Rewards.Effects;
using UnityEngine;
using Assets.Scripts.Actors.Player;
using UnityEngine.UI;
using UnityEngine.EventSystems;
using TMPro;
using Assets.Scripts.Menu.Shop;
using Assets.Scripts.Saves___Serialization.Progression.Achievements;
using Assets.Scripts.Saves___Serialization.Progression.Stats;
using Assets.Scripts.Saves___Serialization.Progression.Unlocks;
using Assets.Scripts._Data.Tomes;
using Assets.Scripts.Inventory__Items__Pickups;
using Assets.Scripts.Inventory__Items__Pickups.Progression;

namespace OpenDS
{
    // The active scene owns the actions. Only the emitted, still-current token can submit a choice.
    internal sealed class OpenDsChoices
    {
        private enum Kind { Action, Upgrade, Character, Stage, Tier, Utility, Encounter, Locked, CurrentStage, CurrentTier, Start,
            CurrentCharacter = 11, LockedCharacter = 12, CurrentLockedCharacter = 13, PurchasableCharacter = 14,
            CurrentPurchasableCharacter = 15, CharacterShop = 16, Hats = 17, ChooseCharacter = 18,
            Banish = 19, CancelBanish, BanishTarget, CannotBanish, DisabledTool, Buy, CannotBuy,
            ChestBanish, CharacterBack, ShopBuy, ShopRefund, LockedStage, LockedTier,
            Play = 32, Quests, UnlockEntry, FocusedUnlock, UnlockTab, FocusedUnlockTab, UnlockBuy, MenuBack, ChestOpen, ChestTake, ChestLeave, Leaderboard, Microwave, MicrowaveLocked, LeaveReward, Decline, EncounterLocked, Locale=60, SelectedLocale, CloseLanguage, Category=63, ActiveCategory, Objective, Claimable, Claimed, SortQuests, CloseQuests, ShopEntry=70, OpenShop=72, OpenUnlocks, DashboardClaim, SetupDetails=79, SetupDetailsWithArt=80,
            PauseResume, PauseMap, PauseSettings, PauseRestart, PauseExit, PauseMapBack, PauseAccept, PauseCancel }
        private struct Choice
        {
            internal Button button;
            internal MyAchievement quest;
            internal Kind kind;
            internal string label;
            internal int id;
        }
        private readonly List<Choice> shown = new List<Choice>();
        private readonly List<Choice> next = new List<Choice>();
        private readonly List<Button> children = new List<Button>();
        private readonly List<RaycastResult> hits = new List<RaycastResult>();
        private int serial = 4;
        private Component panel;
        private static MainMenu main;
        internal static MainMenu TitleMenu => main;
        private static UnlocksFooter unlocks;
        internal static LeaderboardUiNew Board {
            get {
                if (!main || !main.tabMenu || !main.tabMenu.activeInHierarchy || !main.leaderboards ||
                    !main.leaderboards.activeInHierarchy) return null;
                return main.leaderboards.GetComponentInChildren<LeaderboardUiNew>();
            }
        }
        private static bool InUnlocks => main && main.tabUnlocks && main.tabUnlocks.activeInHierarchy;
        internal bool InUnlocksMenu => InUnlocks;
        internal static GameObject ActiveUnlocks => InUnlocks ? main.tabUnlocks : null;
        private static ShopWindow shopWindow;
        internal static ShopWindow ActiveShop {
            get {
                if(!main || !main.tabShop || !main.tabShop.activeInHierarchy)return null;
                if(!shopWindow || !shopWindow.isActiveAndEnabled)shopWindow=main.tabShop.GetComponentInChildren<ShopWindow>();
                return shopWindow;
            }
        }
        private readonly List<MyButtonShop> products=new List<MyButtonShop>();
        private static bool HasParent(Button b, GameObject root) => root && b.transform.IsChildOf(root.transform);
        private static UnlockContainer GridEntry(Button b)
        {
            var my = b.GetComponent<MyButtonUnlock>();
            var entry = my && my.unlockContainer ? my.unlockContainer : b.GetComponent<UnlockContainer>();
            if (!entry || !entry.unlockable || entry.fullGameOnly || entry.visualsOnlyNoButton ||
                (unlocks && entry == unlocks.unlockContainer)) return null;
            return entry;
        }
        private static string UnlockText(UnlockContainer tile, bool selected)
        {
            var item = tile.unlockable;
            if (!tile.isUnlocked && item.IsUndiscoveredInMenus()) return "??\nLocked";
            string title = item.GetName();
            string state = !tile.isUnlocked ? "Locked" : tile.isPurchased ? "Owned" :
                item.GetPrice().ToString("N0") + " silver";
            string text = "";
            if (tile.isUnlocked && tile.isPurchased)
            {
                text = OpenDsHeroes.Plain(item.GetDescription());
            }
            else if (!tile.fullGameOnly)
            {
                var ach = item.GetUnlockRequirement();
                if (ach != null)
                {
                    string req = OpenDsHeroes.Plain(ach.GetUnlockRequirement());
                    if (req.Length > 0)
                    {
                        if (!tile.isUnlocked && ach.IsTrackingStat())
                        {
                            float value = MyStats.GetStat(ach.statName);
                            req += "  (" + string.Format("{0:N0} / {1:N0}", Mathf.Min(value, ach.targetValue), ach.targetValue) + ")";
                        }
                        text = req;
                    }
                }
                var reqUnlock = item.GetUnlockableRequirement();
                if (reqUnlock != null)
                {
                    string buyReq = OpenDsHeroes.Plain(
                        LocalizationUtility.GetLocalizedString("Main Menu", "BUTTON_BUY_PURCHASE") + ": " +
                        reqUnlock.GetUnlockableTypeDisplayString() + " - " + reqUnlock.GetName());
                    if (buyReq.Length > 0) text = text.Length > 0 ? text + "\n" + buyReq : buyReq;
                }
            }
            return title + "\n" + state + (text.Length > 0 ? "\n" + text : "");
        }

        private EventSystem events;
        private PointerEventData pointer;
        internal int[] Tokens { get; private set; } = Array.Empty<int>();
        // One record per command, in the same revision as its icon and action.
        // Fields: catalog ID, current level or stack, then shared stat and gear pairs.
        internal string[] OfferInfo { get; private set; } = Array.Empty<string>();
        private static string RunContext(MyPlayer player)
        {
            var inv=player.inventory;
            var owned=new List<string>();
            var available=new List<string>();
            int weapons=0, tomes=0;
            foreach(var pair in inv.weaponInventory.weapons) if(pair.Value!=null) {
                owned.Add("weapon/"+pair.Key); weapons++;
            }
            foreach(var pair in inv.tomeInventory.tomeLevels) if(pair.Value>0) {
                owned.Add("tome/"+pair.Key); tomes++;
            }
            foreach(var pair in inv.itemInventory.items) if(pair.Value!=null && pair.Value.amount>0)
                owned.Add("item/"+pair.Key);
            foreach(var w in UnlockUtility.GetAvailableWeapons()) if(w) available.Add("weapon/"+w.eWeapon);
            foreach(var t in UnlockUtility.GetAvailableTomes()) if(t) available.Add("tome/"+t.eTome);
            return player.character+"\t"+Math.Max(0,InventoryUtility.GetNumAvailableWeaponSlots()-weapons)+
                "\t"+Math.Max(0,InventoryUtility.GetNumAvailableTomeSlots()-tomes)+"\n"+
                string.Join(" ",owned)+"\n"+string.Join(" ",available);
        }
        private static string ContextFor(Button button,ref string runContext)
        {
            if (!button || !button.TryGetComponent<UpgradeButton>(out var offer)) return "";
            var entry=offer.PanelEntry;
            if (!entry) return "";
            var player=MyPlayer.Instance;
            var inv=player ? player.inventory : null;
            var data=DataManager.Instance;
            if (inv==null || !data) return "";
            var facts=new List<string>();
            var stats=new HashSet<EStat>();
            string category;
            int level=0;
            if (entry is WeaponData weapon) {
                category="weapon";
                if(inv.weaponInventory!=null && inv.weaponInventory.weapons.TryGetValue(weapon.eWeapon,out var held) && held!=null)
                    level=held.level;
                // Only the modifiers already rolled by Unity. Never generate an offer here.
                var mods=level>0 ? offer.PanelModifiers : weapon.upgradeData ? weapon.upgradeData.upgradeModifiers : null;
                if(mods!=null)foreach(var mod in mods)if(mod!=null)stats.Add(mod.stat);
            } else if (entry is TomeData tome) {
                category="tome";
                if(inv.tomeInventory!=null)inv.tomeInventory.tomeLevels.TryGetValue(tome.eTome,out level);
                if (SingleStat(tome)) stats.Add(tome.statModifier.stat);
            } else if (entry is ItemData item) {
                category="item";
                if(inv.itemInventory!=null && inv.itemInventory.items.TryGetValue(item.eItem,out var held) && held!=null) {
                    level=held.amount;
                    if(held.statModifiers!=null)stats.UnionWith(held.statModifiers.Keys);
                }
            } else return "";
            facts.Add(category+"/"+entry.GetInternalName());
            facts.Add(level>0 ? level.ToString() : "");
            // Share one immutable inventory snapshot across the entire roll.
            if(runContext==null)runContext=RunContext(player);
            string context="\n"+runContext+"\n"+string.Join(" ",stats);
            if(stats.Count==0)return string.Join("\t",facts)+context;
            var seen=new HashSet<string>();
            void Match(UnlockableBase other,EStat stat) {
                if(!other || other==entry || !stats.Contains(stat))return;
                string name=other.GetName();
                if(string.IsNullOrWhiteSpace(name) || !seen.Add(name))return;
                var label=LocalizationUtility.GetStatName(stat);
                if(string.IsNullOrWhiteSpace(label) || label.StartsWith("LOCALIZATION ERROR"))return;
                facts.Add(label.Replace('\t',' ')); facts.Add(name.Replace('\t',' '));
            }
            if(inv.tomeInventory!=null)foreach(var pair in inv.tomeInventory.tomeLevels) {
                if(pair.Value<=0)continue;
                var other=data.GetTome(pair.Key);
                if(SingleStat(other)) Match(other,other.statModifier.stat);
            }
            if(inv.weaponInventory!=null)foreach(var pair in inv.weaponInventory.weapons) {
                if(pair.Value==null)continue;
                var other=data.GetWeapon(pair.Key);
                if(!other || !other.upgradeData || other.upgradeData.upgradeModifiers==null)continue;
                foreach(var mod in other.upgradeData.upgradeModifiers)if(mod!=null)Match(other,mod.stat);
            }
            if(inv.itemInventory!=null)foreach(var pair in inv.itemInventory.items) {
                if(pair.Value==null || pair.Value.amount<=0 || pair.Value.statModifiers==null ||
                    !data.TryGetItem(pair.Key,out var other))continue;
                foreach(var stat in pair.Value.statModifiers.Keys)Match(other,stat);
            }
            return string.Join("\t",facts)+context;
        }
        private static bool SingleStat(TomeData tome) => tome && tome.statModifier!=null &&
            tome.eTome!=ETome.Chaos && tome.eTome!=ETome.Balance && tome.eTome!=ETome.Gambler && tome.eTome!=ETome.Hoarder;

        internal int[] Colors { get; private set; } = Array.Empty<int>();
        private static int OpaqueColor(Color32 color) =>
            unchecked((int)0xff000000) | color.r << 16 | color.g << 8 | color.b;

        internal readonly HashSet<string> ShrineIcons = new HashSet<string>();

        private string ShrineInfo(Choice choice, out int color)
        {
            color=0;
            var button=choice.button.GetComponentInParent<EncounterButton>();
            var owner=button ? button.GetComponentInParent<EncounterUi>() : null;
            var offer=owner ? owner.PanelOffer(button.index) : null;
            if (offer?.effects==null || offer.effects.Length==0) return "";
            bool ranked=button.rarityContainer && button.rarityContainer.activeInHierarchy;
            if (ranked && button.iconBorder) color=OpaqueColor(button.iconBorder.color);
            var lines=new List<string> { "shrine2\t"+(ranked ? OpenDsHeroes.Plain(TextOf(button.t_rarity)) : "") };
            var costs=new List<string>();
            foreach(var effect in offer.effects) {
                if (effect==null) return "";
                string text=OpenDsHeroes.Plain(effect.GetDescription());
                if (text.Length==0) return "";
                bool cost=!effect.isPositiveEffect;
                if (effect.effectType==EEncounterEffect.StatChangeBalanceShrine) cost=effect.statModifier.modification<1f;
                if (effect.effectType==EEncounterEffect.EGold || effect.effectType==EEncounterEffect.EHealth) cost=effect.value<0f;
                string key=OpenDsShrineArt.Key(effect);
                if (key.StartsWith("shrine/",StringComparison.Ordinal)) ShrineIcons.Add(key);
                if (cost) costs.Add("-\t"+key+"\t"+text);
                else lines.Add("+\t"+key+"\t"+text);
            }
            lines.AddRange(costs);
            if (!owner.PanelCanAccept(button.index,out string reason,out _)) lines.Add("!\t\t"+OpenDsHeroes.Plain(reason));
            return string.Join("\n",lines);
        }

        private static int RarityColor(Button button)
        {
            if (!button) return 0;
            var upgrade = button.GetComponent<UpgradeButton>();
            var chest = button.GetComponentInParent<ChestWindowUi>();
            var text = upgrade ? upgrade.t_rarity : chest && chest.b_take && chest.b_take.gameObject == button.gameObject ? chest.t_itemRarity : null;
            if (!text) return 0;
            return OpaqueColor(text.color);
        }
        internal int[] Kinds { get; private set; } = Array.Empty<int>();
        internal string[] Labels { get; private set; } = Array.Empty<string>();
        internal string Title { get; private set; } = "";

        internal Texture CharacterIcon(string source, int token)
        {
            int index = Array.IndexOf(Tokens, token);
            if (index < 0 || !panel || (source != "weapon" && source != "passive")) return null;
            var b = shown[index].button;
            return b && b.isActiveAndEnabled ? OpenDsHeroes.Icon(b.GetComponent<MyButtonCharacter>(), source) : null;
        }

        internal bool HeroGear(int index) => shown[index].kind == Kind.CurrentCharacter ||
            shown[index].kind == Kind.CurrentPurchasableCharacter;

        internal bool Preview(int index)
        {
            switch (shown[index].kind) {
                case Kind.CurrentLockedCharacter: case Kind.CurrentCharacter:
                case Kind.CurrentPurchasableCharacter: case Kind.SetupDetailsWithArt:
                case Kind.Encounter: return !OfferInfo[index].StartsWith("shrine2\t",StringComparison.Ordinal);
                case Kind.UnlockEntry: case Kind.FocusedUnlock:
                case Kind.ChestTake: case Kind.Microwave: case Kind.Buy: case Kind.ShopEntry:
                case Kind.CannotBuy: case Kind.Upgrade: case Kind.BanishTarget: case Kind.CannotBanish: return true;
                default: return false;
            }
        }

        internal bool MaskedIcon(int token)
        {
            int index=Array.IndexOf(Tokens,token);
            if(index<0)return false;
            var choice=shown[index];
            if(choice.kind==Kind.ShopEntry && choice.button) {
                var product=choice.button.GetComponent<MyButtonShop>();
                return product && product.shopContainer && product.shopContainer.data &&
                    !MyAchievements.IsUnlocked(product.shopContainer.data,out _);
            }
            if(choice.kind==Kind.Objective || choice.kind==Kind.LockedCharacter || choice.kind==Kind.CurrentLockedCharacter)return true;
            if((choice.kind==Kind.UnlockEntry || choice.kind==Kind.FocusedUnlock) && choice.button) {
                var tile=GridEntry(choice.button);
                return tile && !tile.isUnlocked;
            }
            return false;
        }
        internal string IconKey(int token) => (MaskedIcon(token) ? "silhouette/" : "choice/")+token;

        internal Texture Icon(int token)
        {
            int index=Array.IndexOf(Tokens,token);
            if(index<0 || !panel)return null;
            var b=shown[index].button;
            if(!b || !b.isActiveAndEnabled)return null;
            var food=b.GetComponentInParent<MicrowaveItemButton>();
            if(food && food.PanelItem)return food.PanelItem.icon;
            var upgrade=b.GetComponent<UpgradeButton>();
            if(upgrade && upgrade.icon)return upgrade.icon.texture;
            var quest=b.GetComponentInParent<MyButtonQuest>();
            if(quest) return OpenDsQuestVisibility.Icon(quest.achievement);
            if (InUnlocks) {
                var tile = GridEntry(b);
                if (tile) return tile.unlockable.GetIcon();
            }
            var character=b.GetComponent<MyButtonCharacter>();
            if(character)return OpenDsHeroes.Icon(character, "hero");
            var entry=b.GetComponent<MapEntry>();
            if(entry && entry.mapData)return entry.mapData.GetIcon();
            var chest=b.GetComponentInParent<ChestWindowUi>();
            if(chest && chest.itemData)return chest.itemData.GetIcon();
            var product=b.GetComponent<MyButtonShop>();
            if(product && product.shopContainer && product.shopContainer.data)return product.shopContainer.data.GetIcon();
            var picture=b.GetComponentInChildren<RawImage>();
            return picture ? picture.texture : null;
        }
        internal string ContextInfo {
            get {
                if (Title=="Quests" && quests) return TextOf(quests.t_totalProgress);
                if (panel is DWindowPrompt prompt) return TextOf(prompt.t_content);
                if (panel is DWindow notice) return TextOf(notice.t_content);
                return "";
            }
        }
        private bool Accessible(Button b)
        {
            if (!b || !b.isActiveAndEnabled || !b.IsInteractable() || !EventSystem.current) return false;
            Canvas canvas = b.GetComponentInParent<Canvas>();
            if (!canvas) return false;
            var rect = (RectTransform)b.transform;
            if (events != EventSystem.current || pointer == null) {
                events = EventSystem.current; pointer = new PointerEventData(events);
            }
            pointer.Reset();
            pointer.position = RectTransformUtility.WorldToScreenPoint(
                canvas.renderMode == RenderMode.ScreenSpaceOverlay ? null : canvas.worldCamera,
                rect.TransformPoint(rect.rect.center));
            hits.Clear();
            events.RaycastAll(pointer, hits);
            return hits.Count > 0 && hits[0].gameObject.GetComponentInParent<Button>() == b;
        }

        private static string TextOf(TMP_Text text) =>
            text && text.isActiveAndEnabled ? text.GetParsedText().Trim() : "";
        private static string Fallback(Button b)
        {
            string text = TextOf(b.GetComponentInChildren<TMP_Text>());
            if (text.Length != 0) return text;
            var plain = b.GetComponentInChildren<Text>();
            return plain ? plain.text.Trim() : "";
        }
        private static string ToolLabel(string name, MyButtonOffersUtility tool, LevelupScreen level,
            Kind action, out Kind kind)
        {
            kind = Kind.DisabledTool;
            var bag = MyPlayer.Instance ? MyPlayer.Instance.inventory : null;
            if (!level || bag == null) return name;
            bool skip = tool == level.b_skip, roll = tool == level.b_refresh;
            int count = skip ? OpenBonkOfferTools.Available(bag.skips) :
                roll ? OpenBonkOfferTools.Available(bag.refreshes) : level.GetBanishes();
            int price = level.GetShopToolPrice(skip ? bag.skipsUsed : roll ? bag.refreshesUsed : level.GetBanishesUsed());
            if (OpenDsFlow.CanUseTool(count, price, bag.gold,
                tool.disbaledOverlay && tool.disbaledOverlay.activeInHierarchy)) kind = action;
            return name + "\n" + count + " left" + (price > 0 && count > 0 ? " · " + price.ToString("N0") + " gold" : "");
        }
        internal string RewardInfo {
            get {
                if(panel is EncounterUi encounter)return TextOf(encounter.t_description);
                if(panel is MicrowaveUi)return "Copy one item. Lose a random different item of the same rarity.";
                return "";
            }
        }
        private static string MicrowaveLabel(Button b, out Kind kind)
        {
            var food=b.GetComponentInParent<MicrowaveItemButton>();
            if(!food) { kind=Kind.LeaveReward; return Fallback(b); }
            kind=Kind.MicrowaveLocked;
            var item=food.PanelItem;
            var machine=InteractableMicrowave.currentlyInteracting;
            var inv=MyPlayer.Instance ? MyPlayer.Instance.inventory : null;
            if(!item || !machine || inv==null || inv.itemInventory==null)return "";
            int count=inv.itemInventory.GetAmount(item.eItem);
            int cost=machine.GetPrice();
            string why=machine.isCooking || machine.usesLeft<=0 || count<=0 || item.rarity!=machine.rarity ? "Unavailable" :
                item.maxAmount>0 && count>=item.maxAmount ? "At limit" :
                inv.itemInventory.GetUniqueItemsInRarity(machine.rarity)<2 ? "Need another item" :
                inv.gold<cost ? "Not enough gold" : "";
            if(why=="")kind=Kind.Microwave;
            return item.GetName()+"    ×"+count+"    "+(why=="" ? cost+" gold" : why);
        }
        private static string Describe(Button b, out Kind kind)
        {
            kind = Kind.Action;
            var pause = UiManager.Instance ? UiManager.Instance.pause : null;
            if (pause && pause.isActiveAndEnabled) {
                for (int i = 0; i < b.onClick.GetPersistentEventCount(); i++) {
                    var target = b.onClick.GetPersistentTarget(i);
                    if (target != pause && !(target is DWindowPrompt)) continue;
                    if (b.onClick.GetPersistentListenerState(i) == UnityEngine.Events.UnityEventCallState.Off) continue;
                    switch (b.onClick.GetPersistentMethodName(i)) {
                        case nameof(PauseUi.Resume): kind = Kind.PauseResume; break;
                        case nameof(PauseUi.GoToMap): kind = Kind.PauseMap; break;
                        case nameof(PauseUi.GoToOptions): kind = Kind.PauseSettings; break;
                        case nameof(PauseUi.Restart): kind = Kind.PauseRestart; break;
                        case nameof(PauseUi.Exit): kind = Kind.PauseExit; break;
                        case nameof(PauseUi.GoToMain):
                            if (pause.map && pause.map.activeInHierarchy) kind = Kind.PauseMapBack;
                            break;
                        case nameof(DWindowPrompt.Accept): kind = Kind.PauseAccept; break;
                        case nameof(DWindowPrompt.Close):
                            if (b.name != "B_No") return "";
                            kind = Kind.PauseCancel; break;
                    }
                    if (kind != Kind.Action) {
                        string label = Fallback(b);
                        return label.Length == 0 && kind == Kind.PauseMapBack ? "Back" : label;
                    }
                }
            }
            // Ranking entries and the friends/global switch belong to the
            // leaderboard on the upper display, even when it loads after Play.
            if (b.GetComponentInParent<LeaderboardUiNew>() || b.GetComponentInParent<LeaderboardEntryUi>()) return "";
            // Several return buttons are just an X sprite. Bind the game's actual
            // enabled button by its UnityEvent, including in translated menus.
            if (main && b.onClick != null && !b.GetComponentInParent<CharacterMenu>()) {
                for (int i = 0; i < b.onClick.GetPersistentEventCount(); i++) {
                    if (b.onClick.GetPersistentTarget(i) == main &&
                        b.onClick.GetPersistentMethodName(i) == nameof(MainMenu.GoToMenu) &&
                        b.onClick.GetPersistentListenerState(i) != UnityEngine.Events.UnityEventCallState.Off) {
                        kind = Kind.MenuBack;
                        return "Back";
                    }
                }
            }
            if (main && main.tabMenu && main.tabMenu.activeInHierarchy) {
                // Only the launcher action gets a label. Keep the language names in the picker.
                if (b.GetComponent<LanguageButtonMenu>())
                    return LocalizationUtility.GetLocalizedString("SettingsUi", "LANGUAGE", "Language").ToUpperInvariant();
                if (main.btnPlay && main.btnPlay.GetButton()==b) { kind=Kind.Play;return Fallback(b); }
                if (HasParent(b, main.btnShop)) { kind=Kind.OpenShop;return Fallback(b); }
                if (HasParent(b, main.btnUnlocks)) { kind=Kind.OpenUnlocks;return Fallback(b); }
                if (HasParent(b, main.btnQuests)) { kind=Kind.Quests;return Fallback(b); }
            }
            if (InUnlocks && HasParent(b,main.tabUnlocks)) {
                var tile=GridEntry(b);
                if (tile) {
                    bool selected = unlocks && unlocks.PanelSelection==tile;
                    kind=selected ? Kind.FocusedUnlock : Kind.UnlockEntry;
                    return UnlockText(tile,selected);
                }
                var tab=b.GetComponent<MyButtonTabs>();
                if (tab) {
                    var tabs=b.GetComponentInParent<ButtonNavigationSelectionOnly>();
                    kind=tabs && tabs.current>=0 && tabs.GetSelectedButton()==b ? Kind.FocusedUnlockTab : Kind.UnlockTab;
                    return Fallback(b);
                }
                if (unlocks && unlocks.buyButton && unlocks.buyButton.GetButton()==b) {
                    var selected=unlocks.PanelSelection;
                    if (!selected || !selected.unlockable || !selected.isUnlocked || selected.isPurchased ||
                        !unlocks.buyContainer || !unlocks.buyContainer.activeInHierarchy) return "";
                    var data=selected.unlockable;
                    kind=data.CanBuy() ? Kind.UnlockBuy : Kind.Locked;
                    return data.CanBuy()
                        ? "Buy · " + data.GetPrice().ToString("N0") + " silver"
                        : "Need " + data.GetPrice().ToString("N0") + " silver";
                }
                if (unlocks && unlocks.buyContainer && HasParent(b, unlocks.buyContainer)) return "";
            }
            var character = b.GetComponent<MyButtonCharacter>();
            var select = b.GetComponentInParent<CharacterMenu>();
            if (character) {
                string label = OpenDsHeroes.Describe(character, select, out bool focused, out bool unlocked, out bool purchased);
                kind = purchased ? (focused ? Kind.CurrentCharacter : Kind.Character)
                    : unlocked ? (focused ? Kind.CurrentPurchasableCharacter : Kind.PurchasableCharacter)
                    : (focused ? Kind.CurrentLockedCharacter : Kind.LockedCharacter);
                return label;
            }
            if (select && select.b_confirm && select.b_confirm.GetButton() == b) {
                kind = Kind.ChooseCharacter;
                return OpenDsHeroes.ActionLabel(select, false);
            }
            if (select && select.b_purchase && select.b_purchase.GetButton() == b) {
                kind = Kind.CharacterShop;
                return OpenDsHeroes.ActionLabel(select, true);
            }
            if (select && select.b_back && select.b_back.GetButton() == b) {
                kind = Kind.CharacterBack;
                return "Back";
            }
            if (select && select.b_hats && select.b_hats.GetButton() == b) {
                kind = Kind.Hats;
                return OpenDsHeroes.HatLabel(select);
            }
            var offer = b.GetComponent<UpgradeButton>();
            if (offer) {
                bool armed = offer.upgradePicker && offer.upgradePicker.banishMode;
                if (armed) kind = offer.PanelCanBanish && offer.PanelCanAfford ? Kind.BanishTarget : Kind.CannotBanish;
                else if (!offer.PanelCanAfford) kind = Kind.CannotBuy;
                else kind = offer.PanelPrice > 0 ? Kind.Buy : Kind.Upgrade;
                string title = TextOf(offer.t_name);
                if (title.Length==0) return "";
                string value = offer.PanelPrice > 0 ? offer.PanelPrice.ToString("N0") + " gold" : TextOf(offer.t_level);
                return (title + "  " + value + "  " + TextOf(offer.t_rarity)).Trim() +
                    "\n" + TextOf(offer.t_description);
            }
            var level = b.GetComponentInParent<LevelupScreen>();
            var tool = b.GetComponent<MyButtonOffersUtility>();
            if (tool && level) {
                string name = tool==level.b_refresh ? "Refresh" : tool==level.b_skip ? "Skip" :
                    tool==level.b_banish ? "Banish" : "";
                if (name=="") return "";
                if (tool == level.b_banish && level.upgradePicker && level.upgradePicker.banishMode) {
                    kind = Kind.CancelBanish;
                    return "Cancel";
                }
                return ToolLabel(name, tool, level, tool == level.b_banish ? Kind.Banish : Kind.Utility, out kind);
            }
            if(b.GetComponentInParent<MicrowaveUi>())return MicrowaveLabel(b,out kind);
            var decision = b.GetComponentInParent<EncounterButton>();
            if (decision) {
                var owner=b.GetComponentInParent<EncounterUi>();
                if(!owner)return "";
                bool accepted=owner.PanelCanAccept(decision.index,out string why,out bool decline);
                kind=decline ? Kind.Decline : accepted ? Kind.Encounter : Kind.EncounterLocked;
                string rarity=decision.rarityContainer && decision.rarityContainer.activeInHierarchy ? TextOf(decision.t_rarity) : "";
                return (rarity+"\n"+TextOf(decision.t_description)+(accepted ? "" : "\n"+why)).Trim();
            }
            var chest = b.GetComponentInParent<ChestWindowUi>();
            if (chest) {
                if (chest.b_open && chest.b_open.gameObject==b.gameObject) { kind=Kind.ChestOpen; return "Open chest"; }
                if (chest.b_take && chest.b_take.gameObject==b.gameObject) {
                    if (!chest.itemData || TextOf(chest.t_itemName).Length==0) return "";
                    kind=Kind.ChestTake;
                    return "Take " + TextOf(chest.t_itemName) + "   " + TextOf(chest.t_itemRarity) + "\n" + TextOf(chest.t_itemDesc);
                }
                if (tool && tool == chest.b_banish) {
                    return chest.itemData ? ToolLabel("Banish", tool, chest.levelupScreen, Kind.ChestBanish, out kind) : "";
                }
                if (chest.b_leave && chest.b_leave.gameObject==b.gameObject) { kind=Kind.ChestLeave; return "Leave"; }
            }
            var toggle = b.GetComponent<SelectionGroupToggleSingleButton>();
            if (toggle && !toggle.canSelect) kind=Kind.Locked;
            return Fallback(b);
        }

        internal static LanguageWindow Language {
            get {
                var ui=AlwaysUi.Instance;
                if (!ui || !ui.languageWindow || !ui.languageWindow.activeInHierarchy ||
                    (ui.dynamicWindows && ui.dynamicWindows.HasWindows())) return null;
                return ui.languageWindow.GetComponentInChildren<LanguageWindow>();
            }
        }
        internal static GameObject QuestWindow => main && main.quests && main.quests.activeInHierarchy &&
            !(AlwaysUi.Instance && AlwaysUi.Instance.dynamicWindows && AlwaysUi.Instance.dynamicWindows.HasWindows()) ? main.quests : null;
        private QuestsWindowNew quests;
        private readonly List<MyButtonQuest> entries=new List<MyButtonQuest>();
        private readonly List<MyButtonTabsQuest> tabs=new List<MyButtonTabsQuest>();
        private void QuestRows(GameObject window) {
            if (!quests || !quests.isActiveAndEnabled) quests=window.GetComponentInChildren<QuestsWindowNew>();
            if (!quests || !quests.tabNavigation || !quests.backBtn) return;
            quests.tabNavigation.GetComponentsInChildren(false,tabs);
            if (tabs.Count==0 || !quests.t_totalProgress || string.IsNullOrEmpty(quests.t_totalProgress.text)) return;
            // OnEnable fills the progress counter before Start selects a tab.
            // GetSelectedButton indexes the native button array without a guard.
            int current=quests.tabNavigation.current;
            if (current<0 || current>=tabs.Count) return;
            var selected=tabs[current].GetButton();
            if (!selected) return;
            foreach (var tab in tabs) {
                var button=tab.GetButton();
                if(!button)continue;
                var label=OpenDsHeroes.Plain(TextOf(tab.text as TMP_Text));
                if (label.Length==0) label=Fallback(button);
                if (tab.unclaimedUi && tab.unclaimedUi.activeInHierarchy) label+=" +"+TextOf(tab.t_unlcaimed);
                next.Add(new Choice {button=button,label=label,kind=selected==button?Kind.ActiveCategory:Kind.Category});
            }
            quests.GetComponentsInChildren(false,entries);
            foreach (var entry in entries) {
                var item=entry.achievement;
                if (!OpenDsQuestVisibility.Listed(item) || !entry.GetButton()) continue;
                var status=item.IsClaimed()?Kind.Claimed:item.IsCompleted()?Kind.Claimable:Kind.Objective;
                bool complete=status!=Kind.Objective;
                var label=string.Join("\t",OpenDsHeroes.Plain(item.GetUnlockRequirement()),
                    OpenDsHeroes.Plain(entry.t_progress.text),OpenDsHeroes.Plain(OpenDsQuestVisibility.Unlock(item,complete)),
                    OpenDsHeroes.Plain(item.GetRewardString()),"",OpenDsHeroes.Plain(item.MenuTitle(complete)),
                    OpenDsHeroes.Plain(item.MenuSubtitle(complete)));
                next.Add(new Choice {button=entry.GetButton(),label=label,kind=status});
            }
            if (quests.toggleHideCompleted)
                next.Add(new Choice {button=quests.toggleHideCompleted.GetButton(),label=quests.toggleHideCompleted.IsOn()?"Sort completed last":"Sort by quest",kind=Kind.SortQuests});
            next.Add(new Choice {button=quests.backBtn,label="Back",kind=Kind.CloseQuests});
        }
        private void ShopRows(ShopWindow shop)
        {
            var save=SaveManager.Instance ? SaveManager.Instance.progression : null;
            if(save==null || !shop.contentParent || !shop.btnBack)return;
            products.Clear();
            shop.contentParent.GetComponentsInChildren(false,products);
            foreach(var product in products) {
                var tile=product.shopContainer;
                var button=product.GetButton();
                if(!button || !tile || !tile.data || (shop.shopFooter && tile==shop.shopFooter.shopContainer))continue;
                var item=tile.data;
                bool unlocked=MyAchievements.IsUnlocked(item,out string requirement);
                bool hidden=!unlocked && item.IsUndiscoveredInMenus();
                string name=hidden?"??":OpenDsHeroes.Plain(item.GetName());
                string details=hidden?"":unlocked?OpenDsHeroes.Plain(item.GetDescription()):OpenDsHeroes.Requirement(item,requirement);
                string level=unlocked?item.GetLevel()+" / "+item.GetMaxLevel():"";
                string price=unlocked && !item.IsMaxLevel()?item.GetPrice().ToString("N0"):"";
                string label=string.Join("\t",name,unlocked?"open":"locked",level,details,price);
                next.Add(new Choice{button=button,label=label,kind=Kind.ShopEntry});
                // Pair each transaction with its real grid product and current price.
                if(unlocked && item.CanBuy())next.Add(new Choice{button=button,label=price,kind=Kind.ShopBuy});
                if(unlocked && item.CanRefund())next.Add(new Choice{button=button,label=item.GetRefundPrice().ToString("N0"),kind=Kind.ShopRefund});
            }
            if(next.Count>0)next.Add(new Choice{button=shop.btnBack,label=save.silver.ToString("N0"),kind=Kind.MenuBack});
        }
        internal static Transform PauseActions(PauseUi pause) =>
            pause.main ? pause.main.transform.Find("Pause and Buttons/Buttons") : null;

        internal static Component PauseWindow(PauseUi pause)
        {
            var dialogs = AlwaysUi.Instance ? AlwaysUi.Instance.dynamicWindows : null;
            if (!dialogs || !dialogs.HasWindows()) return pause;
            var parent = dialogs.contentParent;
            return parent && parent.childCount > 0 ? parent.GetChild(parent.childCount - 1).GetComponent<DWindowPrompt>() : null;
        }

        internal int PauseRevision(Component window)
        {
            if (panel != window) return 0;
            if (window is DWindowPrompt && Array.IndexOf(Kinds, (int)Kind.PauseAccept) < 0) return 0;
            int index = Array.IndexOf(Kinds, (int)(window is DWindowPrompt ? Kind.PauseCancel : Kind.PauseResume));
            return index >= 0 ? Tokens[index] : 0;
        }

        private static Component ActivePanel()
        {
            if (AlwaysUi.Instance && AlwaysUi.Instance.dynamicWindows && AlwaysUi.Instance.dynamicWindows.HasWindows())
            {
                var parent=AlwaysUi.Instance.dynamicWindows.contentParent;
                if (!parent || parent.childCount == 0) return null;
                return parent.GetChild(parent.childCount-1).GetComponent<DWindowBase>();
            }
            var language=Language;
            if (language) return language;
            var ui = UiManager.Instance;
            if (ui) {
                if (ui.pause && ui.pause.isActiveAndEnabled) return ui.pause;
                var encounters = ui.encounterWindows;
                if (encounters && encounters.ActiveForPanel) return encounters.ActiveForPanel;
                if (GameManager.Instance && GameManager.Instance.isGameOver && ui.deathScreen &&
                    ui.deathScreen.isActiveAndEnabled) return ui.deathScreen;
            }
            if (MapController.IsMainMenu()) {
                if (!main) main=UnityEngine.Object.FindFirstObjectByType<MainMenu>();
                if (main && main.quests && main.quests.activeInHierarchy) return main.quests.transform;
                if (main && main.tabShop && main.tabShop.activeInHierarchy) return ActiveShop;
                if (InUnlocks) {
                    if (!unlocks || !unlocks.isActiveAndEnabled)
                        unlocks=main.tabUnlocks.GetComponentInChildren<UnlocksFooter>();
                    return main.tabUnlocks.transform;
                }
            }
            // Focus can still point at the stage while its challenge window opens.
            if (WindowManager.activeWindow is ChallengesUi openChallenges && openChallenges.isActiveAndEnabled)
                return openChallenges;
            var chosen = EventSystem.current ? EventSystem.current.currentSelectedGameObject : null;
            if (chosen && chosen.activeInHierarchy) {
                var challenge = chosen.GetComponentInParent<ChallengesUi>();
                if (challenge && challenge.isActiveAndEnabled) return challenge;
                var stage=chosen.GetComponentInParent<MapSelectionUi>();
                if(stage)return stage;
                var character=chosen.GetComponentInParent<CharacterMenu>();
                if(character)return character;
                var reward = chosen.GetComponentInParent<LevelupScreen>();
                if (reward) return reward;
                var encounter = chosen.GetComponentInParent<EncounterUi>();
                if (encounter) return encounter;
                var chest = chosen.GetComponentInParent<ChestWindowUi>();
                if (chest) return chest;
                var shop = chosen.GetComponentInParent<ShopWindow>();
                if (shop) return shop;
                var pause = chosen.GetComponentInParent<PauseUi>();
                if (pause) return pause;
            }
            if (WindowManager.activeWindow && WindowManager.activeWindow.gameObject.activeInHierarchy)
                return WindowManager.activeWindow;
            if (MapController.IsMainMenu()) return main;
            if (ui && ui.pause && ui.pause.isActiveAndEnabled) return ui.pause;
            return null;
        }

        private static string Heading(Component root)
        {
            if (root is LanguageWindow) return "Language";
            if (root is ChallengesUi) return "Stage challenges";
            if (root is DWindowBase) return "Confirm";
            if (root is MicrowaveUi) return "Microwave";
            if (root is DeathScreen) return "Run ended";
            if (root is CharacterMenu) return "Character";
            if (root is MapSelectionUi) return "Stage and tier";
            if (root is LevelupScreen level) {
                if (level.PanelIsMoai) return OpenDsHeroes.Plain(LocalizationUtility.GetLocalizedString("Game_Interactables","SHRINE_MOAI","Moai",false));
                return TextOf(level.t_title) == "" ? "Level up" : TextOf(level.t_title);
            }
            if (root is ChestWindowUi chest) return chest.itemData && chest.b_take && chest.b_take.isActiveAndEnabled
                ? ("Chest  " + TextOf(chest.t_itemName)).Trim() : "Chest";
            if (root is EncounterUi encounter) return TextOf(encounter.t_name) == "" ? "Choose" : TextOf(encounter.t_name);
            if (root is PauseUi pause) return pause.map && pause.map.activeInHierarchy ? "Stage map" : "Paused";
            if (root is ShopWindow) return "Shop";
            if (InUnlocks && root==main.tabUnlocks.transform) return "Unlocks";
            if (main) {
                if (main.quests && main.quests.activeInHierarchy) return "Quests";
                if (main.settings && main.settings.activeInHierarchy) return "Settings";
                if (main.credits && main.credits.activeInHierarchy) return "Credits";
                if (main.tabShop && main.tabShop.activeInHierarchy) return "Shop";
                if (main.tabMenu && main.tabMenu.activeInHierarchy) return "Megabonk";
            }
            return "Choose";
        }
        internal void Clear()
        {
            if (!panel && shown.Count==0 && Title=="") return;
            panel=null; shown.Clear(); next.Clear(); children.Clear(); ShrineIcons.Clear();
            OfferInfo=Array.Empty<string>(); Colors=Array.Empty<int>(); Tokens=Array.Empty<int>(); Kinds=Array.Empty<int>(); Labels=Array.Empty<string>(); Title="";
        }
        internal void Refresh(OpenDsDetails details)
        {
            var root = ButtonManager.enabled ? ActivePanel() : null;
            if (!root) { Clear(); return; }
            bool browsingQuests=main && main.quests && root==main.quests.transform;
            children.Clear();
            next.Clear();
            if (root is MapSelectionUi map) {
                string sheet = OpenDsStageScene.Map(map, out Button art);
                next.Add(new Choice {button=art, label=sheet, kind=art ? Kind.SetupDetailsWithArt : Kind.SetupDetails});
            } else if (root is ChallengesUi challenges) {
                next.Add(new Choice {label=OpenDsStageScene.Challenge(challenges), kind=Kind.SetupDetails});
            } else if (root is PauseUi pauseMenu && pauseMenu.main && pauseMenu.main.activeInHierarchy) {
                // Inventory and shrine-log slots remain interactive on the upper screen.
                // Only the game's pause actions belong in the lower menu.
                var actions = PauseActions(pauseMenu);
                if (actions) actions.GetComponentsInChildren(false, children);
            } else if (root is ShopWindow shop) ShopRows(shop);
            else if (browsingQuests) QuestRows(main.quests);
            else root.GetComponentsInChildren(false, children);
            foreach(Button b in children) {
                if (root is LanguageWindow) {
                    var locale=b.GetComponent<SelectionGroupToggleSingleButton>();
                    if (locale && locale.canSelect && b.isActiveAndEnabled && b.IsInteractable()) {
                        var label=Fallback(b);
                        if (label.Length>0) next.Add(new Choice {button=b,label=label,kind=locale.isSelected ? Kind.SelectedLocale : Kind.Locale});
                    }
                    continue;
                }
                // Scrolling a large grid can put tiles outside the upper viewport.
                // Browsing those tiles only changes focus. Purchases always need a live hit.
                // On CharacterMenu, upper owns input; a toast popup over a locked portrait must not drop it.
                bool browse = InUnlocks && root == main.tabUnlocks.transform && GridEntry(b);
                bool heroTile = root is CharacterMenu && b.GetComponent<MyButtonCharacter>();
                bool reachable = (browse || heroTile) ? b.isActiveAndEnabled :
                    (root is MicrowaveUi && b.GetComponentInParent<MicrowaveItemButton>()) ?
                    b.isActiveAndEnabled && b.IsInteractable() : Accessible(b);
                if (!reachable) continue;
                string text = Describe(b,out Kind kind);
                if (string.IsNullOrWhiteSpace(text)) continue;
                next.Add(new Choice { button=b, label=text, kind=kind });
            }
            if (root is LanguageWindow) {
                if (next.Count!=0) next.Add(new Choice {label="Back",kind=Kind.CloseLanguage});
            } else if(!browsingQuests && !(root is ShopWindow) && !(root is MapSelectionUi) && !(root is ChallengesUi)) next.Sort((a,b) => {
                int y = b.button.transform.position.y.CompareTo(a.button.transform.position.y);
                return y!=0 ? y : a.button.transform.position.x.CompareTo(b.button.transform.position.x);
            });
            bool viewingMap = root is PauseUi pause && pause.map && pause.map.activeInHierarchy;
            string title=next.Count==0 && !viewingMap && !(root is ChestWindowUi) && !UpperOwnsSetup(root) ? "" : Heading(root);
            // A local detail action shares the current title revision. It is never a Unity submit target.
            if(title=="Megabonk" && next.Exists(c=>c.kind==Kind.Play)) {
                if(Board)next.Add(new Choice { label="Leaderboard",kind=Kind.Leaderboard });
                foreach(var pair in details.ClaimableQuests)
                    if (OpenDsQuestVisibility.Listed(pair.Value) && pair.Value.IsCompleted() && !pair.Value.IsClaimed())
                        next.Add(new Choice {label=pair.Key, quest=pair.Value, kind=Kind.DashboardClaim});
            }
            if(root is DWindowBase && panel!=root) {
                // Every prompt owns an independent set of actions, even if its labels are identical.
                shown.Clear();
            }
            bool changed=root!=panel || Title!=title || next.Count!=shown.Count;
            for (int i=0;!changed && i<shown.Count;i++)
                changed = shown[i].button!=next[i].button || shown[i].quest!=next[i].quest || shown[i].kind!=next[i].kind || shown[i].label!=next[i].label;
            if (!changed) return;
            panel=root; Title=title; ShrineIcons.Clear();
            shown.Clear();
            string runContext=null;
            OfferInfo=new string[next.Count]; Colors=new int[next.Count]; Labels=new string[next.Count]; Tokens=new int[next.Count]; Kinds=new int[next.Count];
            for(int i=0;i<next.Count;i++) {
                Choice c=next[i];
                if (serial==int.MaxValue) serial=4;
                c.id=++serial; shown.Add(c); Tokens[i]=c.id; Labels[i]=c.label; Kinds[i]=(int)c.kind; Colors[i]=RarityColor(c.button);
                try {
                    OfferInfo[i]=c.kind==Kind.Encounter || c.kind==Kind.EncounterLocked
                        ? ShrineInfo(c,out Colors[i]) : ContextFor(c.button,ref runContext);
                }
                catch(Exception err) {
                    // Optional context must never prevent a playable choice from reaching the panel.
                    OfferInfo[i]="";
                    Debug.LogWarning("OpenDS offer context: "+err.Message);
                }
            }
        }
        // A partial snapshot (e.g. the half-second input delay when offers open)
        // must never be allowed to replace the playable Unity window.
        internal bool HasDecision => panel is MicrowaveUi || panel is EncounterUi;
        internal Component PresentedDecision(int revision)
        {
            if(!HasDecision || !panel || revision==0 || Tokens.Length<2 || Tokens[0]!=revision ||
                panel!=ActivePanel() || children.Count!=shown.Count)return null;
            foreach(var button in children)
                if(!button || !button.isActiveAndEnabled || !button.IsInteractable())return null;
            return panel;
        }
        internal LevelupScreen PresentedLevel(int revision)
        {
            if (revision == 0 || Tokens.Length == 0 || Tokens[0] != revision ||
                !(panel is LevelupScreen level) || !level || !level.window || !level.window.activeInHierarchy ||
                !level.upgradePicker || !level.t_title || !level.upgradeInventoryUi ||
                !UiManager.Instance || !UiManager.Instance.encounterWindows ||
                UiManager.Instance.encounterWindows.ActiveForPanel != level || ActivePanel() != level) return null;
            var picker = level.upgradePicker;
            if (picker.buttons == null) return null;
            int count = 0;
            foreach (var offer in picker.buttons) {
                if (!offer || !offer.gameObject.activeInHierarchy) continue;
                if (++count > 4) return null;
                var button = offer.GetButton();
                bool matched = false;
                foreach (var c in shown) if (c.button == button && button && button.IsInteractable()) {
                    matched = (c.kind == Kind.BanishTarget || c.kind == Kind.CannotBanish) == picker.banishMode;
                    break;
                }
                if (!matched) return null;
            }
            return count > 0 ? level : null;
        }
        // The window opens before ButtonManager permits selection. Only reserve
        // its visuals here. PresentedLevel still validates every actionable row.
        internal static LevelupScreen OpeningLevel()
        {
            var ui = UiManager.Instance;
            if (!ui || !ui.encounterWindows ||
                !(ui.encounterWindows.ActiveForPanel is LevelupScreen level) ||
                !level || !level.window || !level.window.activeInHierarchy ||
                !level.upgradePicker || level.upgradePicker.buttons == null ||
                !level.t_title || !level.upgradeInventoryUi || ActivePanel() != level) return null;
            return level;
        }
        internal bool HasLevel => panel is LevelupScreen && panel;
        internal Texture RollingReward {
            get {
                // The game selects the item before the opening animation and
                // exposes Take only afterwards. Never publish a command here.
                if (!(panel is ChestWindowUi chest) || !chest || !chest.itemData ||
                    !chest.b_open || !chest.b_take || chest.b_open.gameObject.activeInHierarchy ||
                    chest.b_take.gameObject.activeInHierarchy) return null;
                return chest.itemData.GetIcon();
            }
        }
        internal static Component OpeningDecision()
        {
            var ui = UiManager.Instance;
            if (!ui || !ui.encounterWindows) return null;
            var owner = ui.encounterWindows.ActiveForPanel;
            return (owner is MicrowaveUi || owner is EncounterUi) && owner && owner == ActivePanel() ? owner : null;
        }
        internal static ChestWindowUi OpeningChest()
        {
            var ui = UiManager.Instance;
            if (!ui || !ui.encounterWindows ||
                !(ui.encounterWindows.ActiveForPanel is ChestWindowUi chest) ||
                !chest || !chest.b_open || !chest.b_take || ActivePanel() != chest) return null;
            return chest;
        }
        private bool Covered(MyButton control, Kind expected)
        {
            if (!control || !control.gameObject.activeInHierarchy) return true;
            var button = control.GetButton();
            foreach (var row in shown) if (row.button == button && button && button.IsInteractable() &&
                (row.kind == expected || (expected == Kind.ChestBanish && row.kind == Kind.DisabledTool))) return true;
            return false;
        }

        internal ChestWindowUi PresentedChest(int token)
        {
            if (!ButtonManager.enabled || token == 0 || Tokens.Length == 0 || Tokens[0] != token ||
                !(panel is ChestWindowUi chest) || !chest || ActivePanel() != chest) return null;
            if (!Covered(chest.b_open, Kind.ChestOpen) || !Covered(chest.b_take, Kind.ChestTake) ||
                !Covered(chest.b_banish, Kind.ChestBanish) || !Covered(chest.b_leave, Kind.ChestLeave)) return null;
            return chest;
        }
        internal static Component OpeningSetup()
        {
            if (!MapController.IsMainMenu()) return null;
            var root = ActivePanel();
            // Language is an overlay. Keep the same title layers beneath it
            // until the lower screen acknowledges the returning title.
            if (root is LanguageWindow && main && main.tabMenu && main.tabMenu.activeInHierarchy)
                return main.tabMenu.transform;
            if (UpperOwnsSetup(root)) return root;
            if (root is LanguageWindow) return null;
            if (root && main && main.tabMenu && main.tabMenu.activeInHierarchy &&
                main.btnPlay && main.btnPlay.isActiveAndEnabled && Heading(root)=="Megabonk")
                return main.tabMenu.transform;
            return null;
        }
        private readonly List<Button> openingButtons = new List<Button>();
        internal bool ReserveSetup(Component owner, OpenDsSetupMask mask)
        {
            if (UpperOwnsSetup(owner)) return mask.ShowDetails(owner);
            owner.GetComponentsInChildren(false, openingButtons);
            int count=0;
            foreach (var button in openingButtons)
                if (button && button.isActiveAndEnabled) mask.TitleButton(count++,button);
            mask.TitleReady(count,main.leaderboards ? main.leaderboards.transform : null);
            return count>0;
        }
        private bool IsTitle => main && Title=="Megabonk" && main.tabMenu && main.tabMenu.activeInHierarchy;
        internal static bool UpperOwnsSetup(Component window) =>
            window is CharacterMenu || window is MapSelectionUi || window is ChallengesUi;
        internal bool HasSetupDetails => UpperOwnsSetup(panel);
        internal bool KeepingDetails(OpenDsSetupMask mask) =>
            HasSetupDetails && mask.Details.Owner == panel && ActivePanel() == panel;
        internal bool HasSetup => panel && (HasSetupDetails || IsTitle);
        internal bool PresentSetup(int token, OpenDsSetupMask mask)
        {
            if (token == 0 || !ButtonManager.enabled || !panel || ActivePanel() != panel) return false;
            int index = Array.IndexOf(Tokens, token);
            if (index < 0) return false;
            Choice selected = shown[index];
            if (HasSetupDetails) {
                var kind = selected.kind;
                bool complete = kind == Kind.SetupDetails || kind == Kind.SetupDetailsWithArt ||
                    kind == Kind.CurrentCharacter || kind == Kind.CurrentLockedCharacter ||
                    kind == Kind.CurrentPurchasableCharacter;
                return complete && mask.ShowDetails(panel);
            }
            Button button = selected.button;
            if (!button || !button.isActiveAndEnabled) return false;
            if (IsTitle && selected.kind==Kind.Play) {
                int count=shown.FindIndex(c=>c.kind==Kind.Leaderboard || c.kind==Kind.DashboardClaim);
                if(count<0)count=shown.Count;
                bool hasBoard=count<shown.Count && shown[count].kind==Kind.Leaderboard;
                for(int i=0;i<count;i++){
                    var b=shown[i].button;
                    if(!b || !b.isActiveAndEnabled || !b.IsInteractable())return false;
                }
                for(int i=0;i<count;i++)mask.TitleButton(i,shown[i].button);
                mask.TitleReady(count,hasBoard ? main.leaderboards.transform : null);
                return true;
            }
            return false;
        }

        internal void Invoke(int token, OpenDsDetails details)
        {
            if (!ButtonManager.enabled || !panel || UpperOwnsSetup(panel) || ActivePanel()!=panel) return;
            // An unchanged button can point at a different reward after a
            // reroll. Revalidate the complete published snapshot before use.
            Refresh(details);
            int i=Array.IndexOf(Tokens,token);
            if (i<0) return;
            Choice choice=shown[i];
            if(choice.kind==Kind.Leaderboard)return;
            if(choice.kind==Kind.DashboardClaim) {
                var save=SaveManager.Instance;
                var quest=choice.quest;
                if(IsTitle && save && save.progression!=null && OpenDsQuestVisibility.Listed(quest) &&
                    quest.IsCompleted() && !quest.IsClaimed()) {
                    save.progression.ClaimAchievement(quest);
                    save.SaveProgression();
                }
                return;
            }
            if(panel is ShopWindow shop) {
                if(choice.kind==Kind.MenuBack) { Clear();main.GoToMenu();return; }
                if(choice.kind!=Kind.ShopBuy && choice.kind!=Kind.ShopRefund)return;
                var product=choice.button ? choice.button.GetComponent<MyButtonShop>() : null;
                var tile=product ? product.shopContainer : null;
                if(!tile || !tile.isActiveAndEnabled || !tile.data || !MyAchievements.IsUnlocked(tile.data,out _))return;
                bool purchase=choice.kind==Kind.ShopBuy;
                if(purchase ? !tile.data.CanBuy() : !tile.data.CanRefund())return;
                Clear();
                shop.OnShopSelect(tile);
                if(purchase)shop.Buy();else shop.Refund();
                return;
            }
            if (Title=="Quests" && quests && quests.isActiveAndEnabled) {
                var target=choice.button;
                if (!target || !target.isActiveAndEnabled || !target.IsInteractable()) return;
                if (choice.kind==Kind.Claimable) {
                    var entry=target.GetComponent<MyButtonQuest>();
                    if (entry && entry.achievement && entry.achievement.IsCompleted() && !entry.achievement.IsClaimed()) {
                        var item=entry.achievement;
                        entry.TryClaimButton();
                        // Claim updates the wallet and badge, but only reselecting
                        // the current tab re-sorts the native list and its buttons.
                        if (quests && quests.isActiveAndEnabled && item && item.IsClaimed()) {
                            var nav=quests.tabNavigation;
                            if (nav && nav.current>=0 && nav.current<tabs.Count)
                                nav.ButtonPressed(nav.current,true);
                        }
                    }
                } else if (choice.kind==Kind.Category || choice.kind==Kind.SortQuests || choice.kind==Kind.CloseQuests)
                    target.OnSubmit(new BaseEventData(EventSystem.current));
                return;
            }
            if (panel is LanguageWindow language) {
                if (choice.kind==Kind.CloseLanguage) { Clear(); language.Close(); return; }
                var target=choice.button;
                if (target && target.isActiveAndEnabled && target.IsInteractable() &&
                    target.GetComponent<SelectionGroupToggleSingleButton>() && Fallback(target)==choice.label) {
                    target.OnSubmit(new BaseEventData(EventSystem.current));
                }
                return;
            }
            Button b=choice.button;
            if (choice.kind==Kind.UnlockEntry || choice.kind==Kind.FocusedUnlock) {
                if (!InUnlocks || !b || !b.isActiveAndEnabled || !GridEntry(b) ||
                    Describe(b,out Kind row)!=choice.label || row!=choice.kind) return;
                var control = b.GetComponent<MyButton>();
                if (control) ButtonManager.ForceHoverButton(control);
                else EventSystem.current.SetSelectedGameObject(b.gameObject);
                return;
            }
            if (choice.kind==Kind.MicrowaveLocked || choice.kind==Kind.EncounterLocked)return;
            if(choice.kind==Kind.Microwave) {
                if(!b || !b.isActiveAndEnabled || !b.IsInteractable() ||
                    MicrowaveLabel(b,out Kind status)!=choice.label || status!=Kind.Microwave)return;
                var item=b.GetComponentInParent<MicrowaveItemButton>();
                Clear(); item.SelectUpgrade(); return;
            }
            if (choice.kind==Kind.Locked || choice.kind==Kind.LockedStage || choice.kind==Kind.LockedTier ||
                choice.kind==Kind.CannotBanish || choice.kind==Kind.DisabledTool ||
                choice.kind==Kind.CannotBuy || !Accessible(b) || Describe(b,out Kind kind)!=choice.label || kind!=choice.kind) return;
            if(panel is EncounterUi owner && (kind==Kind.Encounter || kind==Kind.Decline)) {
                int index=b.GetComponentInParent<EncounterButton>().index;
                Clear(); owner.ChooseOffer(index);return;
            }
            if(panel is MicrowaveUi microwave && kind==Kind.LeaveReward){Clear();microwave.CloseScreen();return;}
            if(panel is DeathScreen death && death.b_continue && b.gameObject==death.b_continue.gameObject) {
                Clear();death.ShowStats();return;
            }
            var level = panel as LevelupScreen;
            var chest = panel as ChestWindowUi;
            if (kind == Kind.BanishTarget) {
                if (!level || !level.b_banish || !level.b_banish.isActiveAndEnabled) return;
                ToolLabel("Banish", level.b_banish, level, Kind.Banish, out Kind canSpend);
                if (canSpend != Kind.Banish) return;
            }
            Clear();
            if (kind==Kind.UnlockBuy && unlocks) { unlocks.TryBuyUnlockable(); return; }
            if (level && kind==Kind.CancelBanish) { level.upgradePicker.StopBanishMode(); return; }
            if (level && kind==Kind.Banish) { level.StartBanish(); return; }
            if (chest && kind==Kind.ChestBanish) { chest.BanishButton(); return; }
            var offer = b.GetComponent<UpgradeButton>();
            if (offer) { offer.SelectUpgrade(); return; }
            var character=b.GetComponent<MyButtonCharacter>();
            if (character) ButtonManager.ForceHoverButton(character);
            else b.OnSubmit(new BaseEventData(EventSystem.current));
        }
    }
}
#endif
