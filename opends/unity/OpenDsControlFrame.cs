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
        internal bool cornersOnly;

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
            float t=Mathf.Min(cornersOnly ? 3.5f : 1.8f, arm);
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
