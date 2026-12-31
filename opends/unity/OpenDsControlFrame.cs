// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using UnityEngine;
using UnityEngine.UI;

namespace OpenDS
{
    // The same pixel-aligned geometry draws quiet button borders and the
    // separate corner cursor. Neither graphic participates in hit testing.
    internal sealed class OpenDsControlFrame : MaskableGraphic
    {
        internal const float CornerStroke = 3.5f;
        internal bool cornersOnly;
        internal float OutwardTravel {get;private set;}
        private static readonly Color32 Lit = new Color32(255,244,201,255);
        private static readonly Color32 Dim = new Color32(179,171,141,255);
#if UNITY_ANDROID
        private float nextMotionCheck;
        private bool motionEnabled = true;
#endif

        private void Update()
        {
            if (!cornersOnly) return;
            float now = Time.unscaledTime;
#if UNITY_ANDROID
            if (now >= nextMotionCheck) {
                nextMotionCheck = now + 1f;
                using (var animator = new AndroidJavaClass("android.animation.ValueAnimator"))
                    motionEnabled = animator.CallStatic<bool>("areAnimatorsEnabled");
            }
            if (!motionEnabled) {
                OutwardTravel = 0f;
                color = Lit;
                return;
            }
#endif
            // This mesh supplies its own vertex colours. Animate those colours
            // independently of changes to the selected item or its detail panel.
            float phase = .5f + .5f * Mathf.Cos(now * (2f * Mathf.PI / 1.8f));
            OutwardTravel = 3f * (1f - phase);
            color = Color32.Lerp(Dim, Lit, phase);
        }

        private void Strip(VertexHelper mesh, float x0, float y0, float x1, float y1)
        {
            if (x0>=x1 || y0>=y1) return;
            int start=mesh.currentVertCount;
            mesh.AddVert(new Vector3(x0,y0), color, Vector2.zero);
            mesh.AddVert(new Vector3(x0,y1), color, Vector2.zero);
            mesh.AddVert(new Vector3(x1,y1), color, Vector2.zero);
            mesh.AddVert(new Vector3(x1,y0), color, Vector2.zero);
            mesh.AddTriangle(start,start+1,start+2);
            mesh.AddTriangle(start,start+2,start+3);
        }
        protected override void OnPopulateMesh(VertexHelper mesh)
        {
            mesh.Clear();
            var r=GetPixelAdjustedRect();
            float arm=Mathf.Min(17f, Mathf.Min(r.width,r.height)*.25f);
            float t=Mathf.Min(cornersOnly ? CornerStroke : 1.8f, arm);
            if (t<=0) return;
            if (!cornersOnly) {
                Strip(mesh,r.xMin,r.yMin,r.xMax,r.yMin+t);
                Strip(mesh,r.xMin,r.yMax-t,r.xMax,r.yMax);
                Strip(mesh,r.xMin,r.yMin+t,r.xMin+t,r.yMax-t);
                Strip(mesh,r.xMax-t,r.yMin+t,r.xMax,r.yMax-t);
                return;
            }
            for(int i=0;i<4;i++) {
                bool left=(i&1)==0, bottom=(i&2)==0;
                float x=left?r.xMin:r.xMax-arm, y=bottom?r.yMin:r.yMax-arm;
                float upright=left?x:x+arm-t;
                float bar=bottom?y:y+arm-t;
                Strip(mesh,x,bar,x+arm,bar+t);
                Strip(mesh,upright,bottom?y+t:y,upright+t,bottom?y+arm:y+arm-t);
            }
        }
    }
}
#endif
