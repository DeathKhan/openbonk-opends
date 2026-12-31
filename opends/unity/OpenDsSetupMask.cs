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

        internal bool Covers(Transform target) => group && group.transform == target;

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

    // Borrow the live logo and its animated Funfact child while the menu is
    // below. Moving the existing object keeps the same line through tab changes.
    internal sealed class OpenDsTitleScene
    {
        private RectTransform logo;
        private Transform originalParent;
        private int index;
        private Vector2 min, max;
        private Vector3 position,originalScale;
        private Vector2 canvasSize;
        private Bounds logoBounds;
        private readonly OpenDsPanelLayer content=new OpenDsPanelLayer();
        internal void Inspect(bool active) => content.Inspect(active);

        internal void Present(MainMenu menu, bool lower)
        {
            if (!lower || !menu || !menu.tabMenu || !menu.isActiveAndEnabled) { Restore();return; }
            var tab=menu.tabMenu.transform;
            if (logo && originalParent==tab) { Fit();return; }
            Restore();
            if (!tab.parent || !tab.parent.gameObject.activeInHierarchy) return;
            var target=tab.Find("Logo") as RectTransform;
            if (!target || !target.Find("Funfact")) return;
            logo=target;
            originalParent=tab;
            originalScale=logo.localScale;
            index=logo.GetSiblingIndex();
            min=logo.anchorMin;max=logo.anchorMax;position=logo.anchoredPosition3D;
            logo.SetParent(tab.parent,false);
            logo.SetAsFirstSibling();
            logo.anchorMin=logo.anchorMax=new Vector2(.5f,.5f);
            logoBounds=RectTransformUtility.CalculateRelativeRectTransformBounds(logo,logo);
            canvasSize=Vector2.zero;
            Fit();
            content.Hide(tab.Find("Content"));
        }
        private void Fit()
        {
            var parent=logo.parent as RectTransform;
            if (!parent || canvasSize==parent.rect.size) return;
            canvasSize=parent.rect.size;
            if (canvasSize.x<=0 || canvasSize.y<=0 || logoBounds.size.x<=0 || logoBounds.size.y<=0) return;
            // Limit both dimensions so wide external displays keep the full line.
            float scale=Mathf.Min(.54f*canvasSize.x/logoBounds.size.x,.43f*canvasSize.y/logoBounds.size.y);
            logo.localScale=Vector3.one*scale;
            logo.anchoredPosition3D=-logoBounds.center*scale;
        }
        internal void Restore()
        {
            content.Restore();
            if (logo && originalParent) {
                logo.SetParent(originalParent,false);
                logo.SetSiblingIndex(index);
                logo.anchorMin=min;logo.anchorMax=max;logo.anchoredPosition3D=position;
                logo.localScale=originalScale;
            }
            logo=null;originalParent=null;
        }
    }

    // Move only text that has an acknowledged lower-screen counterpart.
    // Keep the grid, cosmetics, prices and all real submit controls in Unity.
    internal sealed class OpenDsSetupMask
    {
        internal bool HasTitle {get;private set;}
        readonly OpenDsStageScene stageScene=new OpenDsStageScene();
        internal bool Stage(MapSelectionUi stage) {RestoreTitle();return stageScene.Present(stage);}
        internal bool Challenges(ChallengesUi window) {RestoreTitle();return stageScene.Challenges(window);}
        private readonly OpenDsPanelLayer description = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer requirements = new OpenDsPanelLayer();
        private readonly List<OpenDsPanelLayer> menu = new List<OpenDsPanelLayer>();
        private readonly OpenDsPanelLayer cursor = new OpenDsPanelLayer();
        internal void TitleButton(int index, Button target) {
            // Reservation enumerates hierarchy order. The acknowledged menu
            // uses screen order. Never release a live button just to reorder it:
            // Unity defers Destroy(CanvasGroup) until just before rendering.
            var transform=target.transform;
            for(int i=index;i<menu.Count;i++) {
                if(!menu[i].Covers(transform))continue;
                var match=menu[i];menu[i]=menu[index];menu[index]=match;
                match.Hide(transform);
                return;
            }
            menu.Insert(index,new OpenDsPanelLayer());
            menu[index].Hide(transform);
        }
        private readonly OpenDsPanelLayer standings = new OpenDsPanelLayer();
        internal void TitleReady(int count, Transform board) {
            stageScene.Restore();
            HasTitle=count>0;
            standings.Hide(board);
            for(int i=count;i<menu.Count;i++)menu[i].Restore();
            if(count<menu.Count)menu.RemoveRange(count,menu.Count-count);
            var arrow=AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            cursor.Hide(arrow ? arrow.rectTransform : null);
        }
        internal void Inspect(bool inspecting) {
            stageScene.Inspect(inspecting);
            foreach(var part in menu)part.Inspect(inspecting);
        }
        private void RestoreTitle() {
            HasTitle=false;
            foreach(var part in menu)part.Restore();
            menu.Clear();
            cursor.Restore();
            standings.Restore();
        }

        internal bool Unlock(UnlocksFooter footer)
        {
            stageScene.Restore();
            RestoreTitle();
            description.Hide(footer.t_unlockDescription ? footer.t_unlockDescription.transform : null);
            requirements.Hide(footer.requirementsContainer ? footer.requirementsContainer.transform : null);
            return true;
        }

        internal void Restore()
        {
            description.Restore();
            requirements.Restore();
            stageScene.Restore();
            RestoreTitle();
        }
    }
}
#endif
