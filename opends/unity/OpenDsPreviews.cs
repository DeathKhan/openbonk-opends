// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using System;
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
        private float next;
        internal void Close() { closed=true; }

        internal void Tick(PanelHost host, OpenDsDetails details, OpenDsChoices choices)
        {
            if(closed || pending >= 2 || Time.unscaledTime < next) return;
            string key = host.Call<string>("nextIcon");
            if(string.IsNullOrEmpty(key)) {next=Time.unscaledTime+.18f;return;}
            RenderTexture target = null;
            try {
                Texture icon;
                if(key.StartsWith("choice/",StringComparison.Ordinal)) {
                    if(!int.TryParse(key.Substring(7),out int token)) return;
                    icon=choices.Icon(token);
                } else if (key.StartsWith("weaponpreview/",StringComparison.Ordinal) ||
                           key.StartsWith("passivepreview/",StringComparison.Ordinal)) {
                    if (!int.TryParse(key.Substring(key.IndexOf('/')+1),out int hero)) return;
                    icon=choices.CharacterIcon(key[0]=='w' ? "weapon" : "passive",hero);
                } else icon=details.Icon(key);
                if (!icon || icon.dimension!=TextureDimension.Tex2D || icon.width<1 || icon.height<1) return;

                target=RenderTexture.GetTemporary(Side,Side,0,RenderTextureFormat.ARGB32);
                RenderTexture previous=RenderTexture.active;
                try {Graphics.Blit(icon,target);}
                finally {RenderTexture.active=previous;}
                RenderTexture owned=target;
                pending++;
                try {
                    AsyncGPUReadback.Request(owned,0,TextureFormat.RGBA32,completed => {
                        try {
                            if(closed || completed.hasError) return;
                            var data=completed.GetData<Color32>();
                            if(data.Length!=argb.Length)return;
                            for(int y=0;y<Side;y++)
                                for(int x=0;x<Side;x++) {
                                    Color32 p=data[(Side-1-y)*Side+x];
                                    argb[y*Side+x]=(p.a<<24)|(p.r<<16)|(p.g<<8)|p.b;
                                }
                            host.Call("publishIcon",key,argb);
                        } finally {
                            RenderTexture.ReleaseTemporary(owned);
                            pending--;
                        }
                    });
                    target=null;
                } catch {pending--;throw;}
            } catch (Exception ex) {
                Debug.LogWarning("OpenDS preview unavailable: "+ex.GetType().Name);
            } finally { if(target)RenderTexture.ReleaseTemporary(target); }
        }
    }
}
#endif
