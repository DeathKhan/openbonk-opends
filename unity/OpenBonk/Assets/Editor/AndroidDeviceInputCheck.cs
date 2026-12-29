using System;
using System.Reflection;
using UnityEngine;

public static class AndroidDeviceInputCheck
{
    public static void Run()
    {
        var type = typeof(MyInputManager).Assembly.GetType("AndroidDeviceInput", true);
        var combine = type.GetMethod("CombineMovement", BindingFlags.Static | BindingFlags.NonPublic);
        Vector2 Move(Vector2 stick, Vector2 dpad) => (Vector2)combine.Invoke(null, new object[] { stick, dpad });
        void Check(Vector2 actual, Vector2 expected, string why)
        {
            if ((actual - expected).sqrMagnitude > .000001f) throw new Exception(why + ": " + actual);
        }
        Check(Move(Vector2.zero, Vector2.zero), Vector2.zero, "idle");
        Check(Move(new Vector2(.1f, .1f), Vector2.zero), Vector2.zero, "stick drift");
        Check(Move(new Vector2(.25f, 0), Vector2.zero), Vector2.zero, "dead zone boundary");
        Check(Move(new Vector2(.625f, 0), Vector2.zero), new Vector2(.5f, 0), "analog magnitude");
        Check(Move(new Vector2(0, -1), Vector2.zero), new Vector2(0, -1), "full backward");
        Check(Move(Vector2.zero, new Vector2(-1, 1)), new Vector2(-1, 1), "diagonal dpad");
        Check(Move(new Vector2(.4f, 0), new Vector2(-1, 0)), new Vector2(-1, 0), "dpad overrides partial stick");
        Check(Move(new Vector2(1, 0), new Vector2(0, 1)), Vector2.one, "independent axes");
        Check(Move(new Vector2(4, -4), Vector2.zero), new Vector2(1, -1), "clamp invalid device range");
        var look = type.GetMethod("FilterLook", BindingFlags.Static | BindingFlags.NonPublic);
        Vector2 Look(Vector2 raw) => (Vector2)look.Invoke(null, new object[] { raw });
        Check(Look(new Vector2(.2f, -.1f)), Vector2.zero, "look dead zone");
        Check(Look(new Vector2(.8f, -.6f)), new Vector2(.8f, -.6f), "look sign and magnitude");
        Check(Look(new Vector2(4, -4)), new Vector2(1, -1), "look clamp");
        var eight = typeof(AndroidNativeInput).GetMethod("ToEightDirections", BindingFlags.Static | BindingFlags.NonPublic);
        Vector2 Eight(float x, float y) => (Vector2)eight.Invoke(null, new object[] { new Vector2(x, y) });
        Check(Eight(0, 0), Vector2.zero, "WASD stick at rest");
        Check(Eight(.2f, .2f), Vector2.zero, "WASD stick needs half its travel");
        Check(Eight(.4f, 0), Vector2.right, "WASD stick has no speeds in between");
        Check(Eight(-1, .3f), Vector2.left, "WASD stick keeps an uneven push straight");
        Check(Eight(.38f, .92f), Vector2.up, "WASD straight sector edge");
        Check(Eight(.4f, .92f), Vector2.one, "WASD diagonal sector edge");
        Check(Eight(.7f, -.7f), new Vector2(1, -1), "WASD diagonal is two full keys");
        Check(Eight(0, -1), Vector2.down, "WASD D-pad stays the same");
        var nav = typeof(AndroidNativeInput).GetMethod("ResolveUiAxis", BindingFlags.Static | BindingFlags.NonPublic);
        float Nav(string axis, bool available, Vector2 move, float legacy, params KeyCode[] keys)
        {
            Func<KeyCode, bool> key = code => Array.IndexOf(keys, code) >= 0;
            Func<string, float> fallback = name => legacy;
            return (float)nav.Invoke(null, new object[] { axis, available, move, key, fallback });
        }
        void Axis(float actual, float expected, string why)
        {
            if (Mathf.Abs(actual - expected) > .00001f) throw new Exception(why + ": " + actual);
        }
        Axis(Nav("Horizontal", true, Vector2.right, 0), 1, "native menu right without Unity axis");
        Axis(Nav("Vertical", true, Vector2.down, 0), -1, "native menu down without Unity axis");
        Axis(Nav("Vertical", true, Vector2.zero, 1), 0, "native release overrides stale Unity axis");
        Axis(Nav("Horizontal", true, Vector2.right, 1), 1, "duplicate inputs do not double navigation");
        Axis(Nav("Horizontal", true, Vector2.zero, 0, KeyCode.D), 1, "keyboard retained");
        Axis(Nav("Horizontal", true, Vector2.zero, 0, KeyCode.A, KeyCode.D), 0, "opposite keys cancel");
        Axis(Nav("NativeChestHorizontal", true, Vector2.zero, 1, KeyCode.D), 0, "chest blocks A/D");
        Axis(Nav("NativeChestHorizontal", true, Vector2.zero, 0, KeyCode.RightArrow), 1, "chest retains arrows");
        Axis(Nav("NativeChestHorizontal", true, Vector2.left, 0), -1, "chest retains controller");
        Axis(Nav("Vertical", false, Vector2.zero, -.8f), -.8f, "Unity fallback before native axes");
        Axis(Nav("Vertical", false, Vector2.up, 0), 1, "key-only D-pad fallback");
        Axis(Nav("Other", true, Vector2.one, .3f), .3f, "unrelated UI axes unchanged");
        // Exercise the real camera action path with native axes and no legacy input.
        var nativeAxes = type.GetProperty("HasControllerAxes", BindingFlags.Static | BindingFlags.NonPublic);
        var hasLook = type.GetProperty("HasControllerLook", BindingFlags.Static | BindingFlags.NonPublic);
        var nativeLook = type.GetProperty("Look", BindingFlags.Static | BindingFlags.NonPublic);
        var nativeMove = type.GetProperty("Move", BindingFlags.Static | BindingFlags.NonPublic);
        var nativeTriggers = type.GetProperty("Triggers", BindingFlags.Static | BindingFlags.NonPublic);
        var trigger = typeof(AndroidNativeInput).GetMethod("Trigger", BindingFlags.Static | BindingFlags.NonPublic);
        float Trigger(bool right) => (float)trigger.Invoke(null, new object[] { right });
        GameObject uiTest = null;
        try
        {
            nativeTriggers.SetValue(null, new Vector2(.7f, .2f));
            Axis(Trigger(false), 0, "Unity triggers before native axes");
            nativeAxes.SetValue(null, true); hasLook.SetValue(null, true);
            Axis(Trigger(false), .7f, "native left trigger");
            Axis(Trigger(true), .2f, "native right trigger");
            nativeLook.SetValue(null, new Vector2(.75f, -.5f));
            Axis(AndroidNativeInput.GetAxis("Look Horizontal"), .75f, "native horizontal reaches camera action");
            Axis(AndroidNativeInput.GetAxis("Look Vertical"), -.5f, "native vertical reaches camera action");
            nativeLook.SetValue(null, Vector2.zero);
            Axis(AndroidNativeInput.GetAxis("Look Horizontal"), 0, "camera stops at native neutral");
            uiTest = new GameObject("native menu input check");
            var inputType = typeof(AndroidNativeInput).Assembly.GetType("AndroidUiInputOverride", true);
            var input = (UnityEngine.EventSystems.BaseInput)uiTest.AddComponent(inputType);
            nativeMove.SetValue(null, Vector2.up);
            Axis(input.GetAxisRaw("Vertical"), 1, "StandaloneInputModule receives native menu vector");
            nativeMove.SetValue(null, Vector2.zero);
            Axis(input.GetAxisRaw("Vertical"), 0, "StandaloneInputModule receives release");
            if (input.GetButtonDown("Vertical")) throw new Exception("Legacy axis button can synthesize a phantom step");
        }
        finally
        {
            nativeAxes.SetValue(null, false); hasLook.SetValue(null, false); nativeLook.SetValue(null, Vector2.zero); nativeMove.SetValue(null, Vector2.zero); nativeTriggers.SetValue(null, Vector2.zero);
            if (uiTest != null) UnityEngine.Object.DestroyImmediate(uiTest);
        }
        AndroidInputBindingCheck.Run();
        AndroidMenuSwapCheck.Run();
        AndroidControllerBindingsCheck.Run();
        Debug.Log("AndroidDeviceInputCheck PASS: movement, WASD stick, native look/menu/trigger input and existing controller regressions");
    }
}
