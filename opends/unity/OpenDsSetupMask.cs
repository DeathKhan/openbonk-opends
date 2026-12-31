// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using UnityEngine;
using UnityEngine.UI;
using System.Collections.Generic;
using Assets.Scripts.UI.Mouse;

namespace OpenDS
{
    internal sealed class OpenDsPanelLayer
    {
        private CanvasGroup group;
        private readonly List<ToolTipsText> tips = new List<ToolTipsText>();
        private bool originalRaycasts, owned;
        private float originalAlpha;
        private LayoutElement layout;
        private bool createdLayout, ignored;

        internal void Hide(Transform target, bool collapse = false)
        {
            if (!target) { Restore(); return; }
            if (!group || group.transform != target) {
                Restore();
                group = target.GetComponent<CanvasGroup>();
                owned = !group;
                if (owned) group = target.gameObject.AddComponent<CanvasGroup>();
                if (!group) return;
                if (collapse) {
                    layout = target.GetComponent<LayoutElement>();
                    createdLayout = !layout;
                    if (createdLayout) layout = target.gameObject.AddComponent<LayoutElement>();
                    if (layout) {
                        ignored = layout.ignoreLayout;
                        layout.ignoreLayout = true;
                    }
                }
                originalAlpha = group.alpha;
                originalRaycasts = group.blocksRaycasts;
                // TMP link hover polls the pointer directly, outside the EventSystem.
                foreach (var tip in target.GetComponentsInChildren<ToolTipsText>(true)) {
                    if (!tip.enabled) continue;
                    tips.Add(tip);
                    tip.enabled = false;
                }
            }
            group.alpha = 0;
            group.blocksRaycasts = false;
        }

        internal void Inspect(bool inspecting)
        {
            if (group) group.blocksRaycasts = inspecting && originalRaycasts;
        }

        internal void Restore()
        {
            if (layout) {
                layout.ignoreLayout = ignored;
                if (createdLayout) Object.Destroy(layout);
            }
            layout = null;
            if (group) {
                group.alpha = originalAlpha;
                group.blocksRaycasts = originalRaycasts;
                if (owned) Object.Destroy(group);
            }
            foreach (var tip in tips) if (tip) tip.enabled = true;
            tips.Clear();
            group = null;
        }
    }

    // Move only text that has an acknowledged lower-screen counterpart.
    // Keep the grid, cosmetics, prices and all real submit controls in Unity.
    internal sealed class OpenDsSetupMask
    {
        private readonly OpenDsPanelLayer description = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer requirements = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer weapon = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer passive = new OpenDsPanelLayer();
        private CharacterInfoUI info;
        private readonly List<OpenDsPanelLayer> menu = new List<OpenDsPanelLayer>();
        private readonly OpenDsPanelLayer cursor = new OpenDsPanelLayer();
        internal void TitleButton(int index, Button target) {
            if(index==menu.Count)menu.Add(new OpenDsPanelLayer());
            menu[index].Hide(target.transform);
        }
        private readonly OpenDsPanelLayer standings = new OpenDsPanelLayer();
        internal void TitleReady(int count, Transform board) {
            standings.Hide(board);
            for(int i=count;i<menu.Count;i++)menu[i].Restore();
            var arrow=AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            cursor.Hide(arrow ? arrow.rectTransform : null);
        }
        internal void Inspect(bool inspecting) {
            foreach(var part in menu)part.Inspect(inspecting);
        }
        private void RestoreTitle() {
            foreach(var part in menu)part.Restore();
            cursor.Restore();
            standings.Restore();
        }

        internal bool Character(CharacterMenu menu)
        {
            RestoreTitle();
            if (!info || info.characterMenu != menu || !info.isActiveAndEnabled)
                info = menu.GetComponentInChildren<CharacterInfoUI>();
            if (!info || info.characterMenu != menu || !info.isActiveAndEnabled) return false;
            description.Hide(info.t_description ? info.t_description.transform : null, true);
            requirements.Hide(info.reqContainer ? info.reqContainer.transform : null, true);
            weapon.Hide(GearGroup(info.t_weaponName, info.t_weaponDesc), true);
            passive.Hide(GearGroup(info.t_passiveName, info.t_passiveDesc), true);
            return true;
        }

        private Transform GearGroup(Component title, Component detail)
        {
            // A different game layout must never hide a shared panel ancestor.
            if (!title || !detail || !title.transform.parent) return null;
            var group = title.transform.parent;
            if (group != detail.transform.parent || group == info.transform ||
                (info.skinSelection && info.skinSelection.transform.IsChildOf(group)) ||
                (info.t_name && info.t_name.transform.IsChildOf(group))) return null;
            return group;
        }

        internal bool Unlock(UnlocksFooter footer)
        {
            RestoreTitle();
            weapon.Restore();
            passive.Restore();
            description.Hide(footer.t_unlockDescription ? footer.t_unlockDescription.transform : null);
            requirements.Hide(footer.requirementsContainer ? footer.requirementsContainer.transform : null);
            return true;
        }

        internal void Restore()
        {
            description.Restore();
            requirements.Restore();
            RestoreTitle();
            weapon.Restore();
            passive.Restore();
        }
    }
}
#endif
