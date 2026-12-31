// SPDX-License-Identifier: GPL-3.0-or-later
namespace OpenDS
{
    // A single launch may bridge Android's asynchronous Presentation.show().
    // Seeing the presentation even once retires this grace period. A later
    // dismissal (e.g. another app taking the panel) must restore the controls
    // immediately, never start a second wait.
    internal struct OpenDsTitleStartup
    {
        private bool pending, started;
        private float deadline;

        internal OpenDsTitleStartup(bool candidate)
        {
            pending=candidate;
            started=false;
            deadline=0;
        }

        internal bool Reserve(bool presenting, bool title, float now)
        {
            if (presenting) pending=false;
            if (!pending) return false;
            if (!started) {
                if (!title) return false;
                started=true;
                deadline=now+1.25f;
            }
            if (!title || now>=deadline) pending=false;
            return pending;
        }
    }
}
