// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace OpenDS
{
    // Renders the game's actual ParticleSystems (e.g. Levelup -> TreasureCircleRays,
    // CrystalBlueFountain, Sparkle, Sparks) onto CanvasRenderer using their real
    // ParticleSystemRenderer materials (Atlas01Glow_UI.mat / atlas01.png).
    // Replaces the stubbed Coffee.UIParticle.dll on Android.
    internal sealed class OpenDsGameParticleBridge : MonoBehaviour
    {
        private static Camera bakeCam;
        private readonly System.Collections.Generic.List<Entry> entries = new System.Collections.Generic.List<Entry>();

        private sealed class Entry
        {
            public ParticleSystem ps;
            public ParticleSystemRenderer psr;
            public CanvasRenderer cr;
            public Mesh mesh;
            public GameObject holder;
        }

        private static Camera GetBakeCamera()
        {
            if (bakeCam) return bakeCam;
            var go = new GameObject("OpenDS Particle Bake Camera");
            DontDestroyOnLoad(go);
            go.hideFlags = HideFlags.HideAndDontSave;
            bakeCam = go.AddComponent<Camera>();
            bakeCam.enabled = false;
            bakeCam.orthographic = true;
            bakeCam.orthographicSize = 540f;
            bakeCam.nearClipPlane = 0.01f;
            bakeCam.farClipPlane = 10000f;
            return bakeCam;
        }

        internal static void Attach(GameObject effectsRoot)
        {
            if (!effectsRoot) return;
            Transform container = effectsRoot.transform.parent;
            if (container && container.name == "Particles_UI")
            {
                for (int i = 0; i < container.childCount; i++)
                    AttachOne(container.GetChild(i).gameObject);
            }
            else
            {
                AttachOne(effectsRoot);
            }
        }

        private static void AttachOne(GameObject root)
        {
            if (!root) return;
            var bridge = root.GetComponent<OpenDsGameParticleBridge>();
            if (!bridge) bridge = root.AddComponent<OpenDsGameParticleBridge>();
            bridge.RefreshChildren();
        }

        private void RefreshChildren()
        {
            if (entries.Count > 0) return;
            var systems = GetComponentsInChildren<ParticleSystem>(true);
            for (int i = 0; i < systems.Length; i++)
            {
                var ps = systems[i];
                if (!ps) continue;
                var psr = ps.GetComponent<ParticleSystemRenderer>();
                if (!psr || !psr.sharedMaterial) continue;

                // Parent directly under the ParticleSystem so CanvasRenderer inherits its
                // exact Canvas position, rotation, ScaleOnAwake, and localScale, while
                // BakeMesh(..., useTransform: false) bakes vertices in PS local space.
                var holder = new GameObject("OpenDS_UIP_" + ps.name, typeof(RectTransform), typeof(CanvasRenderer));
                holder.layer = gameObject.layer;
                var rt = (RectTransform)holder.transform;
                rt.SetParent(ps.transform, false);
                rt.localPosition = Vector3.zero;
                rt.localRotation = Quaternion.identity;
                rt.localScale = new Vector3(2f, 2f, 2f); // Matches Levelup UIParticle.m_Scale3D = (2,2,2)

                var cr = holder.GetComponent<CanvasRenderer>();
                cr.cull = false;
                cr.materialCount = 1;
                cr.SetMaterial(psr.sharedMaterial, 0);
                cr.SetColor(Color.white);
                cr.SetAlpha(1f);

                var mesh = new Mesh { name = "OpenDS_UIP_" + ps.name };
                mesh.MarkDynamic();
                entries.Add(new Entry { ps = ps, psr = psr, cr = cr, mesh = mesh, holder = holder });
            }
        }

        private void OnEnable()
        {
            RefreshChildren();
            for (int i = 0; i < entries.Count; i++)
            {
                var e = entries[i];
                if (e.ps && !e.ps.isPlaying) e.ps.Play(true);
            }
        }

        private void LateUpdate()
        {
            if (entries.Count == 0) return;
            var cam = GetBakeCamera();
            cam.transform.rotation = Quaternion.identity;

            for (int i = 0; i < entries.Count; i++)
            {
                var e = entries[i];
                if (!e.ps || !e.psr || !e.cr || !e.mesh) continue;
                e.mesh.Clear();
                if (e.ps.gameObject.activeInHierarchy && e.ps.particleCount > 0)
                {
                    var p = e.ps.transform.position;
                    cam.transform.position = new Vector3(p.x, p.y, p.z - 500f);
                    e.psr.BakeMesh(e.mesh, cam, false);
                    e.cr.cull = false;
                    e.cr.materialCount = 1;
                    e.cr.SetMaterial(e.psr.sharedMaterial, 0);
                    e.cr.SetColor(Color.white);
                    e.cr.SetAlpha(1f);
                    e.cr.SetMesh(e.mesh);
                }
                else
                {
                    e.cr.SetMesh(e.mesh);
                }
            }
        }

        private void OnDestroy()
        {
            for (int i = 0; i < entries.Count; i++)
            {
                if (entries[i].mesh) Destroy(entries[i].mesh);
                if (entries[i].holder) Destroy(entries[i].holder);
            }
            entries.Clear();
        }
    }

    // Crisp geometric downward arrow animated via RectTransform (zero per-frame mesh rebuilds).
    internal sealed class OpenDsDownArrow : MaskableGraphic
    {
        private void Update()
        {
            var pos = rectTransform.anchoredPosition;
            pos.y = -Mathf.Sin(Time.unscaledTime * 4.2f) * 3.5f;
            rectTransform.anchoredPosition = pos;
        }

        protected override void OnPopulateMesh(VertexHelper vh)
        {
            vh.Clear();
            var r = GetPixelAdjustedRect();
            float w = r.width, h = r.height;
            if (w <= 2f || h <= 2f) return;
            float cx = r.center.x, cy = r.center.y;
            float shaftHalf = Mathf.Max(2.5f, w * 0.13f);
            float top = cy + h * 0.36f;
            float neck = cy - h * 0.04f;
            float tip = cy - h * 0.42f;
            float headHalf = Mathf.Max(shaftHalf * 2.2f, w * 0.36f);
            // Shaft
            int v = vh.currentVertCount;
            vh.AddVert(new Vector3(cx - shaftHalf, top), color, Vector2.zero);
            vh.AddVert(new Vector3(cx + shaftHalf, top), color, Vector2.zero);
            vh.AddVert(new Vector3(cx + shaftHalf, neck), color, Vector2.zero);
            vh.AddVert(new Vector3(cx - shaftHalf, neck), color, Vector2.zero);
            vh.AddTriangle(v, v + 1, v + 2);
            vh.AddTriangle(v, v + 2, v + 3);
            // Arrowhead
            int h0 = vh.currentVertCount;
            vh.AddVert(new Vector3(cx - headHalf, neck), color, Vector2.zero);
            vh.AddVert(new Vector3(cx + headHalf, neck), color, Vector2.zero);
            vh.AddVert(new Vector3(cx, tip), color, Vector2.zero);
            vh.AddTriangle(h0, h0 + 1, h0 + 2);
        }
    }

    // Leave the encounter and its layout alive. Only the offer column and
    // selection arrow travel to the panel. Stats, inventory and the game's
    // own UI particles/rays stay on top, with a Megabonk-styled cue pointing below.
    internal sealed class OpenDsOfferMask
    {
        private readonly OpenDsPanelLayer picker = new OpenDsPanelLayer(), arrow = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer[] reward = new OpenDsPanelLayer[8];
        private GameObject cueRoot;
        private Component cueOwner;
        private TMP_Text cueTitle;
        private static Sprite borderSprite;
        private static bool spritesLoaded;

        internal OpenDsOfferMask()
        {
            for (int i=0; i<reward.Length; i++) reward[i] = new OpenDsPanelLayer();
        }

        private static void EnsureSprites()
        {
            if (spritesLoaded) return;
            spritesLoaded = true;
            foreach (var s in Resources.FindObjectsOfTypeAll<Sprite>())
            {
                if (!s) continue;
                if (s.name == "BorderOnly" && !borderSprite) borderSprite = s;
            }
        }

        private void ClearCue()
        {
            if (cueRoot) { cueRoot.SetActive(false); Object.Destroy(cueRoot); cueRoot = null; }
            cueOwner = null;
            cueTitle = null;
        }

        private static TMP_Text FindFontSource(Component owner)
        {
            if (owner)
            {
                var t = owner.GetComponentInChildren<TMP_Text>(true);
                if (t && t.font) return t;
            }
            var all = Resources.FindObjectsOfTypeAll<TMP_Text>();
            for (int i = 0; i < all.Length; i++)
                if (all[i] && all[i].font) return all[i];
            return null;
        }

        private void ShowCue(Component owner, Transform hostParent, string heading, bool chestMode)
        {
            if (!owner || !hostParent) { ClearCue(); return; }
            string cleanHeading = string.IsNullOrWhiteSpace(heading) ? "Choose" : OpenDsHeroes.Plain(heading);
            if (cueOwner == owner && cueRoot)
            {
                if (cueTitle && cueTitle.text != cleanHeading) cueTitle.text = cleanHeading;
                return;
            }
            ClearCue();
            EnsureSprites();
            var fontSrc = FindFontSource(owner);
            cueOwner = owner;

            // Centered (or lower-center for chest) Megabonk-styled cue box pointing to the lower display.
            cueRoot = new GameObject("OpenDS Lower Screen Cue", typeof(RectTransform));
            var box = (RectTransform)cueRoot.transform;
            box.SetParent(hostParent, false);
            box.SetAsLastSibling();
            if (chestMode)
            {
                box.anchorMin = new Vector2(0.36f, 0.06f);
                box.anchorMax = new Vector2(0.64f, 0.22f);
            }
            else
            {
                box.anchorMin = new Vector2(0.36f, 0.40f);
                box.anchorMax = new Vector2(0.64f, 0.60f);
            }
            box.offsetMin = box.offsetMax = Vector2.zero;

            var bg = cueRoot.AddComponent<Image>();
            bg.color = new Color32(22, 34, 30, 255);
            bg.raycastTarget = false;

            var borderObj = new GameObject("Border", typeof(RectTransform));
            var borderRect = (RectTransform)borderObj.transform;
            borderRect.SetParent(box, false);
            borderRect.anchorMin = Vector2.zero; borderRect.anchorMax = Vector2.one;
            borderRect.offsetMin = borderRect.offsetMax = Vector2.zero;
            if (borderSprite)
            {
                var bi = borderObj.AddComponent<Image>();
                bi.sprite = borderSprite; bi.type = Image.Type.Sliced;
                bi.color = Color.white; bi.raycastTarget = false;
            }
            else
            {
                var frame = borderObj.AddComponent<OpenDsControlFrame>();
                frame.color = new Color32(236, 192, 103, 255);
                frame.raycastTarget = false;
            }

            if (fontSrc)
            {
                var titleObj = new GameObject("Title", typeof(RectTransform));
                var titleRect = (RectTransform)titleObj.transform;
                titleRect.SetParent(box, false);
                titleRect.anchorMin = new Vector2(0.06f, 0.56f);
                titleRect.anchorMax = new Vector2(0.94f, 0.92f);
                titleRect.offsetMin = titleRect.offsetMax = Vector2.zero;
                cueTitle = titleObj.AddComponent<TextMeshProUGUI>();
                cueTitle.font = fontSrc.font;
                cueTitle.fontSharedMaterial = fontSrc.fontSharedMaterial;
                cueTitle.color = OpenDsPickerPanel.Gold;
                cueTitle.alignment = TextAlignmentOptions.Center;
                cueTitle.enableAutoSizing = true;
                cueTitle.fontSizeMin = 18;
                cueTitle.fontSizeMax = chestMode ? 32 : 40;
                cueTitle.raycastTarget = false;
                cueTitle.text = cleanHeading;

                var subObj = new GameObject("Subtitle", typeof(RectTransform));
                var subRect = (RectTransform)subObj.transform;
                subRect.SetParent(box, false);
                subRect.anchorMin = new Vector2(0.06f, 0.34f);
                subRect.anchorMax = new Vector2(0.94f, 0.56f);
                subRect.offsetMin = subRect.offsetMax = Vector2.zero;
                var sub = subObj.AddComponent<TextMeshProUGUI>();
                sub.font = fontSrc.font;
                sub.fontSharedMaterial = fontSrc.fontSharedMaterial;
                sub.color = OpenDsPickerPanel.Ink;
                sub.alignment = TextAlignmentOptions.Center;
                sub.enableAutoSizing = true;
                sub.fontSizeMin = 14;
                sub.fontSizeMax = chestMode ? 22 : 26;
                sub.raycastTarget = false;
                sub.text = "Choose below";
            }

            var arrowObj = new GameObject("Down Arrow", typeof(RectTransform));
            var arrowRect = (RectTransform)arrowObj.transform;
            arrowRect.SetParent(box, false);
            arrowRect.anchorMin = new Vector2(0.42f, 0.06f);
            arrowRect.anchorMax = new Vector2(0.58f, 0.34f);
            arrowRect.offsetMin = arrowRect.offsetMax = Vector2.zero;
            var downArrow = arrowObj.AddComponent<OpenDsDownArrow>();
            downArrow.color = OpenDsPickerPanel.Gold;
            downArrow.raycastTarget = false;
        }

        private ChestWindowUi previousChest;
        private RawImage fill;
        private void FillTray(RectTransform tray, Camera camera)
        {
            if (fill || !camera || !tray || !tray.parent) return;
            // Sample the actual chest render through the same UI material. A
            // camera clear color can differ after color conversion and effects.
            var source = tray.parent.parent?.Find("WindowLayers/Content/RawImage");
            var image = source ? source.GetComponent<RawImage>() : null;
            if (!image || !image.texture) return;
            var go=new GameObject("OpenDS Chest Background",typeof(RectTransform),typeof(RawImage));
            go.layer=tray.gameObject.layer;
            fill=go.GetComponent<RawImage>();
            fill.raycastTarget=false;
            fill.texture=image.texture;
            fill.material=image.material;
            fill.color=image.color;
            var uv=image.uvRect;
            // One texel from the clear lower corner, away from the animated chest.
            fill.uvRect=new Rect(uv.x+uv.width*.025f,uv.y+uv.height*.025f,0,0);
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
        internal void Restore() { picker.Restore(); arrow.Restore(); RestoreReward(); ClearCue(); }

        internal void PresentDecision(Component panel)
        {
            RestoreReward();
            arrow.Restore();
            picker.Hide(panel.transform);
            string heading = panel is MicrowaveUi ? "Microwave" :
                panel is EncounterUi enc && enc.t_name && !string.IsNullOrWhiteSpace(enc.t_name.text) ? enc.t_name.text : "Shrine";
            ShowCue(panel, panel.transform.parent, heading, false);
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
            bool waitingToOpen = chest.b_open && chest.b_open.gameObject.activeInHierarchy;
            string heading = !waitingToOpen && chest.t_itemName && chest.t_itemName.gameObject.activeInHierarchy && !string.IsNullOrWhiteSpace(chest.t_itemName.text)
                ? chest.t_itemName.text : "Open Chest";
            ShowCue(chest, chest.transform.parent, heading, true);
        }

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
            if (level.effects) OpenDsGameParticleBridge.Attach(level.effects);
            string heading = level.t_title && !string.IsNullOrWhiteSpace(level.t_title.text) ? level.t_title.text : "Level Up";
            ShowCue(level, level.window.transform, heading, false);
        }
    }
}
#endif
