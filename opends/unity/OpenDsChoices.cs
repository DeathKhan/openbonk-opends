// SPDX-License-Identifier: GPL-3.0-or-later
#if UNITY_ANDROID && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using Assets.Scripts.Managers;
using UnityEngine;
using UnityEngine.UI;
using UnityEngine.EventSystems;
using TMPro;

namespace OpenDS
{
    internal sealed class OpenDsChoices
    {
        private readonly List<Button> buttons = new List<Button>();
        private readonly List<string> captions = new List<string>();
        private readonly List<RaycastResult> hits = new List<RaycastResult>();
        private int serial = 4;
        internal int[] Tokens { get; private set; } = Array.Empty<int>();
        internal string[] Labels { get; private set; } = Array.Empty<string>();
        internal string Title { get; private set; } = "";

        private bool Accessible(Button b)
        {
            if (!b || !b.isActiveAndEnabled || !b.IsInteractable() || !EventSystem.current) return false;
            var toggle = b.GetComponent<SelectionGroupToggleSingleButton>();
            if (toggle && !toggle.canSelect) return false;
            var character = b.GetComponent<MyButtonCharacter>();
            if (character && !character.canUseCharacter) return false;
            Canvas canvas = b.GetComponentInParent<Canvas>();
            if (!canvas) return false;
            RectTransform rect = (RectTransform)b.transform;
            Vector2 pos = RectTransformUtility.WorldToScreenPoint(
                canvas.renderMode == RenderMode.ScreenSpaceOverlay ? null : canvas.worldCamera,
                rect.TransformPoint(rect.rect.center));
            hits.Clear();
            EventSystem.current.RaycastAll(new PointerEventData(EventSystem.current) { position = pos }, hits);
            return hits.Count > 0 && hits[0].gameObject.GetComponentInParent<Button>() == b;
        }

        private string Caption(Button b)
        {
            var character = b.GetComponent<MyButtonCharacter>();
            if (character && character.characterData) return character.characterData.eCharacter.ToString();
            var entry = b.GetComponent<MapEntry>();
            if (entry && entry.mapData) return entry.mapData.eMap.ToString();
            var label = b.GetComponentInChildren<TMP_Text>();
            if (label && !string.IsNullOrWhiteSpace(label.text)) return label.GetParsedText().Trim();
            var legacy = b.GetComponentInChildren<Text>();
            return legacy ? legacy.text.Trim() : "";
        }

        internal void Refresh()
        {
            var next = new List<Button>();
            var names = new List<string>();
            if (ButtonManager.enabled)
            {
                foreach (var b in UnityEngine.Object.FindObjectsByType<Button>(FindObjectsSortMode.None))
                {
                    if (!b.isActiveAndEnabled || !b.IsInteractable()) continue;
                    string label = Caption(b);
                    if (label.Length == 0 || !Accessible(b)) continue;
                    next.Add(b);
                }
            }
            next.Sort((a,b) => {
                int y = b.transform.position.y.CompareTo(a.transform.position.y);
                return y != 0 ? y : a.transform.position.x.CompareTo(b.transform.position.x);
            });
            foreach (var b in next) names.Add(Caption(b));
            bool changed = buttons.Count != next.Count;
            for (int i = 0; !changed && i < next.Count; i++)
                changed = buttons[i] != next[i] || captions[i] != names[i];
            if (!changed) return;
            buttons.Clear(); buttons.AddRange(next);
            captions.Clear(); captions.AddRange(names);
            Labels = names.ToArray();
            Tokens = new int[buttons.Count];
            for (int i = 0; i < Tokens.Length; ++i) Tokens[i] = ++serial;
            Title = buttons.Count == 0 ? "" :
                UnityEngine.Object.FindFirstObjectByType<CharacterMenu>() ? "Character" :
                UnityEngine.Object.FindFirstObjectByType<MapSelectionUi>() ? "Stage" :
                MapController.IsMainMenu() ? "Megabonk" : "Choose";
        }

        internal void Invoke(int token)
        {
            int i = Array.IndexOf(Tokens, token);
            if (i < 0 || !ButtonManager.enabled) return;
            Button b = buttons[i];
            if (!Accessible(b) || Caption(b) != captions[i]) return;
            var character = b.GetComponent<MyButtonCharacter>();
            if (character) ButtonManager.ForceHoverButton(character);
            else b.OnSubmit(new BaseEventData(EventSystem.current));
        }
    }
}
#endif
