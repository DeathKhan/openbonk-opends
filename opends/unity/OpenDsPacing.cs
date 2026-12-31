// SPDX-License-Identifier: GPL-3.0-or-later
using System;

namespace OpenDS
{
    // Judge sustained gameplay only. Do not chase single expensive frames or menu pauses.
    internal sealed class OpenDsPacing
    {
        internal int Tier { get; private set; }
        internal int Profile { get; private set; }
        private int bad, good, samples;
        private float elapsed;

        internal void Select(int profile)
        {
            Profile = profile >= 0 && profile <= 3 ? profile : 0;
            bad = good = samples = Tier = 0;
            elapsed = 0;
        }
        internal int Target(int original)
        {
            if (Profile < 2) return original;
            int limit = Profile == 3 ? 30 : 60;
            return original > 0 ? Math.Min(original,limit) : limit;
        }
        internal int MapHz => Profile == 3 ? 15 : 20;
        internal float Scale(int shortSide)
        {
            if (Profile == 0 || shortSide <= 720) return 1;
            float floor = 720f / shortSide;
            return Profile >= 2 ? floor : Math.Max(floor, 1 - Tier * .1f);
        }
        internal bool Sample(float seconds, int target, int enemies)
        {
            if (Profile != 1) return false;
            if (!(seconds > 0 && seconds < .25f))
            {
                bad = good = samples = 0;
                elapsed = 0;
                return false;
            }
            elapsed += seconds;
            if (++samples < 10 || elapsed < 1.25f) return false;
            float fps = samples / elapsed;
            samples = 0;
            elapsed = 0;
            float budget = target > 0 ? Math.Min(60,target) : 60;
            // A dense wave needs headroom, but crowd count alone never lowers quality.
            bad = fps < budget * (enemies >= 180 ? .96f : .92f) ? bad + 1 : 0;
            good = fps >= budget * .98f ? good + 1 : 0;
            if (bad >= 2 && Tier < 3) { Tier++; bad = 0; return true; }
            if (good >= 5 && Tier > 0) { Tier--; good = 0; return true; }
            return false;
        }
    }
}
