// SPDX-License-Identifier: GPL-3.0-or-later
namespace OpenDS
{
    // A revision can change while a widget is being edited. Only a new
    // window starts the timeout. An unacknowledged producer cannot extend it.
    internal struct OpenDsHandoff
    {
        private int window;
        private float deadline;
        private bool acknowledged;
        internal bool Reserve(int id, int revision, int drawn, float now)
        {
            if (id==0) { this=default; return false; }
            if (window!=id) {
                window=id;deadline=now+1.25f;acknowledged=false;
            }
            if (revision!=0 && drawn==revision) {
                lastDrawn=revision;acknowledged=true;deadline=now+1.25f;
                return true;
            }
            // Explicit Game UI selection releases a previously drawn revision.
            if (acknowledged && drawn==0 && revision==lastDrawn) return false;
            return now<deadline;
        }
        internal bool Pending(float now) => window!=0 && !acknowledged && now<deadline;
        private int lastDrawn;
    }

    // The minimap is an optional data source. A reward, pause or modal can
    // still be live when the camera is gone or map visibility is restricted.
    internal readonly struct OpenDsFlow
    {
        internal readonly bool Panel, Map, Decisions;
        internal OpenDsFlow(bool loading, bool menu, bool ended, bool inventory, bool camera,
            bool concealed, bool paused, bool encounter, bool modal)
        {
            Decisions = !loading && (menu || ended || modal || encounter || (inventory && paused));
            Map = !loading && !menu && !ended && inventory && camera && !concealed;
            Panel = Decisions || Map;
        }

        internal static bool ReportReady(bool leaderboard, bool victory, bool stats, bool dead,
            bool proceed, float opacity) => !leaderboard && (victory || stats || (dead && proceed && opacity > .97f));

        internal static bool CanUseTool(int count, int cost, float gold, bool blocked)
            => !blocked && count > 0 && cost >= 0 && gold >= cost;
    }
}
