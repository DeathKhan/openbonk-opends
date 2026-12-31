package com.megabonk.launcher;

/**
 * Decides how to reconcile this device's save files with Steam Cloud. Pure
 * logic, so it can be checked on a desktop JVM.
 *
 * For each save file the caller passes three SHA-1 digests (null when absent):
 * the file on this device, the file in Steam Cloud, and the file as it was at
 * this device's last successful sync. The files are reconciled as one unit, so
 * progression and stats never come from different devices.
 */
final class LauncherSteamCloudPlan {
    enum Action { NONE, DOWNLOAD, UPLOAD, CONFLICT }

    static Action decide(String[] local, String[] cloud, String[] synced) {
        if (local.length != cloud.length || local.length != synced.length) throw new IllegalArgumentException("file count");
        boolean download = false, upload = false, conflict = false;
        for (int i = 0; i < local.length; i++) {
            String l = local[i], c = cloud[i], s = synced[i];
            if (same(l, c)) continue;
            if (c == null) upload = true;                       // nothing in the cloud yet
            else if (l == null) download = true;                // nothing on this device yet
            else if (s != null && s.equals(l)) download = true; // only the cloud changed
            else if (s != null && s.equals(c)) upload = true;   // only this device changed
            else conflict = true;                               // both changed, or never synced and different
        }
        if (conflict || (download && upload)) return Action.CONFLICT;
        if (download) return Action.DOWNLOAD;
        return upload ? Action.UPLOAD : Action.NONE;
    }

    static boolean stillCurrent(long expectedAccount, long activeAccount, String[] expectedLocal, String[] actualLocal,
                                String[] expectedRemote, String[] actualRemote) {
        return activeAccount != 0 && expectedAccount == activeAccount &&
                java.util.Arrays.equals(expectedLocal, actualLocal) && java.util.Arrays.equals(expectedRemote, actualRemote);
    }

    // Retain each source separately. Sorting the combined filenames ranks every
    // "-cloud-" backup ahead of even the newest local save, regardless of date.
    static java.io.File[] expiredBackups(java.io.File root, java.io.File newest, String prefix, int keep) {
        if (keep < 1) throw new IllegalArgumentException("backup retention");
        java.util.regex.Pattern match = java.util.regex.Pattern.compile(
                java.util.regex.Pattern.quote(prefix) + "[0-9]{8}-[0-9]{6}(-[0-9]{3})?");
        java.io.File[] others = root.listFiles(file -> !file.equals(newest) &&
                match.matcher(file.getName()).matches() &&
                java.nio.file.Files.isDirectory(file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS));
        if (others == null || others.length < keep) return new java.io.File[0];
        java.util.Arrays.sort(others, java.util.Comparator.comparing(java.io.File::getName));
        return java.util.Arrays.copyOf(others, others.length - keep + 1);
    }

    private static boolean same(String a, String b) { return a == null ? b == null : a.equals(b); }

    private LauncherSteamCloudPlan() {}
}
