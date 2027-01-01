// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using Assets.Scripts.Managers;
using Assets.Scripts.UI.Localization;
using TMPro;
using UnityEngine;
using UnityEngine.Localization.Settings;
using UnityEngine.UI;

namespace OpenDS
{
    internal sealed class OpenDsSetupDetailsLayout
    {
        internal Component Owner { get; private set; }
        private OpenDsPickerPanel panel;
        private MapSelectionUi returnFromChallenge;
        private readonly OpenDsSetupNavigation navigation = new OpenDsSetupNavigation();
        private bool english;

        private string Caption(TMP_Text original, string fallback)
        {
            if (english || !original || string.IsNullOrWhiteSpace(original.text)) return fallback;
            return OpenDsHeroes.Plain(original.text);
        }
        private static TMP_Text TextIn(Component item) => item ? item.GetComponentInChildren<TMP_Text>(true) : null;
        private static Button BackIn(Component item) {
            var escape = item ? item.GetComponentInChildren<BackEscape>(true) : null;
            return escape ? escape.GetComponent<Button>() : null;
        }
        private void RowLabel(string text, float y0, float y1)
        {
            panel.Label(panel.Page, text, .05f, y0, .31f, y1, 34, OpenDsPickerPanel.Ink);
        }
        private void Footer(Button back, MyButton primary, string action, Transform into = null)
        {
            var page = into ? into : panel.Page;
            if (back) {
                panel.Borrow(back.transform, page, .05f, .025f, .31f, .108f);
                panel.Style(back, english ? "Back" : "‹", centered: true);
            }
            if (!primary) return;
            var label = Caption(TextIn(primary), action);
            panel.Borrow(primary.transform, page, .55f, .025f, .95f, .108f);
            panel.Style(primary.GetButton(), label, true);
        }

        private void MapRow(MapEntry entry)
        {
            if (!entry.t_description || !entry.t_name || !entry.mapData) return;
            var icon = entry.mapIcon ? entry.mapIcon.rectTransform : null;
            var display = icon ? icon.parent as RectTransform : null;
            var desc = entry.t_description.rectTransform;
            if (display && desc && display.sizeDelta.x > display.sizeDelta.y && display.sizeDelta.y > 0) {
                var oldDisplaySize = display.sizeDelta;
                var oldIconSize = icon.sizeDelta;
                var oldDescMin = desc.offsetMin;
                float side = oldDisplaySize.y;
                float delta = oldDisplaySize.x - side;
                display.sizeDelta = new Vector2(side, side);
                icon.sizeDelta = new Vector2(side, side);
                desc.offsetMin = new Vector2(oldDescMin.x - delta, oldDescMin.y);
                panel.RestoreWith(() => {
                    if (display) display.sizeDelta = oldDisplaySize;
                    if (icon) icon.sizeDelta = oldIconSize;
                    if (desc) desc.offsetMin = oldDescMin;
                });
            }
            panel.QuietGraphic(entry.t_description);
            panel.Mask(entry.t_name.transform.parent);
            var name = panel.Label(entry.t_description.transform, OpenDsHeroes.Plain(entry.mapData.GetName()),
                0, 0, 1, 1, 41, OpenDsPickerPanel.Ink);
            var toggle=entry.buttonScript;
            if (toggle) {
                if (toggle.enableOnSelect!=null)
                    foreach (var item in toggle.enableOnSelect) if (item && item.name=="SelectedOverlay") panel.Mask(item.transform);
                panel.Follow(() => {if(name && toggle) name.color=toggle.isSelected?OpenDsPickerPanel.Gold:OpenDsPickerPanel.Ink;});
            }
            panel.Temporary(name.gameObject);
        }

