package com.megabonk.launcher;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Read-only input. The archive is local to the importing app and never written to Steam. */
final class LauncherGameFolder {
    interface Source {
        boolean directory(String path) throws IOException;
        InputStream open(String path) throws IOException;
        long length(String path) throws IOException;
    }

    static final LauncherGameFolder WINDOWS = new LauncherGameFolder("Windows",
        LauncherSteamInventory.WINDOWS_PATHS, LauncherSteamInventory.WINDOWS_SIZES, LauncherSteamInventory.WINDOWS_SHA256);
    static final LauncherGameFolder LINUX = new LauncherGameFolder("Linux",
        LauncherSteamInventory.PATHS, LauncherSteamInventory.SIZES, LauncherSteamInventory.SHA256);

    final String platform;
    private final String[] paths, hashes;
    private final long[] sizes;
    final long bytes;

    LauncherGameFolder(String platform, String[] paths, long[] sizes, String[] hashes) {
        this.platform = platform;
        this.paths = paths;
        this.sizes = sizes;
        this.hashes = hashes;
        long total = 0;
        for (long size : sizes) total = Math.addExact(total, size);
        bytes = total;
    }

    // DroidDeck's SAF document IDs are absolute paths. Resolve only descendants
    // of the selected tree, including when a user grants an intermediate folder.
    static final String DEFAULT_LIBRARY = "files/linuxfs/root/.local/share/Steam/steamapps";
    private static final String ALT_LIBRARY = "files/linuxfs/root/.droiddeck-x64/.local/share/Steam/steamapps";

    static java.util.Set<String> libraryPaths(String appRoot, String treeId) {
        java.util.Set<String> paths = new java.util.LinkedHashSet<>();
        paths.add("");
        paths.add("steamapps");
        if (appRoot != null && treeId != null) {
            for (String library : new String[]{DEFAULT_LIBRARY, ALT_LIBRARY}) {
                String path = appRoot + "/" + library;
                if (path.startsWith(treeId + "/")) paths.add(path.substring(treeId.length() + 1));
            }
        }
        // Also accept a relocated or exported tree with the same structure.
        paths.add(DEFAULT_LIBRARY);
        paths.add(ALT_LIBRARY);
        return paths;
    }

    // Only parse a manifest if it is inside the selected tree. A direct data grant never needs one.
    static String installDirectory(InputStream manifest) throws IOException {
        if (manifest == null) throw new IOException("folder unavailable");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = manifest.read(buffer)) != -1) {
            if (count == 0 || out.size() + count > 1024 * 1024) throw new IOException("invalid game manifest");
            out.write(buffer, 0, count);
        }
        java.util.regex.Matcher pairs = java.util.regex.Pattern.compile(
                "\"(appid|installdir|StateFlags|buildid)\"\\s+\"([^\"\\r\\n]*)\"", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(out.toString("UTF-8"));
        java.util.Map<String,String> values = new java.util.HashMap<>();
        while (pairs.find()) {
            if (values.put(pairs.group(1).toLowerCase(Locale.ROOT), pairs.group(2)) != null)
                throw new IOException("invalid game manifest");
        }
        String dir = values.get("installdir");
        if (!String.valueOf(LauncherSteamInventory.APP_ID).equals(values.get("appid")) || dir == null ||
                dir.isEmpty() || dir.equals(".") || dir.equals("..") || dir.indexOf('/') >= 0 ||
                dir.indexOf('\\') >= 0 || dir.indexOf(0) >= 0) throw new IOException("invalid game manifest");
        if (!"4".equals(values.get("stateflags"))) throw new IOException("incomplete game files");
        return dir;
    }

    static LauncherGameFolder identify(Source source) throws IOException {
        boolean win = source.directory("StreamingAssets/aa/StandaloneWindows64");
        boolean linux = source.directory("StreamingAssets/aa/StandaloneLinux64");
        if (win == linux) throw new IOException(win ? "mixed platforms" : "missing game folder");
        LauncherGameFolder result = win ? WINDOWS : LINUX;
        for (int i = 0; i < result.paths.length; i++) {
            long length = source.length(result.paths[i]);
            if (length >= 0 && length != result.sizes[i]) throw new IOException("incompatible game files");
        }
        return result;
    }

    /** A successful return transfers ownership of the archive to the staged importer. */
    File stage(Source source, File work, IntConsumer report) throws IOException {
        long free = work.getUsableSpace();
        if (free > 0 && free < bytes + (32L << 20)) throw new IOException("ENOSPC");
        File file = File.createTempFile("opends-source-", ".zip", work);
        boolean complete = false;
        try {
            MessageDigest sha;
            try { sha = MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
            byte[] buffer = new byte[131072];
            long done = 0;
            int last = -1;
            try (FileOutputStream fos = new FileOutputStream(file);
                 ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(fos, buffer.length))) {
                // Local temporary file. Avoid spending CPU compressing game data twice.
                zip.setLevel(0);
                for (int i = 0; i < paths.length; i++) {
                    sha.reset();
                    ZipEntry entry = new ZipEntry("Megabonk_Data/" + paths[i]);
                    entry.setTime(315532800000L);
                    zip.putNextEntry(entry);
                    long remaining = sizes[i];
                    try (InputStream in = source.open(paths[i])) {
                        if (in == null) throw new IOException("missing game file");
                        while (remaining > 0) {
                            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                            int n = in.read(buffer, 0, (int)Math.min(remaining, buffer.length));
                            if (n <= 0) throw new IOException("incomplete game files");
                            sha.update(buffer, 0, n);
                            zip.write(buffer, 0, n);
                            remaining -= n;
                            done += n;
                            int percent = (int)(100 * done / bytes);
                            if (percent != last) { report.accept(percent); last = percent; }
                        }
                        if (in.read() != -1) throw new IOException("incompatible game files");
                    }
                    StringBuilder actual = new StringBuilder();
                    for (byte b : sha.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
                    if (!actual.toString().equals(hashes[i])) throw new IOException("incompatible game files");
                    zip.closeEntry();
                }
                // Extra metadata/scene files needed by the template-free DirectSteamObbConverter
                String aaTarget = "Windows".equals(platform) ? "StandaloneWindows64" : "StandaloneLinux64";
                String[] directExtras = {
                    "globalgamemanagers",
                    "level0",
                    "level3",
                    "sharedassets3.assets",
                    "StreamingAssets/aa/catalog.json",
                    "StreamingAssets/aa/settings.json",
                    "StreamingAssets/aa/" + aaTarget + "/localization-locales_assets_all.bundle"
                };
                for (String extra : directExtras) {
                    try (InputStream in = source.open(extra)) {
                        if (in == null) continue;
                        ZipEntry entry = new ZipEntry("Megabonk_Data/" + extra);
                        entry.setTime(315532800000L);
                        zip.putNextEntry(entry);
                        int n;
                        while ((n = in.read(buffer)) != -1) {
                            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                            zip.write(buffer, 0, n);
                        }
                        zip.closeEntry();
                    } catch (IOException ignored) { }
                }
                zip.finish();
                zip.flush();
                fos.getFD().sync();
            }
            complete = true;
            return file;
        } finally {
            if (!complete) file.delete();
        }
    }
}
