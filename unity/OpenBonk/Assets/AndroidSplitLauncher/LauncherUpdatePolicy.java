// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

/** One decision for startup, the Updates page, retries and the download boundary. */
final class LauncherUpdatePolicy {
    static final String APP = "dev.opends.megabonk";
    static final String REPO = "DeathKhan/openbonk-opends";
    static final String APK = "OpenBonk-OpenDS.apk";
    static final String TAG = "v[0-9]+[.][0-9]+[.][0-9]+(-[A-Za-z0-9.]+)?";
    static final long MAX_SIZE = 512L * 1024 * 1024;
    enum Status { PREVIEW, NO_RELEASE, INVALID, CURRENT, AVAILABLE }

    static boolean matchesAsset(String tag, String url) {
        return tag != null && tag.matches(TAG) &&
            ("https://github.com/" + REPO + "/releases/download/" + tag + "/" + APK).equals(url);
    }

    static Status check(String installedId, long installed, int schema, String targetId,
                        long code, String tag, String url, long size, String digest) {
        if (!APP.equals(installedId)) return Status.PREVIEW;
        if (schema != 1 || !APP.equals(targetId) || code < 0 || code > Integer.MAX_VALUE)
            return Status.INVALID;
        if (code == 0) return tag.isEmpty() && url.isEmpty() ? Status.NO_RELEASE : Status.INVALID;
        if (!matchesAsset(tag,url) || size <= 0 || size > MAX_SIZE ||
                digest == null || !digest.matches("[0-9a-f]{64}")) return Status.INVALID;
        return code > installed ? Status.AVAILABLE : Status.CURRENT;
    }

    static String message(Status status, boolean es) {
        switch (status) {
            case PREVIEW: return es ? "Esta versión de prueba no instala actualizaciones públicas." :
                    "Preview builds don’t install public updates.";
            case NO_RELEASE: return es ? "Todavía no hay una versión pública de OpenDS." :
                    "There is no public OpenDS release yet.";
            case INVALID: return es ? "No se pudo verificar una actualización de OpenDS." :
                    "Couldn’t verify an OpenDS update.";
            case AVAILABLE: return es ? "Actualización disponible" : "Update available";
            default: return es ? "Estás al día" : "Up to date";
        }
    }

    private LauncherUpdatePolicy() {}
}
