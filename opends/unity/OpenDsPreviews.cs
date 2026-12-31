// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
using System.Collections.Generic;
using UnityEngine;
using UnityEngine.Rendering;

#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif
namespace OpenDS
{
    // Ask the running player for visible icons only. A request carries no paths or file access.
    internal sealed class OpenDsPreviews
    {
        private const int Side = 64;
        private int pending;
        private bool closed;
        private readonly int[] argb = new int[Side * Side];
        private readonly OpenDsShrineArt shrine = new OpenDsShrineArt();
        private float next;
        internal void Close() { closed=true; shrine.Close(); }

        internal void Tick(PanelHost host, OpenDsDetails details, OpenDsChoices choices)
        {
            if (closed || Time.unscaledTime < next) return;
            for (int count=0;count<6 && pending<6;count++) {
                if (!Next(host,details,choices)) break;
            }
        }
        private bool Next(PanelHost host, OpenDsDetails details, OpenDsChoices choices)
        {
            string key = host.Call<string>("nextIcon");
            if(string.IsNullOrEmpty(key)) {next=Time.unscaledTime+.05f;return false;}
            try {
                Texture icon;
                bool masked=key.StartsWith("quest/",StringComparison.Ordinal);
                bool silhouette=key.StartsWith("silhouette/",StringComparison.Ordinal);
                if(silhouette || key.StartsWith("choice/",StringComparison.Ordinal)) {
                    if(!int.TryParse(key.Substring(key.IndexOf('/')+1),out int token)) return true;
                    masked=silhouette || choices.MaskedIcon(token);
                    icon=choices.Icon(token);
                } else if (key.StartsWith("weaponpreview/",StringComparison.Ordinal) ||
                           key.StartsWith("passivepreview/",StringComparison.Ordinal)) {
                    if (!int.TryParse(key.Substring(key.IndexOf('/')+1),out int hero)) return true;
                    icon=choices.CharacterIcon(key[0]=='w' ? "weapon" : "passive",hero);
                } else if (key.StartsWith("shrine/",StringComparison.Ordinal)) icon=shrine.Resolve(key);
                else icon=details.Icon(key);
                if (icon && art.TryGetValue(icon.GetInstanceID(),out var cached)) {
                    Send(host,key,cached,masked);
                    return true;
                }
                if (icon) {
                    int id=icon.GetInstanceID();
                    Read(icon, pixels => {
                        if (pixels==null || closed) return;
                        Remember(id,pixels);
                        Send(host,key,pixels,masked);
                    });
                }
            } catch (Exception ex) {
                Debug.LogWarning("OpenDS preview unavailable: "+ex.GetType().Name);
            }
            return true;
        }

        private static void Send(PanelHost host,string key,int[] pixels,bool masked)
        {
            host.Call("publishIcon",key,masked ? OpenDsQuestVisibility.Silhouette(pixels,Side) : pixels);
        }

        // During the game's input cooldown we already have the textures, but
        // no actionable IDs. Keep only small CPU copies, never Unity textures.
        private readonly Dictionary<int,int[]> art = new Dictionary<int,int[]>();
        private readonly Queue<int> order = new Queue<int>();
        private readonly HashSet<int> loading = new HashSet<int>();
        private int revision, sent;
        private float deadline;

        internal void Warm(LevelupScreen level)
        {
            if (closed) return;
            foreach (var row in level.upgradePicker.buttons) {
                if (!row || !row.gameObject.activeInHierarchy || !row.icon) continue;
                var texture = row.icon.texture;
                if (!texture || pending >= 6) continue;
                Cache(texture);
            }
        }

        private void Remember(int id,int[] pixels) {
            if (art.ContainsKey(id)) return;
            if (order.Count>=96) art.Remove(order.Dequeue());
            order.Enqueue(id);
            art[id]=(int[])pixels.Clone();
        }

        private void Cache(Texture texture)
        {
            int id = texture.GetInstanceID();
            if (art.ContainsKey(id) || pending >= 6 || !loading.Add(id)) return;
            Read(texture, pixels => {
                loading.Remove(id);
                if (pixels == null || closed) return;
                Remember(id,pixels);
            });
        }

