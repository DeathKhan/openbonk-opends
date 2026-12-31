// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using TMPro;
using UnityEngine;

namespace OpenDS
{
    // The game keeps updating its preview, score and progression. Only the
    // interactive canvas moves below. Restore it immediately on display loss.
    internal sealed class OpenDsStageScene
    {
        readonly OpenDsPanelLayer controls = new OpenDsPanelLayer();
        readonly OpenDsPanelLayer challengeLayer = new OpenDsPanelLayer();
        MapSelectionUi owner;
        RectTransform root;
        TextMeshProUGUI title, subtitle, description, records;
        readonly System.Collections.Generic.List<MapEntry> entries = new System.Collections.Generic.List<MapEntry>();

        internal void Inspect(bool active) {controls.Inspect(active);challengeLayer.Inspect(active);}

        static TextMeshProUGUI Label(RectTransform parent, TMP_Text source, string name,
            Vector2 min, Vector2 max, float size, TextAlignmentOptions alignment)
        {
            var item = new GameObject(name, typeof(RectTransform), typeof(TextMeshProUGUI));
            var rect = item.GetComponent<RectTransform>();
            rect.SetParent(parent, false);
            rect.anchorMin=min; rect.anchorMax=max;
            rect.offsetMin=rect.offsetMax=Vector2.zero;
            var label=item.GetComponent<TextMeshProUGUI>();
            label.font=source.font;
            label.fontSharedMaterial=source.fontSharedMaterial;
            label.spriteAsset=source.spriteAsset;
            label.color=Color.white;
            label.fontSize=size;
            label.enableAutoSizing=true;
            label.fontSizeMax=size;
            label.fontSizeMin=size*.72f;
            label.alignment=alignment;
            label.textWrappingMode=TextWrappingModes.Normal;
            label.raycastTarget=false;
            return label;
        }

        static Sprite frameSprite;
        static RectTransform Panel(RectTransform parent,string name,Vector2 min,Vector2 max)
        {
            var item=new GameObject(name,typeof(RectTransform));
            var rect=item.GetComponent<RectTransform>();
            rect.SetParent(parent,false);rect.anchorMin=min;rect.anchorMax=max;
            rect.offsetMin=rect.offsetMax=Vector2.zero;
            if(!frameSprite) {
                foreach(var sprite in Resources.FindObjectsOfTypeAll<Sprite>())
                    if(sprite && sprite.name=="BorderWindow") {frameSprite=sprite;break;}
            }
            var fill=new GameObject("Fill",typeof(RectTransform),typeof(UnityEngine.UI.Image));
            var fillRect=fill.GetComponent<RectTransform>();fillRect.SetParent(rect,false);
            fillRect.anchorMin=Vector2.zero;fillRect.anchorMax=Vector2.one;fillRect.offsetMin=fillRect.offsetMax=Vector2.zero;
            var background=fill.GetComponent<UnityEngine.UI.Image>();background.color=new Color32(27,39,34,245);background.raycastTarget=false;
            var edge=new GameObject("Border",typeof(RectTransform),typeof(UnityEngine.UI.Image));
            var edgeRect=edge.GetComponent<RectTransform>();edgeRect.SetParent(rect,false);
            edgeRect.anchorMin=Vector2.zero;edgeRect.anchorMax=Vector2.one;edgeRect.offsetMin=edgeRect.offsetMax=Vector2.zero;
            var image=edge.GetComponent<UnityEngine.UI.Image>();
            image.raycastTarget=false;
            if(frameSprite){image.sprite=frameSprite;image.type=UnityEngine.UI.Image.Type.Sliced;}
            else image.enabled=false;
            return rect;
        }

        static void Text(TMP_Text label, string value)
        {
            if(label && label.text!=value)label.text=value;
        }

