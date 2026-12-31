// SPDX-License-Identifier: GPL-3.0-or-later
package com.megabonk.launcher;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * Safe SAF-based save bridge between OpenDS (Saves/CloudDir/0) and DroidDeck's
 * Megabonk Proton prefix (compatdata/3405340/.../Saves/CloudDir/<steam64>).
 *
 * Never overwrites silently on conflict, validates both files with LauncherSaveCheck
 * (enforcing vanilla-only saves before exporting to PC/Steam Cloud), and retains
 * up to 5 timestamped backups before any write.
 */
final class LauncherDroidDeckSaves {
    static final String SAVES_SUBPATH =
        "files/linuxfs/root/.local/share/Steam/steamapps/compatdata/3405340"
        + "/pfx/drive_c/users/steamuser/AppData/LocalLow/Ved/Megabonk/Saves";
    static final int MAX_BACKUPS = 5;
    private static final long FILE_LIMIT = 8L * 1024 * 1024;
    private static final String PREFS = "opends-droiddeck-saves";
    private static final String[] COLUMNS = {
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE
    };

    enum State { IN_SYNC, IMPORT_SAFE, EXPORT_SAFE, CONFLICT, MISSING_BOTH }

    static final class Snapshot {
        final String account;
        final byte[] progression;
        final byte[] stats;
        final String digest;
        Snapshot(String account, byte[] progression, byte[] stats, String digest) {
            this.account = account;
            this.progression = progression;
            this.stats = stats;
            this.digest = digest;
        }
    }

    static final class Status {
        final State state;
        final Snapshot local;
        final Snapshot remote;
        Status(State state, Snapshot local, Snapshot remote) {
            this.state = state;
            this.local = local;
            this.remote = remote;
        }
    }

    /** Abstraction over a remote Saves directory (Android SAF in production, filesystem in tests). */
    interface Store {
        List<String> listAccounts() throws IOException;
        byte[] readFile(String account, String name) throws IOException;
        void writeFile(String account, String name, byte[] data) throws IOException;
    }

    static Intent picker(Context context) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        ProviderInfo provider = LauncherDroidDeck.provider(context);
        if (provider != null && provider.applicationInfo != null && provider.applicationInfo.dataDir != null) {
            Uri hint = DocumentsContract.buildDocumentUri(
                LauncherDroidDeck.AUTHORITY,
                provider.applicationInfo.dataDir + "/" + SAVES_SUBPATH);
            pick.putExtra(DocumentsContract.EXTRA_INITIAL_URI, hint);
        }
        return pick;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Uri savedTree(Context context) {
        String s = prefs(context).getString("tree", null);
        return s == null ? null : Uri.parse(s);
    }

    static String lastLocalDigest(Context context) {
        return prefs(context).getString("lastLocal", null);
    }

    static String lastRemoteDigest(Context context) {
        return prefs(context).getString("lastRemote", null);
    }

    static void recordSync(Context context, String localDigest, String remoteDigest) {
        prefs(context).edit()
            .putString("lastLocal", localDigest)
            .putString("lastRemote", remoteDigest)
            .apply();
    }

    static boolean rememberTree(Context context, Uri tree) {
        try {
            int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
            context.getContentResolver().takePersistableUriPermission(tree, flags);
            Uri prev = savedTree(context);
            prefs(context).edit().putString("tree", tree.toString()).apply();
            if (prev != null && !prev.equals(tree)) {
                try { context.getContentResolver().releasePersistableUriPermission(prev, flags); }
                catch (SecurityException | IllegalArgumentException ignored) {}
            }
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            // Fall back to read-only grant if provider only granted read
            try {
                context.getContentResolver().takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                prefs(context).edit().putString("tree", tree.toString()).apply();
                return true;
            } catch (SecurityException | IllegalArgumentException ignored) {
                return false;
            }
        }
    }

    static String digestPair(byte[] progression, byte[] stats) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(progression);
            md.update((byte) 0);
            md.update(stats);
            StringBuilder sb = new StringBuilder(64);
            for (byte b : md.digest()) sb.append(String.format(Locale.US, "%02x", b & 0xff));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Snapshot readLocal(File externalRoot) throws IOException {
        if (externalRoot == null) return null;
        ArrayList<String> accounts = LauncherProfileExport.accounts(externalRoot);
        String id = accounts.contains("0") ? "0" : (accounts.isEmpty() ? null : accounts.get(0));
        if (id == null) return null;
        File dir = new File(externalRoot, "Saves/CloudDir/" + id);
        byte[] prog = readBounded(new File(dir, "progression.json"));
        byte[] stats = readBounded(new File(dir, "stats.json"));
        LauncherSaveCheck.read(prog, stats);
        return new Snapshot(id, prog, stats, digestPair(prog, stats));
    }

