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
import java.util.HashMap;
import java.util.Map;

/** Android owns the permission prompt. No direct access to the other app's private filesystem. */
final class LauncherDroidDeck implements LauncherGameFolder.Source {
    static final String AUTHORITY = "com.droiddeck.launcher.documents";
    private static final String[] STARTS = {"", "Megabonk_Data", "Megabonk/Megabonk_Data"};
    private static final String[] COLUMNS = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE};
    private final ContentResolver resolver;
    private final Uri tree;
    private final Map<String, Map<String, Item>> directories = new HashMap<>();
    private Item root;

    private static final class Item {
        final String id;
        final boolean directory;
        final long size;
        Item(String id, boolean directory, long size) { this.id = id; this.directory = directory; this.size = size; }
    }

    static ProviderInfo provider(Context context) {
        return context.getPackageManager().resolveContentProvider(AUTHORITY, 0);
    }

    static Intent picker(Context context) {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        ProviderInfo provider = provider(context);
        if (provider != null && provider.applicationInfo.dataDir != null) {
            // A hint to DocumentsUI only. All file access uses the actual tree returned by Android.
            Uri hint = DocumentsContract.buildDocumentUri(AUTHORITY, provider.applicationInfo.dataDir + "/" + LauncherGameFolder.DEFAULT_LIBRARY + "/common/Megabonk/Megabonk_Data");
            pick.putExtra(DocumentsContract.EXTRA_INITIAL_URI, hint);
        }
        return pick;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("opends-game-source", Context.MODE_PRIVATE);
    }
    static Uri saved(Context context) {
        String value = preferences(context).getString("folder", null);
        return value == null ? null : Uri.parse(value);
    }
    static boolean remember(Context context, Uri selected, LauncherGameFolder verified) {
        try {
            context.getContentResolver().takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Uri old = saved(context);
            preferences(context).edit().putString("folder", selected.toString())
                    .putString("inventory", LauncherSteamInventory.INVENTORY)
                    .putString("platform", verified.platform).apply();
            if (old != null && !old.equals(selected)) release(context, old);
            return true;
        } catch (SecurityException | IllegalArgumentException unavailable) { return false; }
    }
    static void release(Context context, Uri tree) {
        try { context.getContentResolver().releasePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (SecurityException | IllegalArgumentException ignored) { }
    }

    LauncherDroidDeck(Context context, Uri tree) throws IOException {
        if (!ContentResolver.SCHEME_CONTENT.equals(tree.getScheme()) || !DocumentsContract.isTreeUri(tree))
            throw new IOException("missing game folder");
        this.tree = tree;
        resolver = context.getContentResolver();
        Item start = new Item(DocumentsContract.getTreeDocumentId(tree), true, -1);
        for (String path : STARTS) consider(child(start, path));
        if (root != null) return;
        ProviderInfo deck = AUTHORITY.equals(tree.getAuthority()) ? provider(context) : null;
        String appRoot = deck == null || deck.applicationInfo == null ? null : deck.applicationInfo.dataDir;
        IOException invalidManifest = null;
        for (String path : LauncherGameFolder.libraryPaths(appRoot, start.id)) {
            Item apps = child(start, path);
            if (apps == null || !apps.directory) continue;
            Item manifest = child(apps, "appmanifest_" + LauncherSteamInventory.APP_ID + ".acf");
            String dir = "Megabonk";
            if (manifest != null && !manifest.directory) {
                try (InputStream input = resolver.openInputStream(
                        DocumentsContract.buildDocumentUriUsingTree(tree, manifest.id))) {
                    dir = LauncherGameFolder.installDirectory(input);
                } catch (IOException unavailable) {
                    // An unfinished download in one Steam home must not hide the
                    // complete installation in the other. Never use this one.
                    invalidManifest = unavailable;
                    continue;
                }
            }
            consider(child(apps, "common/" + dir + "/Megabonk_Data"));
        }
        if (root == null && invalidManifest != null) throw invalidManifest;
        if (root == null) throw new IOException("missing game folder");
    }
    private void consider(Item candidate) throws IOException {
        if (candidate == null || !candidate.directory || child(candidate, "StreamingAssets/aa") == null) return;
        if (root != null && !root.id.equals(candidate.id)) throw new IOException("multiple games");
        root = candidate;
    }

    private Item child(Item parent, String path) throws IOException {
        if (path.isEmpty()) return parent;
        for (String name : path.split("/")) {
            if (parent == null || !parent.directory) return null;
            Map<String,Item> rows = directories.get(parent.id);
            if (rows == null) {
                rows = new HashMap<>();
                Uri directory = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent.id);
                try (Cursor cursor = resolver.query(directory, COLUMNS, null, null, null)) {
                    if (cursor == null) throw new IOException("folder unavailable");
                    while (cursor.moveToNext()) {
                        String label = cursor.getString(1);
                        if (label == null || cursor.isNull(0)) continue;
                        if (rows.size() >= 20000) throw new IOException("choose a smaller folder");
                        Item next = new Item(cursor.getString(0), Document.MIME_TYPE_DIR.equals(cursor.getString(2)),
                                cursor.isNull(3) ? -1 : cursor.getLong(3));
                        if (rows.put(label, next) != null) throw new IOException("ambiguous folder contents");
                    }
                }
                directories.put(parent.id, rows);
            }
            parent = rows.get(name);
        }
        return parent;
    }
    private Item file(String path) throws IOException {
        Item item = child(root, path);
        if (item == null || item.directory) throw new IOException("incomplete game files");
        return item;
    }
    public boolean directory(String path) throws IOException {
        Item item = child(root, path);
        return item != null && item.directory;
    }
    public long length(String path) throws IOException { return file(path).size; }
    public InputStream open(String path) throws IOException {
        return resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, file(path).id));
    }
}