        private bool Stage(MapSelectionUi stage)
        {
            var group = stage.mapSelectionGroup;
            var stats = stage.mapStatsWindow;
            var list = group ? group.GetComponentInParent<ScrollRect>() : null;
            var back = BackIn(stage.mapButtonsWindow);
            var font = TextIn(stage.btnConfirm);
            if (!list || !stats || !stats.tierSelection || !stats.btnChallenges || !back || !font) return false;
            var music = stage.jukebox ? stage.jukebox.GetComponentInChildren<MusicSelectionUi>(true) : null;
            var musicRow = music && music.t_trackName ? music.t_trackName.transform.parent.parent : null;
            var title = TextIn(stage.mapButtonsWindow.transform.Find("Header/Header/T_Title"));
            panel = new OpenDsPickerPanel(stage, font, Caption(title, "Stage"));
            panel.Borrow(list.transform, panel.Page, .05f, .385f, .95f, .878f);
            foreach (var entry in group.GetComponentsInChildren<MapEntry>(true)) MapRow(entry);

            var tiers = stats.tierSelection;
            panel.Borrow(tiers.transform, panel.Page, .35f, .300f, .95f, .367f);
            var groupLayout = tiers.GetComponent<VerticalLayoutGroup>();
            if (groupLayout && groupLayout.enabled) {
                groupLayout.enabled = false;
                panel.RestoreWith(() => { if (groupLayout) groupLayout.enabled = true; });
            }
            foreach (var graphic in tiers.GetComponents<Graphic>()) panel.QuietGraphic(graphic);
            var buttons = stats.tierButtons;
            for (int i = 0; i < buttons.Length; i++) {
                var tier = buttons[i];
                if (!tier) continue;
                int index = i;
                panel.Borrow(tier.transform, tiers.transform, (float)i/buttons.Length, 0, (i+.98f)/buttons.Length, 1);
                var text = panel.Style(tier.GetButton(), (i+1).ToString(), false, true);
                panel.Follow(() => {
                    if (!tier || !text) return;
                    var color = tier.isSelected ? OpenDsPickerPanel.Gold : tier.canSelect ? OpenDsPickerPanel.Ink : OpenDsPickerPanel.Muted;
                    if (text.color != color) text.color = color;
                    var style = stage.runConfig != null && stage.runConfig.mapTierIndex == index ? FontStyles.Underline : FontStyles.Normal;
                    if (text.fontStyle != style) text.fontStyle = style;
                });
            }
            RowLabel(LocalizationUtility.GetLocalizedString("Other","TIER","Tier"), .300f, .367f);
            var challenge = stats.btnChallenges;
            panel.Borrow(challenge.transform, panel.Page, .05f, .215f, .95f, .287f);
            panel.Style(challenge.GetButton(), Caption(TextIn(challenge), "Challenge"));
            var value = panel.Label(challenge.transform, "", .38f, 0, .97f, 1, 32, OpenDsPickerPanel.Muted);
            value.alignment = TextAlignmentOptions.MidlineRight;
            panel.Temporary(value.gameObject);
            ChallengeData previous = null;
            string none = LocalizationUtility.GetLocalizedString("MainMenuOther","NONE","None");
            value.text = none;
            panel.Follow(() => {
                var active = stage.runConfig?.challenge;
                if (previous == active) return;
                previous = active; value.text = active ? OpenDsHeroes.Plain(active.GetDisplayName()) : none;
            });
            if (musicRow) {
                // Keep the track controls under their original enable/disable switch.
                var musicOwner = stage.jukebox.transform;
                if (!musicRow.IsChildOf(musicOwner)) return false;
                panel.Borrow(musicOwner, panel.Page, .31f, .130f, .95f, .202f);
                panel.Borrow(musicRow, musicOwner, 0, 0, 1, 1);
                foreach (Transform child in musicOwner) if (child != musicRow) panel.Mask(child);
                foreach (var graphic in musicOwner.GetComponents<Graphic>()) panel.QuietGraphic(graphic);
                var nativeName = music.t_trackName;
                var valueText = panel.Label(musicRow, nativeName.text, .20f, .04f, .80f, .96f, 33, OpenDsPickerPanel.Ink, true);
                var fieldLayout = valueText.gameObject.AddComponent<LayoutElement>();
                fieldLayout.ignoreLayout = true;
                var originalField = nativeName.transform.parent;
                foreach (var graphic in originalField.GetComponentsInChildren<Graphic>(true)) panel.QuietGraphic(graphic);
                panel.Temporary(valueText.gameObject);
                panel.Follow(() => {if (valueText && nativeName && valueText.text != nativeName.text) valueText.text=nativeName.text;});
                RowLabel(english ? "Music" : "♪", .130f, .202f);
            }
            Footer(back, stage.btnConfirm, "Start run");
            panel.Rule(.376f);
            panel.MaskOldChildren(stage);
            navigation.Stage(stage, back, musicRow);
            if (returnFromChallenge == stage && challenge.GetButton().IsInteractable()) ButtonManager.ForceHoverButton(challenge);
            returnFromChallenge = null;
            return true;
        }

