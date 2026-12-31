// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

import java.util.Set;

public final class LauncherLibraryPathsCheck {
    public static void main(String[] args) {
        String app = "/data/user/0/com.droiddeck.launcher";
        Set<String> roots = LauncherGameFolder.libraryPaths(app, app + "/files/linuxfs/root");
        if (!roots.contains(".local/share/Steam/steamapps") ||
            !roots.contains(".droiddeck-x64/.local/share/Steam/steamapps"))
            throw new AssertionError("nested Linux home");
        Set<String> x64 = LauncherGameFolder.libraryPaths(app, app + "/files/linuxfs/root/.droiddeck-x64/.local");
        if (!x64.contains("share/Steam/steamapps") || x64.contains(".local/share/Steam/steamapps"))
            throw new AssertionError("x64 home");
        for (String path : LauncherGameFolder.libraryPaths(app, app + "/files/linux"))
            if (path.startsWith("fs/") || path.startsWith("/") || path.contains(".."))
                throw new AssertionError("partial segment or path traversal");
        Set<String> generic = LauncherGameFolder.libraryPaths(null, "other");
        if (!generic.contains("") || !generic.contains("steamapps") || !generic.contains(LauncherGameFolder.DEFAULT_LIBRARY))
            throw new AssertionError("generic folder import");
        System.out.println("PASS: standard and x64 DroidDeck grants, nested folders and generic libraries");
    }
}