    static Snapshot readRemote(Store remote) throws IOException {
        List<String> accounts = remote.listAccounts();
        if (accounts.isEmpty()) return null;
        // Prefer a real Steam64 ID over "0" when multiple folders exist
        String chosen = accounts.get(0);
        for (String id : accounts) {
            if (!"0".equals(id)) { chosen = id; break; }
        }
        byte[] prog = remote.readFile(chosen, "progression.json");
        byte[] stats = remote.readFile(chosen, "stats.json");
        if (prog == null || stats == null) return null;
        LauncherSaveCheck.read(prog, stats);
        return new Snapshot(chosen, prog, stats, digestPair(prog, stats));
    }

    static Status inspect(File externalRoot, Store remote, String lastLocal, String lastRemote) throws IOException {
        Snapshot local = readLocal(externalRoot);
        Snapshot rem = readRemote(remote);
        if (local == null && rem == null) return new Status(State.MISSING_BOTH, null, null);
        if (local == null) return new Status(State.IMPORT_SAFE, null, rem);
        if (rem == null) return new Status(State.EXPORT_SAFE, local, null);
        if (local.digest.equals(rem.digest)) return new Status(State.IN_SYNC, local, rem);
        boolean localChanged = lastLocal == null || !local.digest.equals(lastLocal);
        boolean remoteChanged = lastRemote == null || !rem.digest.equals(lastRemote);
        if (!localChanged && remoteChanged) return new Status(State.IMPORT_SAFE, local, rem);
        if (localChanged && !remoteChanged) return new Status(State.EXPORT_SAFE, local, rem);
        return new Status(State.CONFLICT, local, rem);
    }

    static File backupSnapshot(File externalRoot, String tag, Snapshot snap) throws IOException {
        if (snap == null) return null;
        File backups = new File(externalRoot, "Saves/Backups");
        if (!backups.isDirectory() && !backups.mkdirs()) throw new IOException("cannot create backups directory");
        String stamp = tag + "-" + System.currentTimeMillis();
        File dir = new File(backups, stamp);
        int n = 1;
        while (dir.exists()) dir = new File(backups, stamp + "-" + (n++));
        if (!dir.mkdirs()) throw new IOException("cannot create backup folder");
        writeAtomic(new File(dir, "progression.json"), snap.progression);
        writeAtomic(new File(dir, "stats.json"), snap.stats);
        pruneBackups(backups, tag, MAX_BACKUPS);
        return dir;
    }

    static void pruneBackups(File backupsDir, String tagPrefix, int keep) {
        File[] all = backupsDir.listFiles((d, name) -> name.startsWith(tagPrefix + "-"));
        if (all == null || all.length <= keep) return;
        Arrays.sort(all, (a, b) -> a.getName().compareTo(b.getName()));
        for (int i = 0; i < all.length - keep; i++) deleteTree(all[i]);
    }

    /** Copies validated DroidDeck save into OpenDS local Saves/CloudDir/<id>, backing up first. */
    static String importFromDroidDeck(File externalRoot, Store remote) throws IOException {
        Snapshot rem = readRemote(remote);
        if (rem == null) throw new IOException("No valid Megabonk save found in DroidDeck folder.");
        Snapshot existing = readLocal(externalRoot);
        if (existing != null) backupSnapshot(externalRoot, "droiddeck-local", existing);
        String targetId = existing != null ? existing.account : "0";
        File dir = new File(externalRoot, "Saves/CloudDir/" + targetId);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create local save directory");
        writeAtomic(new File(dir, "progression.json"), rem.progression);
        writeAtomic(new File(dir, "progression.json.bak"), rem.progression);
        writeAtomic(new File(dir, "stats.json"), rem.stats);
        writeAtomic(new File(dir, "stats.json.bak"), rem.stats);
        return rem.digest;
    }

    /** Copies vanilla-verified OpenDS save into DroidDeck's Steam account folder, backing up remote first. */
    static String exportToDroidDeck(File externalRoot, Store remote) throws IOException {
        Snapshot local = readLocal(externalRoot);
        if (local == null) throw new IOException("No local OpenDS save found to export.");
        // Refuse to push mod-only data into PC / Steam Cloud saves
        LauncherSaveCheck.requireVanilla(local.progression, local.stats);
        Snapshot existingRem = readRemote(remote);
        if (existingRem != null) backupSnapshot(externalRoot, "droiddeck-remote", existingRem);
        String remoteAccount = existingRem != null ? existingRem.account : "0";
        remote.writeFile(remoteAccount, "progression.json", local.progression);
        remote.writeFile(remoteAccount, "stats.json", local.stats);
        return local.digest;
    }

    /** Restores a backup directory created by backupSnapshot into the local account folder. */
    static void restoreBackup(File backupDir, File externalRoot, String targetId) throws IOException {
        byte[] prog = readBounded(new File(backupDir, "progression.json"));
        byte[] stats = readBounded(new File(backupDir, "stats.json"));
        LauncherSaveCheck.read(prog, stats);
        File dir = new File(externalRoot, "Saves/CloudDir/" + targetId);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("cannot create local save directory");
        writeAtomic(new File(dir, "progression.json"), prog);
        writeAtomic(new File(dir, "progression.json.bak"), prog);
        writeAtomic(new File(dir, "stats.json"), stats);
        writeAtomic(new File(dir, "stats.json.bak"), stats);
    }

