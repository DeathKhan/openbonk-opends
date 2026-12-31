// SPDX-License-Identifier: GPL-3.0-or-later
#if (UNITY_ANDROID || (OPENDS_STUDIO && UNITY_STANDALONE_LINUX)) && !UNITY_EDITOR
using Assets.Scripts.UI.DynamicWindows;
using UnityEngine;
using UnityEngine.EventSystems;
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX
using PanelHost = OpenDS.StudioHost;
#else
using PanelHost = UnityEngine.AndroidJavaObject;
#endif

namespace OpenDS
{
    internal sealed class OpenDsPauseMenu
    {
        private readonly OpenDsPanelLayer actions = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer prompt = new OpenDsPanelLayer();
        private readonly OpenDsPanelLayer cursor = new OpenDsPanelLayer();
        private OpenDsHandoff handoff;
        private PauseUi owner;
        private Transform column;

        internal void Present(PanelHost host, OpenDsChoices choices)
        {
            var pause = UiManager.Instance ? UiManager.Instance.pause : null;
            if (host == null || !pause || !pause.main || !pause.main.activeInHierarchy || !host.Call<bool>("isPresenting")) {
                Restore(); return;
            }
            if (owner != pause) {
                Restore();
                owner = pause;
                column = OpenDsChoices.PauseActions(pause);
            }
            var window = OpenDsChoices.PauseWindow(pause);
            if (!column || !window || !handoff.Reserve(window.GetInstanceID(), choices.PauseRevision(window),
                    host.Call<int>("drawnSetup"), Time.unscaledTime)) {
                actions.Restore(); prompt.Restore(); cursor.Restore(); return;
            }
            actions.Hide(column);
            var dialog = window as DWindowPrompt;
            prompt.Hide(dialog ? dialog.transform : null);
            var selected = EventSystem.current ? EventSystem.current.currentSelectedGameObject : null;
            var arrow = AlwaysUi.Instance ? AlwaysUi.Instance.selectionArrow : null;
            bool covered = selected && (selected.transform.IsChildOf(column) ||
                                        (dialog && selected.transform.IsChildOf(dialog.transform)));
            cursor.Hide(covered && arrow ? arrow.rectTransform : null);
        }

        internal void Inspect(bool active) { actions.Inspect(active); prompt.Inspect(active); }
        internal void Restore()
        {
            actions.Restore(); prompt.Restore(); cursor.Restore();
            owner = null; column = null; handoff = default;
        }
    }
}
#endif
