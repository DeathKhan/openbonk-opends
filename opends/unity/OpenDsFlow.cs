// SPDX-License-Identifier: GPL-3.0-or-later
namespace OpenDS
{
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
