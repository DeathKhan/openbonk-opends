// SPDX-License-Identifier: GPL-3.0-or-later
using Assets.Scripts.Saves___Serialization.Progression.Achievements;
using UnityEngine;

namespace OpenDS
{
    internal static class OpenDsQuestVisibility
    {
        internal static bool Listed(MyAchievement quest) =>
            quest && quest.CanShowInMenu();

        internal static string Unlock(MyAchievement quest, bool complete) =>
            complete && Listed(quest) ? quest.GetUnlockedString() : "";

        internal static Texture Icon(MyAchievement quest) => Listed(quest) ? quest.GetIcon() : null;

        // The stock quest list shows a silhouette before completion. Preserve the
        // permitted outline while discarding the color, pattern and interior detail.
        internal static int[] Silhouette(int[] pixels, int side)
        {
            var result = new int[pixels.Length];
            for (int y = 0; y < side; y++) for (int x = 0; x < side; x++) {
                int i = y * side + x;
                int alpha = (int)((uint)pixels[i] >> 24);
                if (alpha > 0) result[i] = (alpha << 24) | 0x101918;
                else {
                    int edge = 0;
                    if (x > 0) edge = (int)((uint)pixels[i-1] >> 24);
                    if (x+1 < side) edge = System.Math.Max(edge,(int)((uint)pixels[i+1] >> 24));
                    if (y > 0) edge = System.Math.Max(edge,(int)((uint)pixels[i-side] >> 24));
                    if (y+1 < side) edge = System.Math.Max(edge,(int)((uint)pixels[i+side] >> 24));
                    if (edge > 0) result[i] = (edge << 24) | 0x829695;
                }
            }
            return result;
        }
    }
}
