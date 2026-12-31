// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using UnityEngine.EventSystems;
using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace OpenDS
{
    // A second display changes how the native controls are arranged, never who
    // owns their events. Every borrowed object returns to its original slot.
    internal sealed class OpenDsPickerPanel
    {
        internal readonly RectTransform Root, Page;
        private readonly RectTransform parent;
        private readonly Camera uiCamera, sceneCamera;
        private readonly Rect originalViewport;
        private readonly TMP_Text type;
        private readonly List<Action> undo = new List<Action>();
        private readonly List<Action> updates = new List<Action>();
        private RectTransform focusBox, focusFill;
        private OpenDsControlFrame focusGraphic;
        private Graphic focusShade;
        private Color originalShade;
        private RectTransform focusedRect;
        private RectTransform focusedFrame;
        private ScrollRect focusedScroll;
        private readonly List<Image> focusImages=new List<Image>();
        private readonly Vector3[] corners = new Vector3[4];
        private Rect safe;
        private Vector2Int resolution;

        internal static readonly Color Ink = new Color32(240, 236, 221, 255);
        internal static readonly Color Muted = new Color32(184, 195, 182, 255);
        internal static readonly Color Gold = new Color32(236, 192, 103, 255);
        internal static readonly Color Surface = new Color32(24, 41, 35, 255);
        private static readonly Color Line = new Color32(67, 84, 73, 255);
        private static readonly Color Primary = new Color32(40, 62, 53, 255);
        private static readonly Color FocusColor = new Color32(54, 134, 121, 255);
        private static readonly Color Border = new Color32(99, 116, 98, 255);
        private static Sprite spriteButton, spriteAction, spriteBorder;
        private static bool spritesChecked;

        private static void EnsureSprites()
        {
            if (spritesChecked) return;
            spritesChecked = true;
            foreach (var s in Resources.FindObjectsOfTypeAll<Sprite>()) {
                if (!s) continue;
                if (s.name == "MyButtonNew" && !spriteButton) spriteButton = s;
                else if (s.name == "MyButton" && !spriteAction) spriteAction = s;
                else if (s.name == "BorderOnly" && !spriteBorder) spriteBorder = s;
            }
        }

        internal OpenDsPickerPanel(Component window, TMP_Text font, string heading)
        {
            parent = (RectTransform)window.transform;
            type = font;
            var canvas = window.GetComponentInParent<Canvas>().rootCanvas;
            uiCamera = canvas.renderMode == RenderMode.ScreenSpaceOverlay ? null : canvas.worldCamera;
            var menu = window.GetComponentInParent<MainMenu>();
            sceneCamera = menu && menu.menuCamera && canvas.renderMode == RenderMode.ScreenSpaceOverlay ? menu.menuCamera.camera : null;
            originalViewport = sceneCamera ? sceneCamera.rect : default;
            Root = Make(parent, "OpenDS run setup");
            Fill(Root, Surface, true);
            Page = Make(Root, "Choices");
            Place(Page, 0, 0, 1, 1);
            Label(Page, heading, .05f, .90f, .95f, .978f, 60, Ink);
            Rule(.122f);
            Fit();
        }

        private static RectTransform Make(Transform parent, string name)
        {
            var rect = (RectTransform)new GameObject(name, typeof(RectTransform)).transform;
            rect.SetParent(parent, false);
            return rect;
        }
        internal static void Place(RectTransform rect, float x0, float y0, float x1, float y1)
        {
            rect.anchorMin = new Vector2(x0, y0);
            rect.anchorMax = new Vector2(x1, y1);
            rect.pivot = new Vector2(.5f, .5f);
            rect.offsetMin = rect.offsetMax = Vector2.zero;
            var pos = rect.anchoredPosition3D;
            pos.z = 0;
            rect.anchoredPosition3D = pos;
        }
        private static Image Fill(RectTransform rect, Color color, bool hits = false)
        {
            var image = rect.gameObject.AddComponent<Image>();
            image.color = color;
            image.raycastTarget = hits;
            return image;
        }
        internal RectTransform Layer(Transform inside, string name)
        {
            var layer = Make(inside, name);
            Place(layer, 0, 0, 1, 1);
            Fill(layer, Surface, true);
            return layer;
        }
        internal void Temporary(GameObject item)
        {
            RestoreWith(() => { if (item) {item.SetActive(false); UnityEngine.Object.Destroy(item);} });
        }
        internal void Rule(float at)
        {
            var rect = Make(Page, "Divider");
            Place(rect, .05f, at, .95f, at + .0015f);
            Fill(rect, Line);
        }
        internal TMP_Text Label(Transform into, string text, float x0, float y0, float x1, float y1,
                                float max, Color color, bool center = false)
        {
            var rect = Make(into, "Label");
            Place(rect, x0, y0, x1, y1);
            var label = rect.gameObject.AddComponent<TextMeshProUGUI>();
            label.font = type.font;
            label.fontSharedMaterial = type.fontSharedMaterial;
            label.fontStyle = FontStyles.Normal;
            label.color = color;
            label.raycastTarget = false;
            label.enableWordWrapping = false;
            label.enableAutoSizing = true;
            label.fontSizeMin = 15;
            label.fontSizeMax = max;
            label.alignment = center ? TextAlignmentOptions.Midline : TextAlignmentOptions.MidlineLeft;
            label.text = text;
            return label;
        }

        internal RectTransform Borrow(Transform item, Transform into, float x0, float y0, float x1, float y1)
        {
            var rect = (RectTransform)item;
            var oldParent = rect.parent;
            int index = rect.GetSiblingIndex();
            var min = rect.anchorMin; var max = rect.anchorMax; var pivot = rect.pivot;
            var size = rect.sizeDelta; var position = rect.anchoredPosition3D;
            var scale = rect.localScale; var rotation = rect.localRotation;
            undo.Add(() => {
                if (!rect || !oldParent) return;
                rect.SetParent(oldParent, false);
                rect.SetSiblingIndex(index);
                rect.anchorMin = min; rect.anchorMax = max; rect.pivot = pivot;
                rect.sizeDelta = size; rect.anchoredPosition3D = position;
                rect.localScale = scale; rect.localRotation = rotation;
            });
            if (rect.parent != into) rect.SetParent(into, false);
            rect.localScale = Vector3.one; rect.localRotation = Quaternion.identity;
            Place(rect, x0, y0, x1, y1);
            return rect;
        }
        internal void RestoreWith(Action restore) { undo.Add(restore); }
        internal void Follow(Action refresh) { updates.Add(refresh); refresh(); }

        // A neutral group can safely stay on a stock object. Destroying and
        // immediately re-adding CanvasGroups loses the mask for one Unity frame.
        internal void Mask(Transform item)
        {
            if (!item) return;
            var group = item.GetComponent<CanvasGroup>() ?? item.gameObject.AddComponent<CanvasGroup>();
            float alpha = group.alpha; bool raycasts = group.blocksRaycasts;
            group.alpha = 0; group.blocksRaycasts = false;
            undo.Add(() => { if (group) {group.alpha = alpha; group.blocksRaycasts = raycasts;} });
        }
        internal void QuietGraphic(Graphic graphic)
        {
            if (!graphic || !graphic.enabled) return;
            graphic.enabled = false;
            undo.Add(() => { if (graphic) graphic.enabled = true; });
        }
        internal void MaskOldChildren(Component window)
        {
            foreach (Transform child in window.transform) if (child != Root) Mask(child);
            foreach (var graphic in window.GetComponents<Graphic>()) QuietGraphic(graphic);
        }
        internal TMP_Text Style(Button button, string name, bool primary = false, bool centered = false)
        {
            if (!button) return null;
            var rect = (RectTransform)button.transform;
            var layout = button.GetComponent<LayoutGroup>();
            if (layout && layout.enabled) {
                layout.enabled = false;
                RestoreWith(() => { if (layout) layout.enabled = true; });
            }
            var normal = button.GetComponent<MyButton>();
            if (normal && normal.scaleOnHover == rect) {
                normal.scaleOnHover = null;
                RestoreWith(() => { if (normal) normal.scaleOnHover = rect; });
            }
            foreach (var g in button.GetComponentsInChildren<Graphic>(true)) QuietGraphic(g);
            EnsureSprites();
            var face = Make(button.transform, "OpenDS button");
            Place(face, 0, 0, 1, 1);
            var faceImg = Fill(face, primary ? Primary : Surface, true);
            var bgSprite = primary ? (spriteAction ? spriteAction : spriteButton) : (spriteButton ? spriteButton : spriteAction);
            if (bgSprite) {
                faceImg.sprite = bgSprite;
                faceImg.type = Image.Type.Sliced;
            }
            var frame = Make(face, "Button border");
            Place(frame, 0, 0, 1, 1);
            if (spriteBorder) {
                var bimg = frame.gameObject.AddComponent<Image>();
                bimg.sprite = spriteBorder;
                bimg.type = Image.Type.Sliced;
                bimg.color = Color.white;
                bimg.raycastTarget = false;
            } else {
                var border = frame.gameObject.AddComponent<OpenDsControlFrame>();
                border.raycastTarget = false;
                border.color = Border;
            }
            var label = Label(face, name, .06f, .02f, .94f, .98f, 35, Ink, primary || centered);
            bool enabled = true;
            Follow(() => {
                if (!button || !label) return;
                // Native translated text wrappers can resize their old button a
                // frame after opening. The new hit area is the fixed layout slot.
                if (rect.offsetMin.sqrMagnitude > .001f || rect.offsetMax.sqrMagnitude > .001f) {
                    rect.offsetMin = rect.offsetMax = Vector2.zero;
                }
                if (enabled == button.IsInteractable()) return;
                enabled = button.IsInteractable();
                label.color = enabled ? Ink : Muted;
                face.GetComponent<Image>().color = primary && enabled ? Primary : Surface;
            });
            Temporary(face.gameObject);
            return label;
        }

        private void Fit()
        {
            var area = Screen.safeArea;
            var size = new Vector2Int(Screen.width, Screen.height);
            if (size == resolution && safe == area) return;
            safe = area; resolution = size;
            if (area.width <= 0 || area.height <= 0) area = new Rect(0, 0, size.x, size.y);
            float split = area.xMin + area.width * .44f;
            RectTransformUtility.ScreenPointToLocalPointInRectangle(parent, new Vector2(area.xMin, area.yMin), uiCamera, out var bottom);
            RectTransformUtility.ScreenPointToLocalPointInRectangle(parent, new Vector2(split, area.yMax), uiCamera, out var top);
            Root.anchorMin = Root.anchorMax = parent.pivot;
            Root.pivot = Vector2.zero; Root.anchoredPosition = bottom; Root.sizeDelta = top - bottom;
            if (sceneCamera && size.x > 0) {
                float start = Mathf.Lerp(originalViewport.xMin, originalViewport.xMax, split / size.x);
                sceneCamera.rect = Rect.MinMaxRect(start, originalViewport.yMin, originalViewport.xMax, originalViewport.yMax);
            }
        }
        private SelectionArrow nativeCursor;
        private void UseNativeCursor(SelectionArrow cursor)
        {
            if (nativeCursor == cursor) return;
            if (nativeCursor) nativeCursor.SetPickerOwnsFocus(false);
            nativeCursor = cursor;
            if (nativeCursor) nativeCursor.SetPickerOwnsFocus(true);
        }
        internal void AddFocusCorners()
        {
            foreach (var button in Root.GetComponentsInChildren<Button>(true)) {
                if (button.transition!=Selectable.Transition.ColorTint) continue;
                var original=button.colors;
                var quiet=original;
                quiet.highlightedColor=quiet.selectedColor=quiet.normalColor;
                button.colors=quiet;
                RestoreWith(() => {if (button) button.colors=original;});
            }
            focusBox = Make(Root, "Gamepad focus");
            // Keep changes to the cursor mesh out of the portrait grid's batch.
            focusBox.gameObject.AddComponent<Canvas>();
            focusGraphic=focusBox.gameObject.AddComponent<OpenDsControlFrame>();
            focusGraphic.raycastTarget=false; focusGraphic.cornersOnly=true;
            focusGraphic.color=new Color32(255,244,201,255);
        }

        private void SetFocusShade(GameObject cover)
        {
            if (focusShade) focusShade.color = originalShade;
            focusShade = cover ? cover.GetComponent<RawImage>() : null;
            if (!focusShade) return;
            originalShade = focusShade.color;
            var tint = FocusColor;
            tint.a = originalShade.a;
            focusShade.color = tint;
        }

        private void PlaceFocusFill(RectTransform button)
        {
            // The game can rebuild a native row while this picker stays open.
            if (!focusFill) {
                focusFill = Make(Root, "Focus background");
                focusFill.gameObject.AddComponent<LayoutElement>().ignoreLayout = true;
                Fill(focusFill, FocusColor);
            }
            var portrait = button.GetComponent<MyButtonCharacter>();
            var skin = button.GetComponent<SkinContainer>();
            // Native price and lock panels can cover the entire face. Keep
            // their alpha, foreground glyphs and the game's disclosure rules.
            GameObject cover = portrait ? portrait.requiresPurchaseOverlay : null;
            if (skin) cover = skin.locked && skin.locked.activeSelf ? skin.locked : skin.purchaseOverlay;
            SetFocusShade(cover);
            // The track arrows draw their icon on the button itself. Put the
            // fill immediately behind that button, including its mirrored scale.
            if (button.GetComponentInParent<MusicSelectionUi>()) {
                focusFill.SetParent(button.parent, false);
                focusFill.SetAsLastSibling();
                focusFill.SetSiblingIndex(button.GetSiblingIndex());
                focusFill.anchorMin = button.anchorMin; focusFill.anchorMax = button.anchorMax;
                focusFill.pivot = button.pivot; focusFill.sizeDelta = button.sizeDelta;
                focusFill.anchoredPosition3D = button.anchoredPosition3D;
                focusFill.localScale = button.localScale; focusFill.localRotation = button.localRotation;
                return;
            }
            // Keep portraits, silhouettes, lock icons, labels and trim above the fill.
            var icon = portrait ? portrait.i_icon : skin ? skin.skinIcon : null;
            var face = icon ? icon.transform.parent :
                button.Find("OpenDS button") ?? button.Find("Content") ?? button;
            focusFill.SetParent(face, false);
            if (icon) {
                focusFill.SetAsLastSibling();
                focusFill.SetSiblingIndex(icon.transform.GetSiblingIndex());
            } else focusFill.SetAsFirstSibling();
            focusFill.localScale = Vector3.one; focusFill.localRotation = Quaternion.identity;
            Place(focusFill, 0, 0, 1, 1);
            focusFill.offsetMin = new Vector2(3, 3);
            focusFill.offsetMax = -focusFill.offsetMin;
        }

        private void Focus()
        {
            if (!focusBox) return;
            UseNativeCursor(AlwaysUi.Instance && AlwaysUi.Instance.selectionArrow
                ? AlwaysUi.Instance.selectionArrow : SelectionArrow.Instance);
            var target = EventSystem.current ? EventSystem.current.currentSelectedGameObject : null;
            var rect = target ? target.transform as RectTransform : null;
            bool visible = rect && target.activeInHierarchy && rect.IsChildOf(Root);
            if (!visible && focusedRect) { focusedRect=null; SetFocusShade(null); }
            if (visible) {
                if (focusedRect != rect || !focusFill) {
                    focusedRect=rect;
                    PlaceFocusFill(rect);
                    focusedScroll=rect.GetComponentInParent<ScrollRect>();
                    focusedFrame=rect.Find("OpenDS button/Button border") as RectTransform;
                    if(!focusedFrame && spriteBorder) {
                        rect.GetComponentsInChildren(false,focusImages);
                        foreach(var img in focusImages) {
                            if(!img.enabled || img.sprite!=spriteBorder)continue;
                            var size=img.rectTransform.rect.size;
                            if(size.x>=rect.rect.width*.8f && size.y>=rect.rect.height*.8f){focusedFrame=img.rectTransform;break;}
                        }
                        focusImages.Clear();
                    }
                }
                (focusedFrame ? focusedFrame : rect).GetWorldCorners(corners);
                var first = Root.InverseTransformPoint(corners[0]);
                var opposite = Root.InverseTransformPoint(corners[2]);
                var min = Vector3.Min(first, opposite);
                var max = Vector3.Max(first, opposite);
                // Corner mesh strokes grow inward. Expand past the actual
                // frame by the stroke width plus a clear gap on every side.
                float outside=OpenDsControlFrame.CornerStroke + .5f + focusGraphic.OutwardTravel;
                min.x-=outside;min.y-=outside;max.x+=outside;max.y+=outside;
                var scroll = focusedScroll;
                if (scroll && scroll.content && rect.IsChildOf(scroll.content)) {
                    var clip = scroll.viewport ? scroll.viewport : (RectTransform)scroll.transform;
                    clip.GetWorldCorners(corners);
                    min = Vector3.Max(min, Root.InverseTransformPoint(corners[0]));
                    max = Vector3.Min(max, Root.InverseTransformPoint(corners[2]));
                }
                visible = max.x-min.x>2 && max.y-min.y>2;
                if (visible) {
                    focusBox.anchorMin=focusBox.anchorMax=Root.pivot; focusBox.pivot=Vector2.zero;
                    Vector2 position = min, size = max-min;
                    if ((focusBox.anchoredPosition-position).sqrMagnitude>.001f) focusBox.anchoredPosition=position;
                    if ((focusBox.sizeDelta-size).sqrMagnitude>.001f) focusBox.sizeDelta=size;
                }
            }
            if (focusFill && focusFill.gameObject.activeSelf != visible) focusFill.gameObject.SetActive(visible);
            if (focusBox.gameObject.activeSelf != visible) focusBox.gameObject.SetActive(visible);
        }
        internal void Tick()
        {
            Fit();
            foreach (var refresh in updates) refresh();
            Focus();
        }
        internal void Restore()
        {
            UseNativeCursor(null);
            SetFocusShade(null);
            if (focusFill) {focusFill.gameObject.SetActive(false); focusFill.SetParent(Root, false);}
            if (sceneCamera) sceneCamera.rect = originalViewport;
            for (int i = undo.Count-1; i >= 0; i--) undo[i]();
            if (Root) {Root.gameObject.SetActive(false); UnityEngine.Object.Destroy(Root.gameObject);}
        }
    }
}
#endif