    static byte[] readBounded(File f) throws IOException {
        if (!f.isFile()) throw new IOException("missing " + f.getName());
        long len = f.length();
        if (len <= 0 || len > FILE_LIMIT) throw new IOException("invalid size for " + f.getName());
        try (InputStream in = new FileInputStream(f)) {
            return readStreamBounded(in);
        }
    }

    static byte[] readStreamBounded(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        long total = 0;
        for (int n; (n = in.read(buf)) != -1; ) {
            total += n;
            if (total > FILE_LIMIT) throw new IOException("save file too large");
            out.write(buf, 0, n);
        }
        if (total == 0) throw new IOException("empty save file");
        return out.toByteArray();
    }

    private static void writeAtomic(File dest, byte[] data) throws IOException {
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(data);
            out.getFD().sync();
        }
        if (!tmp.renameTo(dest)) {
            tmp.delete();
            throw new IOException("failed to replace " + dest.getName());
        }
    }

    private static void deleteTree(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) for (File c : children) deleteTree(c);
        }
        f.delete();
    }

    /** Android SAF implementation backed by DroidDeck's DocumentsProvider tree grant. */
    static final class SafStore implements Store {
        private final ContentResolver resolver;
        private final Uri tree;
        private final String cloudDirId;

        SafStore(Context context, Uri tree) throws IOException {
            if (tree == null || !ContentResolver.SCHEME_CONTENT.equals(tree.getScheme())
                    || !DocumentsContract.isTreeUri(tree)) {
                throw new IOException("Invalid folder grant.");
            }
            this.resolver = context.getContentResolver();
            this.tree = tree;
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            String cd = findChildDir(rootId, "CloudDir");
            this.cloudDirId = cd != null ? cd : rootId;
        }

        private Map<String, String> listChildren(String dirId, boolean wantDirs) throws IOException {
            Map<String, String> out = new LinkedHashMap<>();
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId);
            try (Cursor c = resolver.query(children, COLUMNS, null, null, null)) {
                if (c == null) return out;
                while (c.moveToNext()) {
                    String id = c.getString(0);
                    String name = c.getString(1);
                    String mime = c.getString(2);
                    boolean isDir = Document.MIME_TYPE_DIR.equals(mime);
                    if (isDir == wantDirs && name != null && id != null) out.put(name, id);
                }
            } catch (SecurityException e) {
                throw new IOException("Folder permission expired; reconnect DroidDeck saves.", e);
            }
            return out;
        }

        private String findChildDir(String parentId, String name) throws IOException {
            return listChildren(parentId, true).get(name);
        }

        @Override public List<String> listAccounts() throws IOException {
            List<String> result = new ArrayList<>();
            Map<String, String> dirs = listChildren(cloudDirId, true);
            for (Map.Entry<String, String> e : dirs.entrySet()) {
                if (!e.getKey().matches("[0-9]{1,20}")) continue;
                Map<String, String> files = listChildren(e.getValue(), false);
                if (files.containsKey("progression.json") && files.containsKey("stats.json")) {
                    result.add(e.getKey());
                }
            }
            Collections.sort(result);
            return result;
        }

        @Override public byte[] readFile(String account, String name) throws IOException {
            String accId = findChildDir(cloudDirId, account);
            if (accId == null) return null;
            String fileId = listChildren(accId, false).get(name);
            if (fileId == null) return null;
            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, fileId);
            try (InputStream in = resolver.openInputStream(doc)) {
                return in == null ? null : readStreamBounded(in);
            }
        }

        @Override public void writeFile(String account, String name, byte[] data) throws IOException {
            String accId = findChildDir(cloudDirId, account);
            if (accId == null) {
                Uri parent = DocumentsContract.buildDocumentUriUsingTree(tree, cloudDirId);
                Uri created = DocumentsContract.createDocument(resolver, parent, Document.MIME_TYPE_DIR, account);
                if (created == null) throw new IOException("Cannot create account folder in DroidDeck.");
                accId = DocumentsContract.getDocumentId(created);
            }
            String fileId = listChildren(accId, false).get(name);
            Uri doc;
            if (fileId != null) {
                doc = DocumentsContract.buildDocumentUriUsingTree(tree, fileId);
            } else {
                Uri accUri = DocumentsContract.buildDocumentUriUsingTree(tree, accId);
                doc = DocumentsContract.createDocument(resolver, accUri, "application/json", name);
                if (doc == null) throw new IOException("Cannot create " + name + " in DroidDeck.");
            }
            try (OutputStream out = resolver.openOutputStream(doc, "wt")) {
                if (out == null) throw new IOException("Cannot write " + name + " in DroidDeck.");
                out.write(data);
                out.flush();
            }
        }
    }

    private LauncherDroidDeckSaves() {}
}
