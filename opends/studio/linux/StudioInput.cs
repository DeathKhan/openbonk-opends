// SPDX-License-Identifier: GPL-3.0-or-later
#if OPENDS_STUDIO && UNITY_STANDALONE_LINUX && !UNITY_EDITOR
using UnityEngine;
using UnityEngine.EventSystems;

namespace OpenDS {
    // The prepared scenes defer enabling uGUI to the Android build callback.
    // Reattach input whenever a scene supplies its own EventSystem.
    [DefaultExecutionOrder(-32000)]
    public sealed class StudioInput : MonoBehaviour {
        static readonly bool silent = System.Environment.GetEnvironmentVariable("OPENDS_STUDIO_AUDIO") != "1";
        [RuntimeInitializeOnLoadMethod(RuntimeInitializeLoadType.BeforeSplashScreen)]
        static void Silence() {
            if (!silent) return;
            AudioListener.volume = 0;
            AudioListener.pause = true;
        }
        EventSystem previous;
        void Update() {
            Silence();
            AndroidNativeInput.SampleTriggers();
            var events = EventSystem.current;
            if (events == null || previous == events) return;
            previous = events;
            var module = events.GetComponent<StandaloneInputModule>();
            if (!module) return;
            var input = events.GetComponent<AndroidUiInputOverride>();
            if (!input) input = events.gameObject.AddComponent<AndroidUiInputOverride>();
            module.inputOverride = input;
            module.enabled = true;
        }
        void OnApplicationFocus(bool focused) {
            if (!focused) AndroidControllerActivators.Suspend();
        }
    }
}
#endif