        internal bool Present(MapSelectionUi stage)
        {
            challengeLayer.Restore();
            return PresentStage(stage);
        }
        internal bool Challenges(ChallengesUi challenges)
        {
            if(!challenges || !challenges.isActiveAndEnabled || !PresentStage(challenges.mapSelectionUi))return false;
            challengeLayer.Hide(challenges.transform);
            Text(title,challenges.t_name ? challenges.t_name.text : "Challenges");
            var stage=challenges.mapSelectionUi;
            Text(subtitle,stage.runConfig.mapData.GetName()+"  ·  Tier "+(stage.runConfig.mapTierIndex+1));
            Text(description,challenges.t_description ? challenges.t_description.text : "Choose a challenge below.");
            Text(records,(challenges.t_winCondition ? challenges.t_winCondition.text : "")+
                "\n\n"+(challenges.t_silver ? challenges.t_silver.text : "")+"\n"+
                (challenges.t_reward ? challenges.t_reward.text : ""));
            return true;
        }
        bool PresentStage(MapSelectionUi stage)
        {
            if(!stage || !stage.isActiveAndEnabled || stage.runConfig==null || !stage.runConfig.mapData)
                return false;
            var stats=stage.mapStatsWindow ? stage.mapStatsWindow.GetComponent<MapStatsInfoUi>() : null;
            var canvas=stage.GetComponentInParent<Canvas>();
            if(!stats || !stats.t_mapName || !canvas) return false;
            if(owner!=stage || !root) {
                Restore();
                owner=stage;
                var item=new GameObject("OpenDS stage preview", typeof(RectTransform));
                root=item.GetComponent<RectTransform>();
                root.SetParent(canvas.transform,false);
                root.anchorMin=Vector2.zero;root.anchorMax=Vector2.one;
                root.offsetMin=root.offsetMax=Vector2.zero;
                root.SetAsFirstSibling();
                title=Label(root,stats.t_mapName,"Stage",new Vector2(.1f,.82f),new Vector2(.9f,.96f),84,TextAlignmentOptions.Center);
                subtitle=Label(root,stats.t_mapName,"Tier",new Vector2(.1f,.76f),new Vector2(.9f,.82f),30,TextAlignmentOptions.Center);
                var left=Panel(root,"Stage details",new Vector2(.045f,.36f),new Vector2(.295f,.74f));
                var right=Panel(root,"Stage records",new Vector2(.705f,.36f),new Vector2(.955f,.74f));
                description=Label(left,stats.t_mapName,"Description",new Vector2(.09f,.09f),new Vector2(.91f,.91f),31,TextAlignmentOptions.TopLeft);
                records=Label(right,stats.t_mapName,"Records",new Vector2(.09f,.09f),new Vector2(.91f,.91f),30,TextAlignmentOptions.TopLeft);
                subtitle.color=new Color32(255,218,105,255);
            }
            controls.Hide(stage.transform);
            Text(title,stage.runConfig.mapData.GetName());
            Text(subtitle,(stats.t_tier ? stats.t_tier.text : "")+"  ·  "+(stage.runConfig.challenge ? stage.runConfig.challenge.GetDisplayName() : stats.t_mapRuns ? stats.t_mapRuns.text : ""));
            stage.GetComponentsInChildren(true,entries);
            string about="";
            foreach(var entry in entries)
                if(entry && entry.mapData==stage.runConfig.mapData && entry.t_description) {
                    about=entry.t_description.text;break;
                }
            Text(description,about);
            string score=stats.t_highscore ? stats.t_highscore.text : "";
            string time=stats.t_fastestTime ? stats.t_fastestTime.text : "";
            if(stats.t_highscore)records.spriteAsset=stats.t_highscore.spriteAsset;
            Text(records,"High score\n"+((string.IsNullOrWhiteSpace(score) || score.Trim()=="-")?"No score yet":score)+
                "\n\nBest time\n"+((string.IsNullOrWhiteSpace(time) || time.Trim()=="-")?"Not cleared":time));
            return true;
        }

        internal void Restore()
        {
            challengeLayer.Restore();
            controls.Restore();
            if(root) {
                root.gameObject.SetActive(false);
                Object.Destroy(root.gameObject);
            }
            root=null;owner=null;
            entries.Clear();
        }
    }
}
#endif