        private readonly List<KeyValuePair<string,Texture>> batch = new List<KeyValuePair<string,Texture>>();
        private void Add(string key, Texture texture)
        {
            if (texture) batch.Add(new KeyValuePair<string,Texture>(key,texture));
        }
        internal bool Prepare(PanelHost host, OpenDsChoices choices)
        {
            if (choices.Tokens.Length == 0) {
                sent=revision=0; batch.Clear();
                var reward=choices.RollingReward;
                if (reward) Cache(reward);
                return true;
            }
            int first = choices.Tokens[0];
            if (sent == first) return true;
            if (revision != first) {
                batch.Clear();
                revision=first;
                // Give cold GPU readbacks a bounded grace period. Cached
                // offers still publish on this tick, without any fixed delay.
                deadline=Time.realtimeSinceStartup+(choices.HasLevel || choices.HasDecision ? .20f : .14f);
                foreach (string key in choices.ShrineIcons) Add(key,shrine.Resolve(key));
                // Prioritize the visible character before off-page portraits.
                for (int i=0;i<choices.Tokens.Length;i++) {
                    if (!choices.HeroGear(i)) continue;
                    int token=choices.Tokens[i];
                    Add(choices.IconKey(token),choices.Icon(token));
                    Add("weaponpreview/"+token,choices.CharacterIcon("weapon",token));
                    Add("passivepreview/"+token,choices.CharacterIcon("passive",token));
                }
                for (int i=0;i<choices.Tokens.Length && batch.Count<48;i++) {
                    if (choices.HeroGear(i) || !choices.Preview(i)) continue;
                    int token=choices.Tokens[i];
                    Add(choices.IconKey(token),choices.Icon(token));
                }
            }
            bool waiting=false;
            foreach (var pair in batch) {
                var icon=pair.Value;
                if (!icon || art.ContainsKey(icon.GetInstanceID())) continue;
                Cache(icon);
                waiting=true;
            }
            if (waiting && Time.realtimeSinceStartup < deadline) return false;
            foreach (var pair in batch)
                if (pair.Value && art.TryGetValue(pair.Value.GetInstanceID(),out var pixels))
                    Send(host,pair.Key,pixels,pair.Key.StartsWith("silhouette/",StringComparison.Ordinal));
            batch.Clear();
            sent=first;
            return true;
        }

#if UNITY_ANDROID
        private bool ringPending, ringSent;
        private float retryRing;
        private static readonly (string name, int size)[] SkinTextures = {
            ("MyButton", 64), ("MyButtonNew", 32), ("BorderOnly", 64),
            ("BorderWindow", 64), ("MyButtonOverlay", 64), ("ShinePixel", 32)
        };
        private readonly HashSet<string> skinSent = new HashSet<string>();
        private readonly HashSet<string> skinPending = new HashSet<string>();
        private float retrySkin;

        internal void PanelSkin(PanelHost host)
        {
            if (closed || host == null || skinSent.Count >= SkinTextures.Length || Time.unscaledTime < retrySkin) return;
            retrySkin = Time.unscaledTime + 1.5f;
            Texture2D[] all = null;
            foreach (var entry in SkinTextures) {
                if (skinSent.Contains(entry.name) || skinPending.Contains(entry.name)) continue;
                if (all == null) all = Resources.FindObjectsOfTypeAll<Texture2D>();
                Texture2D match = null;
                foreach (var t in all) {
                    if (t && t.name == entry.name) { match = t; break; }
                }
                if (!match) continue;
                string key = entry.name;
                int sz = entry.size;
                skinPending.Add(key);
                Read(match, pixels => {
                    skinPending.Remove(key);
                    if (pixels == null || closed) return;
                    host.Call("publishSkinArt", key, sz, pixels);
                    skinSent.Add(key);
                }, sz);
            }
        }

        internal void MapBorder(PanelHost host, MinimapUi ui)
        {
            if (closed || ringSent || ringPending || !ui || !ui.border || Time.unscaledTime < retryRing) return;
            retryRing = Time.unscaledTime + 2;
            var border = ui.border.GetComponent<UnityEngine.UI.RawImage>();
            if (!border || !border.texture || border.texture.name != "MinimapBorder") return;
            ringPending = true;
            Read(border.texture, pixels => {
                ringPending = false;
                if (pixels == null || closed) return;
                host.Call("publishBorder",pixels);
                ringSent = true;
            },256);
        }
#endif

        private void Read(Texture icon, Action<int[]> finish, int size=Side)
        {
            if (!icon || icon.dimension!=TextureDimension.Tex2D || icon.width<1 || icon.height<1) {
                finish(null);
                return;
            }
            RenderTexture target = null;
            try {
                target=RenderTexture.GetTemporary(size,size,0,RenderTextureFormat.ARGB32);
                RenderTexture previous=RenderTexture.active;
                try {Graphics.Blit(icon,target);}
                finally {RenderTexture.active=previous;}
                RenderTexture owned=target;
                pending++;
                try {
                    AsyncGPUReadback.Request(owned,0,TextureFormat.RGBA32,completed => {
                        try {
                            if(closed || completed.hasError) { finish(null); return; }
                            var data=completed.GetData<Color32>();
                            if(data.Length!=size*size) { finish(null); return; }
                            var pixels=size==Side?argb:new int[size*size];
                            for(int y=0;y<size;y++)
                                for(int x=0;x<size;x++) {
                                    Color32 p=data[(size-1-y)*size+x];
                                    pixels[y*size+x]=(p.a<<24)|(p.r<<16)|(p.g<<8)|p.b;
                                }
                            finish(pixels);
                        } finally {
                            RenderTexture.ReleaseTemporary(owned);
                            pending--;
                        }
                    });
                    target=null;
                } catch {pending--;throw;}
            } catch (Exception ex) {
                finish(null);
                Debug.LogWarning("OpenDS preview unavailable: "+ex.GetType().Name);
            } finally { if(target)RenderTexture.ReleaseTemporary(target); }
        }
    }
}
#endif
