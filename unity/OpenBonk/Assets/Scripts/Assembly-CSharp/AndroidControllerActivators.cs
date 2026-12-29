using System;
using System.IO;
using UnityEngine;

// Launcher-owned rules are separate from the game's normal action bindings.
public static class AndroidControllerActivators
{
    private static ControllerActivators.Engine engine = new ControllerActivators.Engine(null);
    private static bool loaded, wasFocused;
    private static string controllers;
    private static int controllerRevision;
    private static readonly bool[] triggerHeld = new bool[2];
    internal static void Suspend() { engine.Step(0, 0, false); loaded = false; }
    public static bool Consumes(int button) => button >= 0 && button < ControllerActivators.ButtonCount && (engine.Consumed & (1 << button)) != 0;
    public static bool Held(string action) => engine.Held(action);
    public static bool Down(string action) => engine.Down(action);
    public static bool HasAction(string action) { Load(); return engine.HasAction(action); }
    // The left stick moves in eight directions at full speed, like WASD.
    internal static bool DigitalMove { get; private set; }
    private static void Load()
    {
        if (loaded) return;
        loaded = true;
#if UNITY_ANDROID && !UNITY_EDITOR
        try
        {
            var path = Path.Combine(Application.persistentDataPath, "controller-activators.json");
            if (!File.Exists(path)) { Apply(null); return; }
            if (new FileInfo(path).Length > 32768) throw new InvalidDataException("Settings file is too large");
            var settings = JsonUtility.FromJson<ControllerActivators.Settings>(File.ReadAllText(path));
            if (settings == null || !settings.Valid()) throw new InvalidDataException("Invalid controller rules");
            Apply(settings);
        }
        catch (Exception e) { Apply(null); Debug.LogWarning("Launcher controller settings disabled: " + e.Message); }
#endif
    }
    private static void Apply(ControllerActivators.Settings settings)
    {
        engine = new ControllerActivators.Engine(settings);
        settings = settings ?? new ControllerActivators.Settings();
        DigitalMove = settings.digitalMove;
        AndroidDeviceInput.SetRightStick(settings.lookAxisX, settings.lookAxisY, settings.lookInvertX, settings.lookInvertY);
    }
    internal static void Sample(float left, float right)
    {
#if UNITY_ANDROID && !UNITY_EDITOR
        bool focused = Application.isFocused;
        if (focused && !wasFocused) loaded = false;
        wasFocused = focused; Load();
        string devices = string.Join("\n", Input.GetJoystickNames());
        bool changed = controllers != devices || controllerRevision != AndroidDeviceInput.ControllerRevision;
        controllers = devices; controllerRevision = AndroidDeviceInput.ControllerRevision;
        int buttons = 0;
        for (int i = 0; i < ControllerActivators.ButtonCount; i++)
        {
            // Android owns digital releases; Unity can retain stale button state across focus changes.
            bool held = (AndroidDeviceInput.ControllerButtons & (1 << i)) != 0;
            if (i == 6 || i == 7)
            {
                int t = i - 6; float value = t == 0 ? left : right;
                triggerHeld[t] = triggerHeld[t] ? value > .4f : value >= .5f;
                held |= triggerHeld[t];
            }
            if (held) buttons |= 1 << i;
        }
        bool active = !changed && AndroidDeviceInput.WantsPointerCapture() && !AndroidControllerBindings.IsListening;
        engine.Step(Time.realtimeSinceStartupAsDouble, buttons, active);
#endif
    }
}
