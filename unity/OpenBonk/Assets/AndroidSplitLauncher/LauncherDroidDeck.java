package com.megabonk.launcher;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.util.zip.ZipFile;

/** A read grant for the player's single export, never broad storage access. */
final class LauncherDroidDeck {
    private static final String AUTHORITY = "com.android.externalstorage.documents";
    private static final String FOLDER = "primary:Download/DroidDeckPorts";
    static final Uri ZIP = DocumentsContract.buildDocumentUri(AUTHORITY, FOLDER + "/Megabonk.zip");

    static void configure(Intent picker) {
        picker.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(AUTHORITY, FOLDER));
        picker.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
    }

    static void remember(Context context, Uri selected) {
        if (!ZIP.equals(selected)) return;
        try {
            context.getContentResolver().takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // One-time grants still work for the current import.
        }
    }

    static boolean detected(Context context) {
        try (ParcelFileDescriptor fd = context.getContentResolver().openFileDescriptor(ZIP, "r")) {
            if (fd == null || fd.getStatSize() <= 0 || fd.getStatSize() > (1L << 30)) return false;
            try (ZipFile archive = new ZipFile("/proc/self/fd/" + fd.getFd())) {
                return archive.getEntry("Megabonk_Data/globalgamemanagers") != null
                    && archive.getEntry("Megabonk_Data/resources.assets") != null;
            }
        } catch (IOException | SecurityException | IllegalArgumentException unavailable) {
            return false;
        }
    }
}
