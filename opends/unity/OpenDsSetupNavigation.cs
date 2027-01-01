// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System.Collections.Generic;
using Assets.Scripts.Managers;
using UnityEngine;
using UnityEngine.EventSystems;
using UnityEngine.UI;

namespace OpenDS
{
    // Link controls in visual reading order. The game still handles selecting,
    // confirming, unlocking and saving through the original button instances.
    internal sealed class OpenDsSetupNavigation
    {
        private sealed class Link { internal Navigation original, applied; }
        private readonly Dictionary<Button, Link> links = new Dictionary<Button, Link>();
        private readonly List<List<Button>> rows = new List<List<Button>>();
        private MapSelectionUi stage;
        private CharacterMenu hero;
        private ChallengesUi challenge;
        private Transform music;
        private Button back, start;
        private bool guarded, originalStart, built;
        private GameObject previousFocus;
        private Window previousWindow;

        internal void Stage(MapSelectionUi menu, Button cancel, Transform songs)
        { stage = menu; back = cancel; start = menu.btnConfirm.GetButton(); music = songs; }
        internal void Character(CharacterMenu menu)
        { hero = menu; back = menu.b_back.GetButton(); }
        internal void Challenge(ChallengesUi menu, Button cancel)
        { challenge = menu; back = cancel; }

        private void Set(Button button, Navigation nav)
        {
            var old = button.navigation;
            if (!links.TryGetValue(button, out var link)) {
                link = new Link { original = old };
                links.Add(button, link);
            } else if (!old.Equals(link.applied)) link.original = old;
            if (!nav.Equals(old)) button.navigation = nav;
            link.applied = nav;
        }
        private void Row(params Button[] buttons)
        {
            var row = new List<Button>();
            foreach (var b in buttons) if (b && b.isActiveAndEnabled && b.IsInteractable()) row.Add(b);
            if (row.Count != 0) rows.Add(row);
        }
        private void Grid<T>(Component root, int columns) where T : MyButton
        {
            if (!root) return;
            List<Button> line = null;
            foreach (var item in root.GetComponentsInChildren<T>(false)) {
                var b = item.GetButton();
                if (!b || !b.isActiveAndEnabled) continue;
                if (line == null || line.Count == columns) { line = new List<Button>(); rows.Add(line); }
                line.Add(b);
            }
        }
        private static Button Near(List<Button> row, int index) => row[Mathf.Min(index, row.Count - 1)];
        private void Build()
        {
            rows.Clear();
            var hats = WindowManager.activeWindow as HatSelectionPopupWindow;
            if (hero && hats && hats.isActiveAndEnabled && hats.transform.IsChildOf(hero.transform)) {
                Grid<MyButtonHat>(hats, 4);
                var close = hats.GetComponentInChildren<BackEscape>();
                if (close) Row(close.GetComponent<Button>());
            } else if (hero) {
                Grid<MyButtonCharacter>(hero.characterGridParent, 5);
                Grid<SkinContainer>(hero.skinSelection, int.MaxValue);
                Row(hero.b_hats.GetButton());
                Row(back, hero.b_confirm.GetButton(), hero.b_purchase ? hero.b_purchase.GetButton() : null);
            } else if (stage) {
                Grid<SelectionGroupToggleSingleButton>(stage.mapSelectionGroup, 1);
                Grid<SelectionGroupToggleSingleButtonTier>(stage.tierSelectionGroup, int.MaxValue);
                Row(stage.mapStatsWindow.btnChallenges.GetButton());
                if (music) Row(music.GetComponentsInChildren<Button>(false));
                Row(back, start);
            } else if (challenge) {
                Grid<SelectionGroupToggleSingleButtonChallenge>(challenge.challengesSelectionGroup, 1);
                Row(back, challenge.btn_confirm.GetButton());
            }
            for (int r = 0; r < rows.Count; r++)
                for (int c = 0; c < rows[r].Count; c++) {
                    var row = rows[r]; var b = row[c];
                    var nav = new Navigation {mode=Navigation.Mode.Explicit};
                    if (r > 0) nav.selectOnUp = Near(rows[r-1], c);
                    if (r+1 < rows.Count) {
                        var next = rows[r+1];
                        // Prefer Continue / Start run / Buy over Back when pressing Down into the footer.
                        bool footer = r + 1 == rows.Count - 1 && next.Count >= 2 && next[0] == back;
                        nav.selectOnDown = footer ? next[1] : Near(next, c);
                    }
                    if (c > 0) nav.selectOnLeft = row[c-1];
                    if (c+1 < row.Count) nav.selectOnRight = row[c+1];
                    if (stage && b.GetComponent<MapEntry>()) {
                        var active = stage.tierSelectionGroup.GetButton(stage.tierSelectionGroup.GetSelectedIndex());
                        if (active) nav.selectOnRight = active.GetButton();
                    }
                    if (stage && c==0 && b.GetComponent<SelectionGroupToggleSingleButtonTier>()) {
                        var active = stage.mapSelectionGroup.GetButton(stage.mapSelectionGroup.GetSelectedIndex());
                        if (active) nav.selectOnLeft = active.GetButton();
                    }
                    Set(b, nav);
                }
        }
        private void GuardStart(bool block)
        {
            if (!start || guarded == block) return;
            if (block) { originalStart = start.interactable; start.interactable = false; }
            else start.interactable = originalStart;
            guarded = block;
        }
        internal void Tick()
        {
            var focus = EventSystem.current ? EventSystem.current.currentSelectedGameObject : null;
            var window = WindowManager.activeWindow;
            if (built && previousFocus == focus && previousWindow == window) return;
            built = true; previousFocus = focus; previousWindow = window;
            if (stage && focus) {
                var tile = focus.GetComponent<SelectionGroupToggleSingleButton>();
                if (tile && (tile.GetComponent<MapEntry>() || tile is SelectionGroupToggleSingleButtonTier))
                    GuardStart(!tile.canSelect);
            }
            Build();
        }
        internal void Restore()
        {
            GuardStart(false);
            foreach (var item in links)
                if (item.Key && item.Key.navigation.Equals(item.Value.applied)) item.Key.navigation = item.Value.original;
            links.Clear(); rows.Clear(); built = false; previousFocus = null; previousWindow = null;
            stage = null; hero = null; challenge = null; music = null; back = start = null;
        }
    }
}
#endif
