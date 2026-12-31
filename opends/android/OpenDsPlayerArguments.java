// SPDX-License-Identifier: GPL-3.0-or-later
package dev.opends;

/** Unity classifies only core 7 as big on this Duo. Its foreground CPU set includes cores 3–7. */
public final class OpenDsPlayerArguments {
    private OpenDsPlayerArguments() {}

    public static String forDevice(String manufacturer, String model, String commandLine) {
        if (!"Moorechip".equalsIgnoreCase(manufacturer) || !"Retroid Pocket Duo Lite Plus".equals(model))
            return commandLine;

        String args = commandLine == null ? "" : commandLine;
        args = withDefault(args, "-platform-android-unitymain-affinity", "0xf8");
        args = withDefault(args, "-platform-android-gfxdeviceworker-affinity", "0x78");
        return withDefault(args, "-platform-android-jobworker-affinity", "0x78");
    }

    private static String withDefault(String args, String flag, String value) {
        for (String token : args.split("\\s+"))
            if (token.equals(flag) || token.startsWith(flag + "=")) return args;
        return (args.isEmpty() ? "" : args + " ") + flag + " " + value;
    }
}
