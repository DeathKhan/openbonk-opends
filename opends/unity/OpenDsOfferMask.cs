// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using UnityEngine;

namespace OpenDS
{
    // Leave the encounter and its layout alive. Only the offer column and
    // selection arrow travel to the panel. Stats and inventory stay on top.
    internal sealed class OpenDsOfferMask
    {
        private readonly OpenDsPanelLayer picker = new OpenDsPanelLayer(), arrow = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer[] reward = new OpenDsPanelLayer[8];
        internal OpenDsOfferMask()
        {
            for (int i=0; i<reward.Length; i++) reward[i] = new OpenDsPanelLayer();
        }
        private ChestWindowUi previousChest;
        private UnityEngine.UI.Image fill;
        private void FillTray(RectTransform tray, Camera camera)
        {
            if (fill || !camera || !tray || !tray.parent) return;
            // Match the camera clear color without scaling the chest render.
            var go=new GameObject("OpenDS Chest Background",typeof(RectTransform),typeof(UnityEngine.UI.Image));
            go.layer=tray.gameObject.layer;
            fill=go.GetComponent<UnityEngine.UI.Image>();
            fill.raycastTarget=false;
            var color=camera.backgroundColor;
            color.a=1;
            fill.color=color;
            var rect=fill.rectTransform;
            rect.SetParent(tray.parent,false);
            rect.SetAsFirstSibling();
            rect.anchorMin=tray.anchorMin;
            rect.anchorMax=tray.anchorMax;
            rect.offsetMin=tray.offsetMin;
            rect.offsetMax=tray.offsetMax+Vector2.up;
        }
        private void RestoreReward()
        {
            if (fill) { fill.enabled=false; Object.Destroy(fill.gameObject); fill=null; }
            previousChest=null;
            foreach (var part in reward) part.Restore();
        }
        internal void Restore() { picker.Restore(); arrow.Restore(); RestoreReward(); }

        internal void PresentDecision(Component panel)
        {
            RestoreReward();
            arrow.Restore();
            picker.Hide(panel.transform);
        }
        internal void Present(ChestWindowUi chest)
        {
            picker.Restore();
            if(previousChest!=chest) RestoreReward();
            previousChest=chest;
            // The gray strip and its border are siblings of Buttons. Only
            // hide this known tray, never a common ancestor of the animation.
            Transform buttons = chest.b_open ? chest.b_open.transform.parent : null;
            Transform tray = buttons ? buttons.parent : null;
            bool known = tray && tray.name=="Footer" && buttons.name=="Buttons" &&
                chest.b_take && chest.b_take.transform.parent==buttons &&
                (!chest.b_leave || chest.b_leave.transform.parent==buttons) &&
                (!chest.b_banish || chest.b_banish.transform.parent==buttons);
            reward[7].Hide(known ? tray : null);
            if(known && chest.chestOpening) FillTray(tray as RectTransform,chest.chestOpening.cam);
            HideReward(0, chest.b_open);
            HideReward(1, chest.b_take);
            HideReward(2, chest.b_banish);
            HideReward(3, chest.b_leave);
            HideReward(4, chest.t_itemName);
            HideReward(5, chest.t_itemRarity);
            HideReward(6, chest.t_itemDesc);
            var cursor = AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            arrow.Hide(cursor ? cursor.rectTransform : null);
        }

        // During the roll there is deliberately no command token. Continue
        // masking only a tray we already handed off, never a new encounter.
        internal bool Rolling(ChestWindowUi chest)
        {
            return chest && chest==previousChest && !Active(chest.b_open) && !Active(chest.b_take)
                && !Active(chest.b_leave) && !Active(chest.b_banish);
        }
        private static bool Active(MyButton target) => target && target.gameObject.activeInHierarchy
            && target.GetButton() && target.GetButton().IsInteractable();

        private void HideReward(int i, Component target)
        {
            reward[i].Hide(target && target.gameObject.activeInHierarchy ? target.transform : null);
        }

        // Only the synchronous game-side hit test can see through the mask.
        // Touches on the visible inventory must never press an invisible card.
        internal void Inspect(bool inspecting)
        {
            picker.Inspect(inspecting);
            foreach (var part in reward) part.Inspect(inspecting);
        }

        internal void Present(LevelupScreen level)
        {
            if (!level) { Restore(); return; }
            RestoreReward();
            Transform root = level.t_title.transform;
            foreach (var row in level.upgradePicker.buttons) {
                if (!row || !row.gameObject.activeInHierarchy) continue;
                while (root && !row.transform.IsChildOf(root)) root = root.parent;
            }
            if (!root || level.upgradeInventoryUi.transform.IsChildOf(root) ||
                !root.IsChildOf(level.window.transform)) { Restore(); return; }
            picker.Hide(root);
            var cursor = AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            arrow.Hide(cursor ? cursor.rectTransform : null);
        }
    }
}
#endif
