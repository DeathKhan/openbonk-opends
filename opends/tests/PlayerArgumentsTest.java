// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

public class PlayerArgumentsTest {
    public static void main(String[] args) {
        String duo = "Retroid Pocket Duo Lite Plus";
        String input = "-force-vulkan -platform-android-gfxdeviceworker-affinity little";
        String configured = OpenDsPlayerArguments.forDevice("Moorechip", duo, input);
        if (!configured.equals(input + " -platform-android-unitymain-affinity 0xf8 -platform-android-jobworker-affinity 0x78"))
            throw new AssertionError(configured);
        if (!configured.equals(OpenDsPlayerArguments.forDevice("Moorechip", duo, configured))
                || OpenDsPlayerArguments.forDevice("Retroid", duo, null) != null
                || !input.equals(OpenDsPlayerArguments.forDevice("Moorechip", "Other handheld", input)))
            throw new AssertionError("Device selection or explicit arguments changed");
        String defaults = OpenDsPlayerArguments.forDevice("Moorechip", duo, null);
        if (!defaults.startsWith("-platform-android-unitymain-affinity 0xf8")
                || !defaults.contains("-platform-android-gfxdeviceworker-affinity 0x78"))
            throw new AssertionError(defaults);
    }
}