        private bool Character(CharacterMenu hero)
        {
            var list = hero.characterGridParent ? hero.characterGridParent.GetComponentInParent<ScrollRect>() : null;
            var grid = hero.characterGridParent ? hero.characterGridParent.GetComponent<GridLayoutGroup>() : null;
            var skins = hero.skinSelection;
            var font = TextIn(hero.b_confirm);
            if (!grid || !list || !skins || !skins.skinContainerPrefab || !font || !hero.b_back || !hero.b_hats) return false;
            panel = new OpenDsPickerPanel(hero, font, Caption(TextIn(hero.transform.Find("Header/Header/T_Title")), "Character"));
            foreach (var portrait in grid.GetComponentsInChildren<MyButtonCharacter>(true))
                if (portrait.hoverOverlay) panel.Mask(portrait.hoverOverlay.transform);
            var scroll = panel.Borrow(list.transform, panel.Page, .05f, .330f, .95f, .878f);
            var cell = grid.cellSize; var constraint = grid.constraint; int count = grid.constraintCount;
            var align = grid.childAlignment;
            grid.constraint = GridLayoutGroup.Constraint.FixedColumnCount; grid.constraintCount = 5;
            grid.childAlignment = TextAnchor.UpperCenter;
            panel.RestoreWith(() => { if (grid) {grid.constraint = constraint; grid.constraintCount = count; grid.cellSize = cell; grid.childAlignment = align;} });
            panel.Follow(() => {
                float width = (scroll.rect.width - grid.padding.horizontal - grid.spacing.x*4 - 20) / 5;
                if (width <= 0) return;
                float size = Mathf.Min(width, scroll.rect.height*.235f);
                var target = new Vector2(size, size);
                if ((grid.cellSize-target).sqrMagnitude > .1f) grid.cellSize = target;
            });
            panel.Rule(.320f);
            RowLabel(Caption(TextIn(skins.transform.Find("T_Header")), "Skin"), .224f, .308f);
            var skinRow = panel.Borrow(skins.transform, panel.Page, .28f, .223f, .95f, .307f);
            var cells = skins.skinContainerPrefab.transform.parent;
            panel.Borrow(cells, skinRow, 0, 0, 1, 1);
            foreach (Transform part in skinRow) if (part != cells) panel.Mask(part);
            var hat = hero.hatSelection ? hero.hatSelection.transform : hero.b_hats.transform.parent;
            panel.Borrow(hat, panel.Page, .28f, .139f, .95f, .213f);
            panel.Borrow(hero.b_hats.transform, hat, 0, 0, 1, 1);
            foreach (Transform part in hat) if (part != hero.b_hats.transform) panel.Mask(part);
            foreach (var graphic in hat.GetComponents<Graphic>()) panel.QuietGraphic(graphic);
            var nativeHat = hat.GetComponent<HatSelection>();
            if (nativeHat && nativeHat.t_hatName) {
                var source = nativeHat.t_hatName;
                var shown = panel.Style(hero.b_hats.GetButton(), source.text);
                shown.alignment=TextAlignmentOptions.MidlineRight;
                panel.Follow(() => {if (shown && source && shown.text!=source.text) shown.text=source.text;});
            }
            RowLabel(LocalizationUtility.GetLocalizedString("Unlockables","HAT","Hat"), .139f, .213f);
            var hats = hero.GetComponentInChildren<HatSelectionPopupWindow>(true);
            if (hats && hats.hatButtonPrefab) HatSheet(hats);
            Footer(hero.b_back.GetButton(), hero.b_confirm, "Continue");
            if (hero.b_purchase) {
                var label = TextIn(hero.b_purchase);
                panel.Borrow(hero.b_purchase.transform, panel.Page, .55f, .025f, .95f, .108f);
                if (label) {
                    var price = panel.Style(hero.b_purchase.GetButton(), label.text, true);
                    panel.Follow(() => {if (price && label && price.text!=label.text) price.text=label.text;});
                }
            }
            panel.MaskOldChildren(hero);
            navigation.Character(hero);
            returnFromChallenge = null;
            return true;
        }

        private void HatSheet(HatSelectionPopupWindow popup)
        {
            var back = BackIn(popup);
            var list = popup.hatButtonPrefab.transform.parent;
            var window = panel.Borrow(popup.transform, panel.Root, 0, 0, 1, 1);
            var page = panel.Layer(window, "Hat choices");
            panel.Label(page, LocalizationUtility.GetLocalizedString("Unlockables","HAT","Hat"), .05f, .90f, .95f, .978f, 60, OpenDsPickerPanel.Ink);
            panel.Borrow(list, page, .05f, .14f, .95f, .875f);
            if (back) Footer(back, null, "", page);
            foreach (Transform child in window) if (child != page) panel.Mask(child);
            foreach (var graphic in window.GetComponents<Graphic>()) panel.QuietGraphic(graphic);
        }

        private bool Challenges(ChallengesUi menu)
        {
            var list = menu.challengesSelectionGroup;
            var back = BackIn(menu);
            if (!list || !menu.btn_confirm || !menu.t_header || !back) return false;
            panel = new OpenDsPickerPanel(menu, menu.t_header, Caption(menu.t_header, "Challenge"));
            panel.Borrow(list.transform, panel.Page, .05f, .135f, .95f, .88f);
            Footer(back, menu.btn_confirm, "Done");
            panel.MaskOldChildren(menu);
            if (menu.mapSelectionUi && !menu.transform.IsChildOf(menu.mapSelectionUi.transform)) panel.Mask(menu.mapSelectionUi.transform);
            returnFromChallenge = menu.mapSelectionUi;
            navigation.Challenge(menu, back);
            return true;
        }

        internal bool Present(Component window)
        {
            if (!window) return false;
            if (Owner == window && panel != null) {panel.Tick(); navigation.Tick(); return true;}
            Restore();
            var locale = LocalizationSettings.SelectedLocale;
            english = !locale || locale.Identifier.Code.StartsWith("en", System.StringComparison.OrdinalIgnoreCase);
            bool ready = window is CharacterMenu hero ? Character(hero) :
                window is MapSelectionUi stage ? Stage(stage) : window is ChallengesUi challenges && Challenges(challenges);
            if (!ready) {Restore(); return false;}
            Owner = window;
            panel.AddFocusCorners();
            panel.Tick(); navigation.Tick();
            return true;
        }
        internal void Restore()
        {
            navigation.Restore();
            if (panel != null) panel.Restore();
            panel = null; Owner = null;
        }
    }
}
#endif
