// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using System.Globalization;
using UnityEngine;
using Assets.Scripts.Managers;
using Assets.Scripts.Utility;
using Assets.Scripts.Settings___Saves.SaveFiles;
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif

namespace OpenDS
{
    // Negative tickets reserve 11 low bits for a normalized slider value or
    // discrete operation. Each ticket is tied to one observed widget revision.
    internal sealed class OpenDsSettings
    {
        const int Header=100, Step=101, Slide=102, Size=103, Bind=104;
        private static int serial;
        private Settings owner;
        private MainMenu main;
        private PauseUi pause;
        private OpenDsHandoff handoff;
        private readonly OpenDsPanelLayer backdrop=new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer cursor=new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer layer=new OpenDsPanelLayer();
        private readonly List<BetterSetting> rows=new List<BetterSetting>();
        private readonly List<string> labels=new List<string>();
        private readonly List<int> kinds=new List<int>();
        private int[] ids=Array.Empty<int>();
        private float refresh;
        private static string Clean(string s) => (s??"").Replace('\t',' ').Replace('\n',' ').Trim();
        private static string Num(float f) => f.ToString("R",CultureInfo.InvariantCulture);
        private static int Ticket() { if(++serial>=1048575)serial=1;return -(serial<<11); }
        internal bool OwnsMenu { get; private set; }
        internal void Release() { OwnsMenu=false;handoff=default; layer.Restore();cursor.Restore();backdrop.Restore(); }
        internal void Inspect(bool inspecting) => layer.Inspect(inspecting);
        internal void Present(PanelHost host,OpenDsChoices choices) {
            OwnsMenu=false;
            var ui=AlwaysUi.Instance;
            if (ui && ui.dynamicWindows && ui.dynamicWindows.HasWindows()) { Release();return; }
            var language=OpenDsChoices.Language;
            var quests=OpenDsChoices.QuestWindow;
            var shop=OpenDsChoices.ActiveShop;
            var unlocks=OpenDsChoices.ActiveUnlocks;
            var s=Settings.Instance;
            bool settings=s && s.isActiveAndEnabled && !(s.resolutionWindow && s.resolutionWindow.activeInHierarchy);
            if (!language && !quests && !shop && !unlocks && !settings) {Release();return;}
            if (!host.Call<bool>("isPresenting")) {Release();return;}
            if (language && !main && MapController.IsMainMenu()) main=UnityEngine.Object.FindFirstObjectByType<MainMenu>();
            Transform target;
            string title;
            if (language) { target=ui.languageWindow.transform; title="Language"; }
            else if (quests) { target=quests.transform; title="Quests"; }
            else if (shop) { target=OpenDsChoices.TitleMenu.tabShop.transform; title="Shop"; }
            else if (unlocks) { target=unlocks.transform; title="Unlocks"; }
            else { target=s.transform; title=null; }
            int token=title!=null ? (choices.Title==title && choices.Tokens.Length>0 ? choices.Tokens[0] : 0)
                                  : (owner==s && ids.Length>0 ? ids[0] : 0);
            if (!handoff.Reserve(target.GetInstanceID(),token,host.Call<int>("drawnSetup"),Time.unscaledTime)) {
                layer.Restore();cursor.Restore();backdrop.Restore();return;
            }
            layer.Hide(target);
            OwnsMenu=true;
            if (language && main && main.tabMenu && main.tabMenu.activeInHierarchy) backdrop.Hide(main.tabMenu.transform);
            else backdrop.Restore();
            var arrow=ui ? ui.selectionArrow : null;
            cursor.Hide(arrow ? arrow.rectTransform : null);
        }
        internal void Clear() {owner=null;ids=Array.Empty<int>();rows.Clear();refresh=0;}
        private static int Group(Settings s,BetterSetting row) {
            var t=row.transform;
            if(s.videoContent && t.IsChildOf(s.videoContent))return 1;
            if(s.controlContent && t.IsChildOf(s.controlContent))return 2;
            if(s.audioContent && t.IsChildOf(s.audioContent))return 3;
            if(s.visualsContent && t.IsChildOf(s.visualsContent))return 4;
            if(s.otherContent && t.IsChildOf(s.otherContent))return 5;
            return 0;
        }
        private static string Describe(Settings s,BetterSetting row,out int kind) {
            kind=0;
            if(!row || !row.gameObject.activeSelf || !row.enabled || row.PanelConfig==null ||
                string.IsNullOrEmpty(row.PanelKey))return null;
            string key=row.PanelKey;
            string label=Clean(row.settingName?row.settingName.text:null);
            if(label.Length==0)label=key.Replace('_',' ');
            string prefix=Group(s,row)+"\t"+key+"\t"+label+"\t"+(row.IsDisabled()?"0":"1")+"\t";
            if(row is SliderSetting slider && slider.slider) {
                kind=Slide;
                var bar=slider.slider;
                return prefix+Num(bar.value)+"\t"+Num(bar.minValue)+"\t"+Num(bar.maxValue)+"\t"+(bar.wholeNumbers?"1":"0");
            }
            if(key=="resolution") {
                kind=Size;
                var list=ConfigSettingsUtility.GetMyResolutions();
                var modes=Array.ConvertAll(list,r=>r.width+"×"+r.height);
                string size=Screen.width+"×"+Screen.height;
#if UNITY_ANDROID && !UNITY_EDITOR
                if(AndroidPerformanceSettings.LauncherOverride)size+=" (launcher)";
#endif
                return prefix+size+"\t"+string.Join("\t",modes);
            }
            if(key.StartsWith("controller_") && row.PanelValue is string action) {
                kind=Bind;
                string binding=AndroidControllerBindings.DisplayForAction(action);
                return binding.Length==0?null:prefix+binding;
            }
            if(key=="language" && row is BetterDropdownSetting && row.PanelValue is int locale &&
               row.PanelOptions!=null && row.PanelOptions.Length>0) {
                kind=Step;
                var options=row.PanelOptions;
                return prefix+Clean(locale>=0 && locale<options.Length?options[locale]:"Default")+"\t"+locale+"\t"+options.Length;
            }
            if(row is EnumSetting e && e.valueText && row.PanelValue is int index && row.PanelOptions!=null) {
                kind=Step;
                return prefix+Clean(e.valueText.text.Split('\n')[0])+"\t"+index+"\t"+row.PanelOptions.Length;
            }
            return null;
        }
        private void Apply(int command) {
            int op=(-command)&2047;
            int index=Array.IndexOf(ids,command+op);
            if(index<0)return;
            if(index==0) {
                if(op==1) {layer.Restore();cursor.Restore();if(pause && pause.options && pause.options.activeInHierarchy)pause.GoToMain();
                    else if(main && main.settings && main.settings.activeInHierarchy)main.GoToMenu();}
                if(op==2)owner.TryResetSaveFile();
                if(op==3)AndroidControllerBindings.Reset();
                return;
            }
            BetterSetting row=rows[index];
            if(Describe(owner,row,out int kind)!=labels[index] || kind!=kinds[index] || row.IsDisabled())return;
            if(op==1003 && kind==Bind)AndroidControllerBindings.ResetAction((string)row.PanelValue);
            else if(op==1003) {
                var config=row.PanelConfig;
                var field=config.GetType().GetField(row.PanelKey);
                if(field==null)return;
                object value=field.GetValue(Activator.CreateInstance(config.GetType()));
#if UNITY_ANDROID && !UNITY_EDITOR
                if(kind==Size) {
                    AndroidPerformanceSettings.UseGameResolution();
                    var size=AndroidPerformanceSettings.DefaultSize;
                    AndroidPerformanceSettings.ApplyResolution(size,AndroidPerformanceSettings.LowPerformanceMode);
                }
#endif
                CurrentSettings.Instance.BetterUpdateCfSettings(row.PanelKey,value,config);
            } else if(kind==Step && (op==1001 || op==1002)) {
                int direction=op==1001?-1:1;
                if(row is BetterDropdownSetting && row.PanelKey=="language") {
                    int selected=(int)row.PanelValue+direction;
                    if(selected<0 || selected>=row.PanelOptions.Length)return;
                    CurrentSettings.Instance.BetterUpdateCfSettings(row.PanelKey,selected,row.PanelConfig);
                } else row.ControllerInputDir(direction,1);
            }
            else if(kind==Slide && op<=1000) {
                var slider=(SliderSetting)row;
                var bar=slider.slider;
                bar.SetValueWithoutNotify(Mathf.Lerp(bar.minValue,bar.maxValue,op/1000f));
                slider.UpdateValueSlider();
            } else if(kind==Size && op<ConfigSettingsUtility.GetMyResolutions().Length) {
#if UNITY_ANDROID && !UNITY_EDITOR
                AndroidPerformanceSettings.UseGameResolution();
#endif
                CurrentSettings.Instance.BetterUpdateCfSettings("resolution",op,row.PanelConfig);
            } else if(kind==Bind && op<10)AndroidControllerBindings.Set((string)row.PanelValue,op);
            else return;
            row.UpdateValue();
            SaveManager.Instance.SaveConfig();
        }
        internal bool Tick(PanelHost host,int command,bool menu,bool modal) {
            Settings s=Settings.Instance;
            if(menu && !main && (OpenDsChoices.Language || (s && s.isActiveAndEnabled)))
                main=UnityEngine.Object.FindFirstObjectByType<MainMenu>();
            if(modal || OpenDsChoices.Language || !s || !s.isActiveAndEnabled || s.settings==null || s.settings.Count==0 ||
                    !CurrentSettings.Instance || !SaveManager.Instance ||
                    (s.resolutionWindow && s.resolutionWindow.activeInHierarchy)) {Clear();return false;}
            pause=UiManager.Instance?UiManager.Instance.pause:null;
            if(menu ? !main || !main.settings || !main.settings.activeInHierarchy :
                    !pause || !pause.options || !pause.options.activeInHierarchy){Clear();return false;}
            try {
                if(owner!=s){Clear();owner=s;}
                if(command<0 && ids.Length>0){
                    Apply(command);refresh=0;
                    if(!s || !s.isActiveAndEnabled){Clear();return false;}
                }
                if(Time.unscaledTime>=refresh) {
                    refresh=Time.unscaledTime+.25f;
                    var next=new List<BetterSetting>{null};
                    var names=new List<string>{SaveManager.Instance.config.cfControlSettings.swap_menu_ab!=0?"1":"0"};
                    var types=new List<int>{Header};
                    foreach(var row in s.settings) {
                        var label=Describe(s,row,out int kind);
                        if(label==null)continue;
                        next.Add(row);names.Add(label);types.Add(kind);
                    }
                    if(next.Count==1){Clear();return false;}
                    bool changed=next.Count!=ids.Length;
                    for(int i=0;!changed && i<next.Count;i++)changed=next[i]!=rows[i] || names[i]!=labels[i] || types[i]!=kinds[i];
                    if(changed){
                        ids=new int[next.Count];for(int i=0;i<ids.Length;i++)ids[i]=Ticket();
                        rows.Clear();rows.AddRange(next);labels.Clear();labels.AddRange(names);kinds.Clear();kinds.AddRange(types);
                    }
                    host.Call("publishChoices","Settings","","","",names.ToArray(),ids,types.ToArray());
                }
                return true;
            } catch(Exception ex) {
                Debug.LogWarning("OpenDS settings fallback: "+ex.Message);Clear();return false;
            }
        }
    }
}
#endif
